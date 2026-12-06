package io.github.vacton.abyss.client;

import io.github.vacton.abyss.Abyss;
import io.github.vacton.abyss.client.view.GogglesOverlay;
import io.github.vacton.abyss.network.BookState;
import io.github.vacton.abyss.network.OpenBookPayload;
import io.github.vacton.abyss.network.UpdateBookPayload;
import io.github.vacton.abyss.registry.ModBlocks;
import io.github.vacton.abyss.registry.ModEntities;
import io.github.vacton.abyss.registry.ModFluids;
import io.github.vacton.abyss.client.view.AbyssBookScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry;
import net.fabricmc.fabric.api.client.render.fluid.v1.SimpleFluidRenderHandler;
import net.fabricmc.fabric.api.client.rendering.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.entity.ZombieRenderer;
import net.minecraft.resources.Identifier;

public class AbyssClient implements ClientModInitializer {
    private static boolean openBookScreenNextTick;

    // Implements the client initialization method declared by ClientModInitializer.
    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(OpenBookPayload.TYPE,
                (payload, context) -> context.client().setScreen(new AbyssBookScreen(payload.state())));

        // New numbers for a book that is already open (after a power was used).
        ClientPlayNetworking.registerGlobalReceiver(UpdateBookPayload.TYPE, (payload, context) -> {
            if (context.client().screen instanceof AbyssBookScreen book) {
                book.applyUpdate(payload.state(), payload.result(), payload.powerName(), payload.number());
            }
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (openBookScreenNextTick) {
                openBookScreenNextTick = false;
                client.setScreen(new AbyssBookScreen(BookState.preview(), true));
            }
        });

        //abyssui command
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                dispatcher.register(ClientCommandManager.literal("abyssui")
                        .executes(context -> {
                            openBookScreenNextTick = true;
                            return 1;
                        })));

        FluidRenderHandlerRegistry.INSTANCE.register(
                ModFluids.ABYSS_LIQUID,
                ModFluids.FLOWING_ABYSS_LIQUID,
                new SimpleFluidRenderHandler(
                        Identifier.fromNamespaceAndPath("abyss", "block/abyss_liquid_still"),
                        Identifier.fromNamespaceAndPath("abyss", "block/abyss_liquid_flow")));

        HudElementRegistry.addLast(
                Identifier.fromNamespaceAndPath(Abyss.MOD_ID, "goggles_overlay"),
                new GogglesOverlay());

        BlockRenderLayerMap.putBlock(ModBlocks.SCHISTOSTEGA, ChunkSectionLayer.CUTOUT);

        EntityRendererRegistry.register(ModEntities.ABYSS_ZOMBIE, AbyssZombieRenderer::new);
    }
}
