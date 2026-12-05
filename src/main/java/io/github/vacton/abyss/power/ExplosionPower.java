package io.github.vacton.abyss.power;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;

/**
 * An explosion centred on the player, about as strong as 10 TNT, that breaks blocks.
 * The player who used it takes no damage and is not pushed.
 */
public class ExplosionPower extends Power {
    // One TNT has radius 4. Ten TNT destroy roughly ten times the volume, so the radius is
    // about 4 * (10 ^ 1/3) = 8.6.
    private static final float RADIUS = 8.6f;

    public ExplosionPower() {
        super("Explosion");
    }

    @Override
    public void activate(ServerPlayer player, ServerLevel level) {
        level.explode(player, null, new IgnoreUser(player), player.getX(), player.getY(), player.getZ(),
                RADIUS, false, Level.ExplosionInteraction.TNT);
    }

    /** Normal explosion rules, except the user is never hurt and never knocked back. */
    private static class IgnoreUser extends ExplosionDamageCalculator {
        private final Entity user;

        IgnoreUser(Entity user) {
            this.user = user;
        }

        @Override
        public boolean shouldDamageEntity(Explosion explosion, Entity entity) {
            return entity != user && super.shouldDamageEntity(explosion, entity);
        }

        @Override
        public float getKnockbackMultiplier(Entity entity) {
            return entity == user ? 0.0f : super.getKnockbackMultiplier(entity);
        }
    }
}
