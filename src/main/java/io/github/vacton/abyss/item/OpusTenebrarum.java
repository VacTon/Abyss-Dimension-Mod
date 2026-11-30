package io.github.vacton.abyss.item;

import io.github.vacton.abyss.controller.EssenceService;
import io.github.vacton.abyss.network.OpenBookPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The Opus Tenebrarum. Right-click loads the player's book state from the database (off the server
 * thread), then sends it to the client, which opens the screen (see AbyssClient).
 */
public class OpusTenebrarum extends Item {
    private static final Logger LOGGER = LoggerFactory.getLogger("abyss");

    public OpusTenebrarum(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer serverPlayer) {
            EssenceService service = EssenceService.get();
            if (service == null) {
                serverPlayer.displayClientMessage(Component.translatable("message.abyss.book.database_error"), false);
                return InteractionResult.SUCCESS;
            }

            service.loadBookState(serverPlayer.getUUID(), serverPlayer.getName().getString())
                    .whenCompleteAsync((state, error) -> {
                        if (error != null) {
                            LOGGER.error("Could not load book state for {}", serverPlayer.getName().getString(), error);
                            serverPlayer.displayClientMessage(Component.translatable("message.abyss.book.database_error"), false);
                            return;
                        }
                        ServerPlayNetworking.send(serverPlayer, new OpenBookPayload(state));
                    }, service.serverExecutor());
        }
        return InteractionResult.SUCCESS;
    }
}
