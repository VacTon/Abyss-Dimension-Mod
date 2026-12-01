package io.github.vacton.abyss.network;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;

/** Registers every packet type. Call from Abyss.onInitialize() (runs on both client and server). */
public class ModNetworking {

    public static void initialize() {
        PayloadTypeRegistry.playS2C().register(OpenBookPayload.TYPE, OpenBookPayload.CODEC);
        // Step (b) adds the client -> server payloads here (deposit, use power).
    }
}
