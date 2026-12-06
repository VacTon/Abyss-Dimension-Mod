package io.github.vacton.abyss.network;

import io.github.vacton.abyss.Abyss;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Server -> client: fresh numbers for a book screen that is ALREADY open, plus the outcome of the
 * last action (so the screen can show it; chat messages are hidden while a screen is open).
 * resultId is PowerResult.ordinal(). number is seconds left (COOLDOWN) or the cost (NOT_ENOUGH).
 */
public record UpdateBookPayload(BookState state, int resultId, String powerName, int number)
        implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<UpdateBookPayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(Abyss.MOD_ID, "update_book"));

    public static final StreamCodec<RegistryFriendlyByteBuf, UpdateBookPayload> CODEC = StreamCodec.composite(
                    BookState.CODEC, UpdateBookPayload::state,
                    ByteBufCodecs.VAR_INT, UpdateBookPayload::resultId,
                    ByteBufCodecs.STRING_UTF8, UpdateBookPayload::powerName,
                    ByteBufCodecs.VAR_INT, UpdateBookPayload::number,
                    UpdateBookPayload::new)
            .cast();

    public PowerResult result() {
        return PowerResult.fromId(resultId);
    }

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
