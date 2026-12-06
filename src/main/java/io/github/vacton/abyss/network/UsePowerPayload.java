package io.github.vacton.abyss.network;

import io.github.vacton.abyss.Abyss;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client -> server: "the player pressed this power button". The server decides everything. */
public record UsePowerPayload(int powerId) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<UsePowerPayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(Abyss.MOD_ID, "use_power"));

    public static final StreamCodec<RegistryFriendlyByteBuf, UsePowerPayload> CODEC =
            ByteBufCodecs.VAR_INT.map(UsePowerPayload::new, UsePowerPayload::powerId).cast();

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
