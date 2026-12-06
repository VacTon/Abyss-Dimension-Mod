package io.github.vacton.abyss.client.view;

import io.github.vacton.abyss.network.BookState;
import io.github.vacton.abyss.network.PowerResult;
import io.github.vacton.abyss.network.UsePowerPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public class AbyssBookScreen extends Screen {
    private static final int BACKGROUND_COLOR = 0xF0101010;
    private static final int TITLE_COLOR = 0xFFFFFFFF;
    private static final int PLACEHOLDER_COLOR = 0xFFAAAAAA;
    private static final int TAB_SELECTED_COLOR = 0xFFFFCC66;
    private static final int HELPER_TEXT_COLOR = 0xFFFFCC66;
    private static final int ERROR_COLOR = 0xFFFF5555;
    private static final int SUCCESS_COLOR = 0xFF55FF55;
    private static final int PAGE_GROUP_HEIGHT = 210;
    private static final int TAB_TOP_OFFSET = 20;
    private static final int CONTENT_TOP_OFFSET = 60;
    private static final int SLOT_SIZE = 18;
    private static final int SLOT_GAP = 2;
    private static final int POWER_BUTTON_WIDTH = 230;
    private static final int POWER_BUTTON_HEIGHT = 20;
    private static final int POWER_BUTTON_GAP = 8;

    private final Map<BookPage, Button> pageTabs = new EnumMap<>(BookPage.class);
    private final List<Button> powerButtons = new ArrayList<>();
    private BookPage selectedPage = BookPage.STATS;
    private Component statusMessage;
    private int statusColor = PLACEHOLDER_COLOR;
    private BookState state;
    /** true = opened by /abyssui: buttons do nothing on the server. false = real, connected book. */
    private final boolean preview;

    /** The real book, opened by the server. */
    public AbyssBookScreen(BookState state) {
        this(state, false);
    }

    public AbyssBookScreen(BookState state, boolean preview) {
        super(Component.translatable("screen.abyss.book.title"));
        this.state = state;
        this.preview = preview;
    }

    /** Called when the server sends fresh numbers while the book is open. */
    public void applyUpdate(BookState newState, PowerResult result, String powerName, int number) {
        this.state = newState;
        if (result != PowerResult.NONE) {
            statusMessage = Component.translatable(result.translationKey(), powerName, number);
            statusColor = result.isSuccess() ? SUCCESS_COLOR : ERROR_COLOR;
        }
        this.rebuildWidgets(); // calls init() again, which rebuilds the power buttons from the new state
    }

    private Component defaultStatus() {
        return preview ? Component.translatable("screen.abyss.book.status.preview") : Component.empty();
    }

    // Overrides Screen.init to create this screen's tabs and placeholder button.
    @Override
    protected void init() {
        pageTabs.clear();
        powerButtons.clear();
        int tabWidth = Math.clamp((this.width - 28) / BookPage.values().length, 1, 90);
        int tabGap = 4;
        int tabsWidth = tabWidth * BookPage.values().length + tabGap * (BookPage.values().length - 1);
        int startX = (this.width - tabsWidth) / 2;
        int groupTop = getPageGroupTop();
        int tabY = groupTop + TAB_TOP_OFFSET;

        for (int i = 0; i < BookPage.values().length; i++) {
            BookPage page = BookPage.values()[i];
            int x = startX + i * (tabWidth + tabGap);
            Button tab = Button.builder(page.getLabel(), button -> selectPage(page))
                    .bounds(x, tabY, tabWidth, 20)
                    .build();
            pageTabs.put(page, tab);
            this.addRenderableWidget(tab);
        }

        int powerButtonWidth = Math.clamp(this.width - 24, 1, POWER_BUTTON_WIDTH);
        int powerButtonX = (this.width - powerButtonWidth) / 2;
        int powerButtonY = groupTop + CONTENT_TOP_OFFSET - 8;
        for (int i = 0; i < state.powers().size(); i++) {
            BookState.PowerEntry power = state.powers().get(i);
            addPowerButton(powerButtonX,
                    powerButtonY + i * (POWER_BUTTON_HEIGHT + POWER_BUTTON_GAP),
                    power, powerButtonWidth);
        }

        if (statusMessage == null) {
            statusMessage = defaultStatus();
        }
        updatePageWidgets();
        updateTabLabels();
    }

    private void addPowerButton(int x, int y, BookState.PowerEntry power, int width) {
        Component label = Component.translatable(
                "screen.abyss.book.power.button",
                power.name(),
                power.cost(),
                power.cooldownSeconds());
        Button button = Button.builder(label, clicked -> usePower(power))
                .bounds(x, y, width, POWER_BUTTON_HEIGHT)
                .build();
        powerButtons.add(button);
        this.addRenderableWidget(button);
    }

    private void usePower(BookState.PowerEntry power) {
        if (preview) {
            showPowerMessage(Component.translatable("screen.abyss.book.power.preview"));
            return;
        }
        // Only ask. The server checks the dimension, the cooldown and the essence, and answers
        // with an UpdateBookPayload that applyUpdate() shows.
        ClientPlayNetworking.send(new UsePowerPayload(power.powerId()));
    }

    private void showPowerMessage(Component message) {
        statusMessage = message;
        statusColor = ERROR_COLOR;
    }

    private void selectPage(BookPage page) {
        selectedPage = page;
        statusMessage = defaultStatus();
        statusColor = PLACEHOLDER_COLOR;
        updatePageWidgets();
        updateTabLabels();
    }

    private void updatePageWidgets() {
        powerButtons.forEach(button -> button.visible = selectedPage == BookPage.POWERS);
    }

    private void updateTabLabels() {
        pageTabs.forEach((page, button) -> button.setMessage(
                page == selectedPage
                        ? Component.literal("[").append(page.getLabel()).append("]")
                        : page.getLabel()));
    }

    private int getPageGroupTop() {
        return (this.height - PAGE_GROUP_HEIGHT) / 2;
    }

    // Overrides Screen.render so this screen can draw its own background and text.
    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        guiGraphics.fill(0, 0, this.width, this.height, BACKGROUND_COLOR);
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        guiGraphics.drawCenteredString(this.font, this.title, this.width / 2, 16, TITLE_COLOR);
        guiGraphics.drawCenteredString(this.font, selectedPage.getLabel(),
                this.width / 2, getPageGroupTop(), TAB_SELECTED_COLOR);

        if (selectedPage == BookPage.STATS) {
            renderStats(guiGraphics);
        }

        guiGraphics.drawCenteredString(this.font, statusMessage,
                this.width / 2, this.height - 16, statusColor);
    }

    private void renderStats(GuiGraphics guiGraphics) {
        int groupTop = getPageGroupTop();
        guiGraphics.drawCenteredString(this.font,
                Component.translatable("screen.abyss.book.stats.essence", state.essence()),
                this.width / 2, groupTop + 43, PLACEHOLDER_COLOR);
        guiGraphics.drawCenteredString(this.font,
                Component.translatable("screen.abyss.book.deposit.heading"),
                this.width / 2, groupTop + 60, HELPER_TEXT_COLOR);

        int depositSlotY = groupTop + 76;
        int depositSlotsWidth = 5 * SLOT_SIZE + 4 * SLOT_GAP;
        int depositSlotX = (this.width - depositSlotsWidth) / 2;
        for (int slot = 0; slot < 5; slot++) {
            drawSlot(guiGraphics, depositSlotX + slot * (SLOT_SIZE + SLOT_GAP), depositSlotY);
        }

        guiGraphics.drawCenteredString(this.font,
                Component.translatable("screen.abyss.book.deposit.visual_only"),
                this.width / 2, groupTop + 97, PLACEHOLDER_COLOR);
        guiGraphics.drawCenteredString(this.font,
                Component.translatable("screen.abyss.book.inventory.heading"),
                this.width / 2, groupTop + 113, TITLE_COLOR);

        int inventoryWidth = 9 * SLOT_SIZE + 8 * SLOT_GAP;
        int inventoryX = (this.width - inventoryWidth) / 2;
        int inventoryY = groupTop + 127;
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                drawSlot(guiGraphics,
                        inventoryX + column * (SLOT_SIZE + SLOT_GAP),
                        inventoryY + row * (SLOT_SIZE + SLOT_GAP));
            }
        }

        int hotbarY = inventoryY + 3 * (SLOT_SIZE + SLOT_GAP) + 2;
        for (int column = 0; column < 9; column++) {
            drawSlot(guiGraphics, inventoryX + column * (SLOT_SIZE + SLOT_GAP), hotbarY);
        }
    }

    private void drawSlot(GuiGraphics guiGraphics, int x, int y) {
        guiGraphics.fill(x, y, x + SLOT_SIZE, y + SLOT_SIZE, 0xFF8B8B8B);
        guiGraphics.fill(x, y, x + SLOT_SIZE - 1, y + 1, 0xFFC6C6C6);
        guiGraphics.fill(x, y, x + 1, y + SLOT_SIZE - 1, 0xFFC6C6C6);
        guiGraphics.fill(x + 1, y + 1, x + SLOT_SIZE, y + SLOT_SIZE, 0xFF373737);
        guiGraphics.fill(x + 2, y + 2, x + SLOT_SIZE - 2, y + SLOT_SIZE - 2, 0xFF202020);
    }
}
