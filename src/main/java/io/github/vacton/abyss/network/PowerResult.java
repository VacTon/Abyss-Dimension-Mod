package io.github.vacton.abyss.network;

/** What happened when a player tried to use a power. Sent to the screen so it can show a message. */
public enum PowerResult {
    NONE("", false),
    USED("message.abyss.power.used", true),
    COOLDOWN("message.abyss.power.cooldown", false),
    NOT_ENOUGH("message.abyss.power.not_enough", false),
    NOT_IN_ABYSS("message.abyss.power.not_in_abyss", false),
    ERROR("message.abyss.power.error", false),
    DEPOSITED("message.abyss.deposit.done", true),
    DEPOSIT_FAILED("message.abyss.deposit.error", false);

    private final String translationKey;
    private final boolean success;

    PowerResult(String translationKey, boolean success) {
        this.translationKey = translationKey;
        this.success = success;
    }

    /** Lang key. Arguments: %1 = power name, %2 = a number (seconds left, or the cost). */
    public String translationKey() {
        return translationKey;
    }

    public boolean isSuccess() {
        return success;
    }

    public static PowerResult fromId(int id) {
        PowerResult[] all = values();
        return (id >= 0 && id < all.length) ? all[id] : NONE;
    }
}
