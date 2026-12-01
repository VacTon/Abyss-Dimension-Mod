package io.github.vacton.abyss.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.List;

/**
 * Everything the Opus Tenebrarum screen needs to draw itself.
 * This is the contract between the server side (Controller/Model) and Toan's screen (View):
 * the server fills it in, the screen only reads it. It is a plain record, so it lives in src/main
 * and can be sent over the network.
 */
public record BookState(int essence, List<PowerEntry> powers) {

    /** One row on the Powers page. Cooldown values are in seconds. */
    public record PowerEntry(int powerId, String name, int cost, int cooldownSeconds, int remainingSeconds) {
        public static final StreamCodec<ByteBuf, PowerEntry> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, PowerEntry::powerId,
                ByteBufCodecs.STRING_UTF8, PowerEntry::name,
                ByteBufCodecs.VAR_INT, PowerEntry::cost,
                ByteBufCodecs.VAR_INT, PowerEntry::cooldownSeconds,
                ByteBufCodecs.VAR_INT, PowerEntry::remainingSeconds,
                PowerEntry::new);

        public boolean isReady() {
            return remainingSeconds <= 0;
        }
    }

    public static final StreamCodec<ByteBuf, BookState> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BookState::essence,
            PowerEntry.CODEC.apply(ByteBufCodecs.list()), BookState::powers,
            BookState::new);

    public BookState {
        powers = List.copyOf(powers);
    }

    /** Same numbers as the database seed data. Used for /abyssui and until step (b) reads the real DB. */
    public static BookState preview() {
        return new BookState(0, List.of(
                new PowerEntry(1, "Haste", 8, 600, 0),
                new PowerEntry(2, "Explosion", 32, 1200, 0),
                new PowerEntry(3, "Summon", 16, 300, 0)));
    }
}
