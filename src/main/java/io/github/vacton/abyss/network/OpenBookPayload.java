package io.github.vacton.abyss.network;

import io.github.vacton.abyss.Abyss;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Server -> client: "open the book screen and show this state". */
public record OpenBookPayload(BookState state) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<OpenBookPayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(Abyss.MOD_ID, "open_book"));

    public static final StreamCodec<RegistryFriendlyByteBuf, OpenBookPayload> CODEC =
            BookState.CODEC.map(OpenBookPayload::new, OpenBookPayload::state).cast();

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
