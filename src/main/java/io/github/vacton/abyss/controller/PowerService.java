package io.github.vacton.abyss.controller;

import io.github.vacton.abyss.model.PowerRecord;
import io.github.vacton.abyss.network.BookState;
import io.github.vacton.abyss.network.PowerResult;
import io.github.vacton.abyss.network.UpdateBookPayload;
import io.github.vacton.abyss.power.ExplosionPower;
import io.github.vacton.abyss.power.HastePower;
import io.github.vacton.abyss.power.Power;
import io.github.vacton.abyss.power.SummonPower;
import io.github.vacton.abyss.registry.ModDimensions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Controller for using powers. The flow of use(), all on the server thread except the payment:
 *
 *   1. check: in the Abyss? known power? still recharging?
 *   2. RESERVE the cooldown right away, before the database call. A second click while the
 *      payment is still running therefore sees "recharging" and cannot double-spend.
 *   3. pay (database thread): spendEssence only succeeds if the player has enough.
 *   4. back on the server thread: if paid, activate the power; if not, release the cooldown.
 *
 * Cost and cooldown come from the database. Cooldown timers live only in memory (an expiry game
 * time per player and power), so they reset when the server restarts. That is accepted.
 */
public final class PowerService {
    private static final Logger LOGGER = LoggerFactory.getLogger("abyss");

    /** What each power DOES. Matched to the database rows by name. */
    private static final List<Power> POWERS = List.of(new HastePower(), new ExplosionPower(), new SummonPower());

    /** player -> (power id -> game time when it can be used again). Server thread only. */
    private static final Map<UUID, Map<Integer, Long>> readyAt = new HashMap<>();
    /** The server the timers above belong to. */
    private static MinecraftServer timersServer;

    private PowerService() {}

    /** Call once from Abyss.onInitialize(). */
    public static void register() {
        // Game time differs between worlds, so timers must not survive a server stop.
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> readyAt.clear());
    }

    /** Used by the test command. */
    public static void useByName(ServerPlayer player, String name) {
        EssenceService essence = EssenceService.get();
        if (essence == null) {
            report(player, PowerResult.ERROR, name, 0);
            return;
        }

        Optional<PowerRecord> record = essence.findPowerByName(name);
        if (record.isEmpty()) {
            player.displayClientMessage(Component.literal("[test] unknown power: " + name), false);
            return;
        }
        use(player, record.get().powerId());
    }

    /** Try to use a power. Call on the server thread. */
    public static void use(ServerPlayer player, int powerId) {
        EssenceService essence = EssenceService.get();
        if (essence == null) {
            report(player, PowerResult.ERROR, "", 0);
            return;
        }
        if (!isInAbyss(player)) {
            report(player, PowerResult.NOT_IN_ABYSS, "", 0);
            return;
        }

        PowerRecord record = essence.findPower(powerId).orElse(null);
        Power power = (record == null) ? null : powerNamed(record.powerName());
        if (power == null) {
            LOGGER.warn("Power {} is not known in the database or in the code", powerId);
            return;
        }

        forgetOldTimers(player);
        UUID uuid = player.getUUID();
        long now = player.level().getGameTime();
        long ready = readyAtOf(uuid, powerId);
        if (ready > now) {
            int secondsLeft = (int) ((ready - now + 19) / 20);
            report(player, PowerResult.COOLDOWN, record.powerName(), secondsLeft);
            return;
        }

        // 2. Reserve the cooldown now.
        long cooldownTicks = (long) Math.ceil(record.cooldown() * 20);
        setReadyAt(uuid, powerId, now + cooldownTicks);

        // 3. Pay, then 4. come back to the server thread.
        int cost = record.cost();
        essence.spend(uuid, cost).whenCompleteAsync((paid, error) -> {
            if (error != null) {
                LOGGER.error("Payment for {} by {} failed", record.powerName(), player.getName().getString(), error);
                release(uuid, powerId);
                report(player, PowerResult.ERROR, record.powerName(), 0);
                return;
            }
            if (!paid) {
                release(uuid, powerId);
                report(player, PowerResult.NOT_ENOUGH, record.powerName(), cost);
                return;
            }

            // The player may have died, left or changed dimension while the database was working.
            if (!player.isAlive() || player.isRemoved() || !isInAbyss(player)) {
                refund(essence, uuid, cost);
                release(uuid, powerId);
                return;
            }

            power.activate(player, (ServerLevel) player.level());
            report(player, PowerResult.USED, record.powerName(), 0);
        }, essence.serverExecutor());
    }

    /** Fills in "seconds left" on every power of a BookState, from the in-memory timers. */
    public static BookState withCooldowns(BookState state, ServerPlayer player) {
        forgetOldTimers(player);
        long now = player.level().getGameTime();
        List<BookState.PowerEntry> entries = new ArrayList<>();

        for (BookState.PowerEntry entry : state.powers()) {
            long ready = readyAtOf(player.getUUID(), entry.powerId());
            int secondsLeft = ready > now ? (int) ((ready - now + 19) / 20) : 0;
            entries.add(new BookState.PowerEntry(
                    entry.powerId(), entry.name(), entry.cost(), entry.cooldownSeconds(), secondsLeft));
        }
        return new BookState(state.essence(), entries);
    }

    /**
     * Timers hold game time, and every world has its own game time (a new world starts at 0).
     * So when the server is not the same one as before, all old timers are thrown away.
     * This works even if the "server stopped" event was never seen.
     */
    private static void forgetOldTimers(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        if (server != timersServer) {
            readyAt.clear();
            timersServer = server;
        }
    }

    private static Power powerNamed(String name) {
        for (Power power : POWERS) {
            if (power.name().equalsIgnoreCase(name)) {
                return power;
            }
        }
        return null;
    }

    private static boolean isInAbyss(ServerPlayer player) {
        return player.level().dimension() == ModDimensions.THE_ABYSS;
    }

    private static void refund(EssenceService essence, UUID uuid, int amount) {
        essence.deposit(uuid, amount).exceptionally(error -> {
            LOGGER.error("Could not refund {} essence to {}", amount, uuid, error);
            return null;
        });
    }

    private static long readyAtOf(UUID uuid, int powerId) {
        Map<Integer, Long> timers = readyAt.get(uuid);
        if (timers == null) {
            return 0;
        }
        return timers.getOrDefault(powerId, 0L);
    }

    private static void setReadyAt(UUID uuid, int powerId, long time) {
        readyAt.computeIfAbsent(uuid, key -> new HashMap<>()).put(powerId, time);
    }

    private static void release(UUID uuid, int powerId) {
        Map<Integer, Long> timers = readyAt.get(uuid);
        if (timers != null) {
            timers.remove(powerId);
        }
    }

    /**
     * Tell the player what happened: a chat line (for the command and for players without the
     * screen open) and, if the book screen is open, a refreshed BookState with the outcome.
     */
    private static void report(ServerPlayer player, PowerResult result, String powerName, int number) {
        player.displayClientMessage(Component.translatable(result.translationKey(), powerName, number), false);
        sendBookUpdate(player, result, powerName, number);
    }

    /** Reloads the essence from the database (off the server thread), then sends it to the client. */
    private static void sendBookUpdate(ServerPlayer player, PowerResult result, String powerName, int number) {
        EssenceService essence = EssenceService.get();
        if (essence == null) {
            return;
        }
        essence.loadBookState(player.getUUID(), player.getName().getString())
                .whenCompleteAsync((state, error) -> {
                    if (error != null) {
                        LOGGER.error("Could not refresh the book for {}", player.getName().getString(), error);
                        return;
                    }
                    if (player.isRemoved()) {
                        return;
                    }
                    ServerPlayNetworking.send(player, new UpdateBookPayload(
                            withCooldowns(state, player), result.ordinal(), powerName, number));
                }, essence.serverExecutor());
    }
}
