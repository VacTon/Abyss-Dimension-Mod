package io.github.vacton.abyss.controller;

import io.github.vacton.abyss.registry.ModDimensions;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Controller for the way INTO the Abyss, driven by right-clicking the Opus Tenebrarum outside the Abyss.
 *
 *  - Overworld, far from a Nether Portal : "The book does not open"
 *  - Overworld, near a Nether Portal     : "The book is wiggling"
 *  - Nether, first right-click           : "The book is shaking violently" (starts a 5 second window)
 *  - Nether, second click in the window  : the ground breaks in a 5x5 area, from the bottom of the
 *                                          world up to the player's feet
 *  - Nether, player takes void damage    : teleported into the Abyss, at the roof, with Slow Falling
 *
 * Any other dimension (End, ...) behaves like the Overworld: the book does not open.
 * All of this runs on the server thread only.
 */
public final class AbyssEntryController {
    private static final Logger LOGGER = LoggerFactory.getLogger("abyss");

    private static final int PORTAL_RANGE = 15;            // blocks
    private static final int HOLE_RADIUS = 2;              // 2 each side + the middle = 5x5
    private static final int SHAKE_WINDOW_TICKS = 5 * 20;  // 5 seconds
    private static final int ARRIVAL_Y = -66;               // where the player appears in the Abyss
    private static final int SLOW_FALL_TICKS = 15 * 20;     // 1 minute

    /** player -> game time until which a second right-click counts as "the second click". */
    private static final Map<UUID, Long> shakingUntil = new HashMap<>();
    /** The server the timers above belong to. */
    private static MinecraftServer timersServer;

    private AbyssEntryController() {}

    /** Call once from Abyss.onInitialize(). */
    public static void register() {
        // Falling out of the Nether = entering the Abyss. Returning false cancels the damage.
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (entity instanceof ServerPlayer player
                    && source.is(DamageTypes.FELL_OUT_OF_WORLD)
                    && player.level().dimension() == Level.NETHER) {
                boolean teleported = enterAbyss(player);
                return !teleported;
            }
            return true;
        });

        // Game time restarts from another value in another world, so old timers must not survive.
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> shakingUntil.clear());
    }

    /** Right-click with the book anywhere except the Abyss. */
    public static void onBookUsedOutsideAbyss(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }

        ResourceKey<Level> dimension = level.dimension();
        if (dimension == Level.NETHER) {
            onBookUsedInNether(player, level);
        } else if (dimension == Level.OVERWORLD && isNearNetherPortal(level, player.blockPosition())) {
            say(player, "message.abyss.book.portal");
        } else {
            say(player, "message.abyss.book.overworld");
        }
    }

    private static void onBookUsedInNether(ServerPlayer player, ServerLevel level) {
        forgetOldTimers(level.getServer());
        long now = level.getGameTime();
        Long until = shakingUntil.get(player.getUUID());

        if (until != null && now <= until) {
            shakingUntil.remove(player.getUUID());
            breakGround(level, player.blockPosition());
        } else {
            shakingUntil.put(player.getUUID(), now + SHAKE_WINDOW_TICKS);
            say(player, "message.abyss.book.nether");
        }
    }

    /**
     * Timers hold game time, and every world has its own game time (a new world starts at 0).
     * So when the server is not the same one as before, all old timers are thrown away.
     * This works even if the "server stopped" event was never seen.
     */
    private static void forgetOldTimers(MinecraftServer server) {
        if (server != timersServer) {
            shakingUntil.clear();
            timersServer = server;
        }
    }

    /** Removes a 5x5 column of blocks under the player, from the bottom of the world up to the block under their feet. */
    private static void breakGround(ServerLevel level, BlockPos feet) {
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int topY = feet.getY() - 1;

        for (int dx = -HOLE_RADIUS; dx <= HOLE_RADIUS; dx++) {
            for (int dz = -HOLE_RADIUS; dz <= HOLE_RADIUS; dz++) {
                for (int y = level.getMinY(); y <= topY; y++) {
                    pos.set(feet.getX() + dx, y, feet.getZ() + dz);
                    // setBlock (not destroyBlock): works on bedrock, drops nothing.
                    // UPDATE_ALL lets lava next to the hole flow in.
                    level.setBlock(pos, air, Block.UPDATE_ALL);
                }
            }
        }
    }

    private static boolean isNearNetherPortal(ServerLevel level, BlockPos center) {
        int rangeSquared = PORTAL_RANGE * PORTAL_RANGE;
        BlockPos min = center.offset(-PORTAL_RANGE, -PORTAL_RANGE, -PORTAL_RANGE);
        BlockPos max = center.offset(PORTAL_RANGE, PORTAL_RANGE, PORTAL_RANGE);

        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            // Cheap checks first. hasChunkAt makes sure we never load or generate chunks just to look.
            if (pos.distSqr(center) <= rangeSquared
                    && level.hasChunkAt(pos)
                    && level.getBlockState(pos).is(Blocks.NETHER_PORTAL)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Moves a player who fell out of the Nether into the Abyss, under the bedrock roof at the same x/z,
     * with Slow Falling for the way down.
     *
     * @return true if the player was moved (so the void damage should be cancelled)
     */
    private static boolean enterAbyss(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel netherLevel)) {
            return false;
        }

        ServerLevel abyss = netherLevel.getServer().getLevel(ModDimensions.THE_ABYSS);
        if (abyss == null) {
            LOGGER.error("The Abyss dimension is not loaded, cannot move {} into it", player.getName().getString());
            return false;
        }

        double x = player.getX();
        double z = player.getZ();

        // Vec3.ZERO = no leftover speed, otherwise the player would arrive still falling at full speed.
        player.teleport(new TeleportTransition(abyss, new Vec3(x, ARRIVAL_Y, z), Vec3.ZERO,
                player.getYRot(), player.getXRot(), TeleportTransition.DO_NOTHING));
        player.resetFallDistance();   // the long fall through the void must not count when landing

        player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, SLOW_FALL_TICKS, 0));

        shakingUntil.remove(player.getUUID());
        return true;
    }

    private static void say(ServerPlayer player, String translationKey) {
        player.displayClientMessage(Component.translatable(translationKey), false);
    }
}
