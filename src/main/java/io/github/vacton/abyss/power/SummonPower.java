package io.github.vacton.abyss.power;

import io.github.vacton.abyss.entity.AbyssZombie;
import io.github.vacton.abyss.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;

/** Summons 5 Abyss Zombies around the player. They attack everything except the player who summoned them. */
public class SummonPower extends Power {
    private static final int COUNT = 5;
    private static final int SPREAD = 3;        // blocks around the player
    private static final int TRIES_PER_ZOMBIE = 10;

    public SummonPower() {
        super("Summon");
    }

    @Override
    public void activate(ServerPlayer player, ServerLevel level) {
        RandomSource random = level.getRandom();
        BlockPos center = player.blockPosition();

        for (int i = 0; i < COUNT; i++) {
            BlockPos spot = findSpot(level, center, random);
            AbyssZombie zombie = ModEntities.ABYSS_ZOMBIE.spawn(level, spot, EntitySpawnReason.MOB_SUMMONED);
            if (zombie != null) {
                zombie.setOwner(player);
            }
        }
    }

    /** A random free spot near the player with solid ground. Falls back to the player's own position. */
    private static BlockPos findSpot(ServerLevel level, BlockPos center, RandomSource random) {
        for (int attempt = 0; attempt < TRIES_PER_ZOMBIE; attempt++) {
            int dx = random.nextInt(2 * SPREAD + 1) - SPREAD;
            int dz = random.nextInt(2 * SPREAD + 1) - SPREAD;
            if (dx == 0 && dz == 0) {
                continue;
            }

            BlockPos pos = center.offset(dx, 0, dz);
            BlockPos below = pos.below();
            if (level.getBlockState(pos).isAir()
                    && level.getBlockState(pos.above()).isAir()
                    && level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)) {
                return pos;
            }
        }
        return center;
    }
}
