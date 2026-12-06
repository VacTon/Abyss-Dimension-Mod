package io.github.vacton.abyss.item;

import io.github.vacton.abyss.controller.AbyssEntryController;
import io.github.vacton.abyss.controller.EssenceService;
import io.github.vacton.abyss.controller.PowerService;
import io.github.vacton.abyss.menu.AbyssBookMenu;
import io.github.vacton.abyss.network.PowerResult;
import io.github.vacton.abyss.network.UpdateBookPayload;
import io.github.vacton.abyss.registry.ModDimensions;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The Opus Tenebrarum.
 *
 *  - Inside the Abyss: right-click loads the player's book state from the database (off the server
 *    thread), then sends it to the client, which opens the screen (see AbyssClient).
 *  - Anywhere else: the book does not open. AbyssEntryController decides what the player sees instead.
 */
public class OpusTenebrarum extends Item {
    private static final Logger LOGGER = LoggerFactory.getLogger("abyss");

    public OpusTenebrarum(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.SUCCESS;
        }

        if (serverPlayer.level().dimension() != ModDimensions.THE_ABYSS) {
            AbyssEntryController.onBookUsedOutsideAbyss(serverPlayer);
            return InteractionResult.SUCCESS;
        }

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
                    // Open the real menu (the slots), then send the numbers for the screen to show.
                    // The database knows cost and cooldown; the seconds LEFT live in memory, so add them here.
                    serverPlayer.openMenu(new SimpleMenuProvider(
                            (containerId, inventory, menuPlayer) -> new AbyssBookMenu(containerId, inventory),
                            Component.translatable("screen.abyss.book.title")));
                    ServerPlayNetworking.send(serverPlayer, new UpdateBookPayload(
                            PowerService.withCooldowns(state, serverPlayer), PowerResult.NONE.ordinal(), "", 0));
                }, service.serverExecutor());

        return InteractionResult.SUCCESS;
    }
}
