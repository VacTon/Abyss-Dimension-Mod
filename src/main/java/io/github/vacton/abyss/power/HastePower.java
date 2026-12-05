package io.github.vacton.abyss.power;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

/** Haste II for 60 seconds. */
public class HastePower extends Power {
    private static final int DURATION_TICKS = 60 * 20;
    private static final int AMPLIFIER = 1;   // 0 = level I, 1 = level II

    public HastePower() {
        super("Haste");
    }

    @Override
    public void activate(ServerPlayer player, ServerLevel level) {
        player.addEffect(new MobEffectInstance(MobEffects.HASTE, DURATION_TICKS, AMPLIFIER));
    }
}
