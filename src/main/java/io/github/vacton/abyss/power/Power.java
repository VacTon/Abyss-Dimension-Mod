package io.github.vacton.abyss.power;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * A power the player can buy with essence from the Opus Tenebrarum.
 *
 * Each power is a subclass that decides WHAT happens. How much it costs and how long it recharges
 * is NOT here: that comes from the database (table "power"), matched by name.
 */
public abstract class Power {
    private final String name;

    /** @param name must equal power_name in the database, e.g. "Haste" (not case sensitive). */
    protected Power(String name) {
        this.name = name;
    }

    public String name() {
        return name;
    }

    /** Called on the server thread, after the player has already paid. */
    public abstract void activate(ServerPlayer player, ServerLevel level);
}
