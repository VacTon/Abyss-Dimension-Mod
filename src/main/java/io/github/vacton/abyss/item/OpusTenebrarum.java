package io.github.vacton.abyss.item;

import io.github.vacton.abyss.network.BookState;
import io.github.vacton.abyss.network.OpenBookPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

/**
 * The Opus Tenebrarum. Right-click asks the server to send the player their book state,
 * and the client opens the screen when it arrives (see AbyssClient).
 */
public class OpusTenebrarum extends Item {

    public OpusTenebrarum(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer serverPlayer) {
            // TODO(step b): replace preview() with a BookState built from the database via a
            // Controller service, loaded off the server thread, then send it when ready.
            ServerPlayNetworking.send(serverPlayer, new OpenBookPayload(BookState.preview()));
        }
        return InteractionResult.SUCCESS;
    }
}
