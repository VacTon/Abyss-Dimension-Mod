package io.github.vacton.abyss.menu;

import io.github.vacton.abyss.controller.EssenceService;
import io.github.vacton.abyss.controller.PowerService;
import io.github.vacton.abyss.network.PowerResult;
import io.github.vacton.abyss.registry.ModItems;
import io.github.vacton.abyss.registry.ModMenus;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The inventory side of the Opus Tenebrarum: 5 deposit slots plus the player's own inventory.
 * The same class runs on the server (real) and on the client (a mirror that the server keeps in sync).
 *
 * DEPOSIT RULE (choice A): as soon as Darkness Essence lands in a deposit slot, the server takes it
 * out of the slot, adds it to the database, and sends the screen fresh numbers. If the database
 * fails, the items are given back to the player.
 *
 * The slot positions below are relative to the top-left corner of the screen's "image" area
 * (IMAGE_WIDTH x IMAGE_HEIGHT, centred on the screen) and match Toan's blueprint layout.
 */
public class AbyssBookMenu extends AbstractContainerMenu {
    private static final Logger LOGGER = LoggerFactory.getLogger("abyss");

    public static final int DEPOSIT_SLOTS = 1;
    /** Book texture (192 x 192) on top, the player inventory below it. */
    public static final int BOOK_SIZE = 192;
    public static final int IMAGE_WIDTH = BOOK_SIZE;
    /** Distance between two slots. Toan's frames are 18 px wide with a 2 px gap. */
    public static final int SLOT_PITCH = 20;
    /** The 16x16 item sits 1 px inside its 18x18 frame. */
    public static final int FRAME_OFFSET = 1;
    /** Deposit row: inside the book page, centred on the text column. */
    public static final int DEPOSIT_FRAME_X = 84;
    public static final int DEPOSIT_FRAME_Y = 70;
    public static final int INVENTORY_FRAME_X = (IMAGE_WIDTH - (9 * 18 + 8 * 2)) / 2;
    public static final int INVENTORY_FRAME_Y = BOOK_SIZE + 4;
    public static final int HOTBAR_FRAME_Y = INVENTORY_FRAME_Y + 3 * SLOT_PITCH + 2;
    public static final int IMAGE_HEIGHT = HOTBAR_FRAME_Y + 18;

    private final Player player;
    private final SimpleContainer depositContainer = new SimpleContainer(DEPOSIT_SLOTS);
    /** Client only: the screen hides all slots on the Powers page. */
    private boolean slotsVisible = true;

    /** Used by Minecraft on the client, and by the server when it opens the book. */
    public AbyssBookMenu(int containerId, Inventory playerInventory) {
        super(ModMenus.ABYSS_BOOK, containerId);
        this.player = playerInventory.player;

        for (int i = 0; i < DEPOSIT_SLOTS; i++) {
            addSlot(new DepositSlot(depositContainer, i,
                    DEPOSIT_FRAME_X + i * SLOT_PITCH + FRAME_OFFSET, DEPOSIT_FRAME_Y + FRAME_OFFSET));
        }
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new BookSlot(playerInventory, 9 + row * 9 + column,
                        INVENTORY_FRAME_X + column * SLOT_PITCH + FRAME_OFFSET,
                        INVENTORY_FRAME_Y + row * SLOT_PITCH + FRAME_OFFSET));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new BookSlot(playerInventory, column,
                    INVENTORY_FRAME_X + column * SLOT_PITCH + FRAME_OFFSET, HOTBAR_FRAME_Y + FRAME_OFFSET));
        }
    }

    public void setSlotsVisible(boolean visible) {
        this.slotsVisible = visible;
    }

    /**
     * Runs every tick on the server while the book is open. The deposit happens here, and not
     * while the player is still clicking, so it can never get in the way of Minecraft's own click handling.
     */
    @Override
    public void broadcastChanges() {
        if (player instanceof ServerPlayer serverPlayer) {
            collectDeposit(serverPlayer);
        }
        super.broadcastChanges();
    }

    private void collectDeposit(ServerPlayer serverPlayer) {
        int total = 0;
        for (int i = 0; i < DEPOSIT_SLOTS; i++) {
            ItemStack stack = depositContainer.getItem(i);
            if (stack.is(ModItems.DARKNESS_ESSENCE)) {
                total += stack.getCount();
                depositContainer.setItem(i, ItemStack.EMPTY);
            }
        }
        if (total == 0) {
            return;
        }

        // The items are already out of the slots. If anything goes wrong they must be given back.
        int amount = total;
        EssenceService service = EssenceService.get();
        if (service == null) {
            giveBack(serverPlayer, amount);
            PowerService.sendBookUpdate(serverPlayer, PowerResult.DEPOSIT_FAILED, "", amount);
            return;
        }

        service.deposit(serverPlayer.getUUID(), amount).whenCompleteAsync((balance, error) -> {
            if (error != null) {
                LOGGER.error("Deposit of {} essence by {} failed", amount, serverPlayer.getName().getString(), error);
                giveBack(serverPlayer, amount);
                PowerService.sendBookUpdate(serverPlayer, PowerResult.DEPOSIT_FAILED, "", amount);
                return;
            }
            PowerService.sendBookUpdate(serverPlayer, PowerResult.DEPOSITED, "", amount);
        }, service.serverExecutor());
    }

    private static void giveBack(ServerPlayer serverPlayer, int amount) {
        int left = amount;
        while (left > 0) {
            int part = Math.min(left, 64);
            serverPlayer.getInventory().placeItemBackInInventory(new ItemStack(ModItems.DARKNESS_ESSENCE, part));
            left -= part;
        }
    }

    /** Shift-click: essence goes into the deposit slots, anything in the deposit slots goes back. */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (slot == null || !slot.hasItem()) {
            return ItemStack.EMPTY;
        }

        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();

        if (index < DEPOSIT_SLOTS) {
            if (!this.moveItemStackTo(stack, DEPOSIT_SLOTS, this.slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            if (!stack.is(ModItems.DARKNESS_ESSENCE)
                    || !this.moveItemStackTo(stack, 0, DEPOSIT_SLOTS, false)) {
                return ItemStack.EMPTY;
            }
        }

        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return original;
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }

    /** Anything still lying in the deposit slots when the book closes goes back to the player. */
    @Override
    public void removed(Player player) {
        super.removed(player);
        this.clearContainer(player, depositContainer);
    }

    /** A slot that the screen can switch off (Powers page). */
    private class BookSlot extends Slot {
        BookSlot(Container container, int index, int x, int y) {
            super(container, index, x, y);
        }

        @Override
        public boolean isActive() {
            return slotsVisible;
        }
    }

    /** A deposit slot: only Darkness Essence may be placed in it. */
    private class DepositSlot extends BookSlot {
        DepositSlot(Container container, int index, int x, int y) {
            super(container, index, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return stack.is(ModItems.DARKNESS_ESSENCE);
        }
    }
}
