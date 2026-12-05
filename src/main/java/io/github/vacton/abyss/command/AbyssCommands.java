package io.github.vacton.abyss.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import io.github.vacton.abyss.controller.EssenceService;
import io.github.vacton.abyss.controller.PowerService;
import io.github.vacton.abyss.registry.ModItems;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * TEST-ONLY commands for trying the Controller + database without any GUI.
 * Delete this file (and its registration in Abyss.java) once the book's deposit menu works.
 *
 *   /abyss essence   shows your essence in the database
 *   /abyss deposit   moves all Darkness Essence you carry into the database
 *   /abyss power <haste|explosion|summon>   uses a power (costs essence, only works in the Abyss)
 */
public final class AbyssCommands {
    private static final Logger LOGGER = LoggerFactory.getLogger("abyss");

    private AbyssCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher,
                                CommandBuildContext registryAccess,
                                Commands.CommandSelection environment) {
        dispatcher.register(Commands.literal("abyss")
                .then(Commands.literal("essence").executes(context -> {
                    ServerPlayer player = context.getSource().getPlayerOrException();
                    return showEssence(player);
                }))
                .then(Commands.literal("deposit").executes(context -> {
                    ServerPlayer player = context.getSource().getPlayerOrException();
                    return depositCarried(player);
                }))
                .then(Commands.literal("power")
                        .then(Commands.argument("name", StringArgumentType.word())
                                .suggests((context, builder) ->
                                        SharedSuggestionProvider.suggest(List.of("haste", "explosion", "summon"), builder))
                                .executes(context -> {
                                    ServerPlayer player = context.getSource().getPlayerOrException();
                                    PowerService.useByName(player, StringArgumentType.getString(context, "name"));
                                    return 1;
                                }))));
    }

    private static int showEssence(ServerPlayer player) {
        EssenceService service = EssenceService.get();
        if (service == null) {
            say(player, "[test] database is not available");
            return 0;
        }

        service.loadBookState(player.getUUID(), player.getName().getString())
                .whenCompleteAsync((state, error) -> {
                    if (error != null) {
                        LOGGER.error("[test] /abyss essence failed", error);
                        say(player, "[test] database error, see the log");
                    } else {
                        say(player, "[test] essence in database: " + state.essence());
                    }
                }, service.serverExecutor());
        return 1;
    }

    private static int depositCarried(ServerPlayer player) {
        EssenceService service = EssenceService.get();
        if (service == null) {
            say(player, "[test] database is not available");
            return 0;
        }

        // 1. Take the items first, on the server thread. Their total count is what we deposit.
        int count = takeAllEssence(player);
        if (count == 0) {
            say(player, "[test] you carry no Darkness Essence");
            return 0;
        }

        // 2. Write to the database on the database thread, 3. then come back here for the result.
        service.deposit(player.getUUID(), count).whenCompleteAsync((balance, error) -> {
            if (error != null) {
                LOGGER.error("[test] deposit of {} failed, giving the items back", count, error);
                giveBackEssence(player, count);
                say(player, "[test] deposit failed, items returned");
            } else {
                say(player, "[test] deposited " + count + ", balance is now " + balance);
            }
        }, service.serverExecutor());
        return 1;
    }

    private static int takeAllEssence(ServerPlayer player) {
        Inventory inventory = player.getInventory();
        int total = 0;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.is(ModItems.DARKNESS_ESSENCE)) {
                total += stack.getCount();
                inventory.setItem(slot, ItemStack.EMPTY);
            }
        }
        return total;
    }

    private static void giveBackEssence(ServerPlayer player, int count) {
        // If the player already left, the items are lost. Good enough for a test command.
        player.getInventory().placeItemBackInInventory(new ItemStack(ModItems.DARKNESS_ESSENCE, count));
    }

    private static void say(ServerPlayer player, String text) {
        player.displayClientMessage(Component.literal(text), false);
    }
}
