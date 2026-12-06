package io.github.vacton.abyss.network;

import io.github.vacton.abyss.controller.PowerService;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

/** Registers every packet type. Call from Abyss.onInitialize() (runs on both client and server). */
public class ModNetworking {

    public static void initialize() {
        PayloadTypeRegistry.playS2C().register(OpenBookPayload.TYPE, OpenBookPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(UpdateBookPayload.TYPE, UpdateBookPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(UsePowerPayload.TYPE, UsePowerPayload.CODEC);

        // Runs on the server thread. PowerService checks everything again; never trust the client.
        ServerPlayNetworking.registerGlobalReceiver(UsePowerPayload.TYPE,
                (payload, context) -> PowerService.use(context.player(), payload.powerId()));
    }
}
