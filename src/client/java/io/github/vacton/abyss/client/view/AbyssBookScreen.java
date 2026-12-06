package io.github.vacton.abyss.client.view;

import io.github.vacton.abyss.menu.AbyssBookMenu;
import io.github.vacton.abyss.network.BookState;
import io.github.vacton.abyss.network.PowerResult;
import io.github.vacton.abyss.network.UsePowerPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.PageButton;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;

import java.util.ArrayList;
import java.util.List;

/**
 * The Opus Tenebrarum screen, laid out like the Book and Quill: the open-book picture, two pages,
 * a "next page" arrow on page 1 and a "previous page" arrow on page 2.
 *
 *   page 1 (Stats):  essence, and the 5 real deposit slots
 *   page 2 (Powers): one button per power
 *
 * The player inventory is drawn under the book. The slots are REAL slots owned by AbyssBookMenu;
 * the frames are drawn in render() at the same places the menu puts its slots.
 * Numbers come from the server in a BookState (see applyUpdate).
 *
 * All positions below are relative to the top-left corner of the book picture (leftPos, topPos).
 */
public class AbyssBookScreen extends AbstractContainerScreen<AbyssBookMenu> {
    /** The vanilla open-book picture. To use our own, put a 256x256 png in assets/abyss/textures/gui/ and change this. */
    private static final Identifier BOOK_TEXTURE = Identifier.withDefaultNamespace("textures/gui/book.png");

    private static final int BACKGROUND_COLOR = 0xF0101010;
    // Dark colours: the text sits on parchment now. (The 0xFF at the front is the alpha; keep it.)
    private static final int TEXT_COLOR = 0xFF2B1B0E;
    private static final int HEADING_COLOR = 0xFF6B4A12;
    private static final int NEUTRAL_COLOR = 0xFF555555;
    private static final int ERROR_COLOR = 0xFFA01818;
    private static final int SUCCESS_COLOR = 0xFF1E7A1E;

    private static final int SLOT_SIZE = 18;
    /** The text column of the book page. Same numbers as the vanilla Book and Quill. */
    private static final int TEXT_LEFT = 36;
    private static final int TEXT_WIDTH = 114;
    private static final int TEXT_CENTER = TEXT_LEFT + TEXT_WIDTH / 2;
    private static final int HEADING_Y = 22;
    private static final int POWER_TOP = 34;
    private static final int POWER_PITCH = 32;
    private static final int POWER_BUTTON_HEIGHT = 20;
    private static final int STATUS_Y = 131;
    private static final int STATUS_MAX_LINES = 3;
    private static final int PAGE_BUTTON_Y = 159;

    /** The first state can arrive a moment after the screen opens; see AbyssClient. */
    private static BookState pendingState;

    private final List<Button> powerButtons = new ArrayList<>();
    private PageButton backButton;
    private PageButton forwardButton;
    private BookPage selectedPage = BookPage.STATS;
    private Component statusMessage;
    private int statusColor = NEUTRAL_COLOR;
    private BookState state;
    /** true = opened by /abyssui: no server behind it, slots are switched off, buttons do nothing. */
    private final boolean preview;

    /** The real book. Minecraft calls this when the server opens the menu. */
    public AbyssBookScreen(AbyssBookMenu menu, Inventory inventory, Component title) {
        this(menu, inventory, title, false, null);
    }

    /** /abyssui. */
    public static AbyssBookScreen preview(Inventory inventory) {
        AbyssBookMenu menu = new AbyssBookMenu(0, inventory);
        return new AbyssBookScreen(menu, inventory, Component.translatable("screen.abyss.book.title"),
                true, BookState.preview());
    }

    private AbyssBookScreen(AbyssBookMenu menu, Inventory inventory, Component title,
                            boolean preview, BookState initialState) {
        super(menu, inventory, title);
        this.preview = preview;
        if (initialState != null) {
            this.state = initialState;
        } else if (pendingState != null) {
            this.state = pendingState;
        } else {
            this.state = new BookState(0, List.of());
        }
        pendingState = null;
        this.imageWidth = AbyssBookMenu.IMAGE_WIDTH;
        this.imageHeight = AbyssBookMenu.IMAGE_HEIGHT;
    }

    /** Called by AbyssClient when the first state arrives before the screen exists. */
    public static void setPendingState(BookState state) {
        pendingState = state;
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

    @Override
    protected void init() {
        super.init(); // works out leftPos / topPos from imageWidth / imageHeight
        if (this.topPos < 2) {
            this.topPos = 2; // small window: keep the top of the book visible
        }

        powerButtons.clear();
        for (int i = 0; i < state.powers().size(); i++) {
            BookState.PowerEntry power = state.powers().get(i);
            Button button = Button.builder(Component.literal(power.name()), clicked -> usePower(power))
                    .bounds(this.leftPos + TEXT_LEFT, this.topPos + POWER_TOP + i * POWER_PITCH,
                            TEXT_WIDTH, POWER_BUTTON_HEIGHT)
                    .build();
            powerButtons.add(button);
            this.addRenderableWidget(button);
        }

        // Same places as the arrows of the vanilla Book and Quill.
        backButton = new PageButton(this.leftPos + 43, this.topPos + PAGE_BUTTON_Y, false,
                button -> selectPage(BookPage.STATS), true);
        forwardButton = new PageButton(this.leftPos + 116, this.topPos + PAGE_BUTTON_Y, true,
                button -> selectPage(BookPage.POWERS), true);
        this.addRenderableWidget(backButton);
        this.addRenderableWidget(forwardButton);

        if (statusMessage == null) {
            statusMessage = defaultStatus();
        }
        updatePageWidgets();
    }

    private void usePower(BookState.PowerEntry power) {
        if (preview) {
            statusMessage = Component.translatable("screen.abyss.book.power.preview");
            statusColor = ERROR_COLOR;
            return;
        }
        // Only ask. The server checks the dimension, the cooldown and the essence, and answers
        // with an UpdateBookPayload that applyUpdate() shows.
        ClientPlayNetworking.send(new UsePowerPayload(power.powerId()));
    }

    private void selectPage(BookPage page) {
        selectedPage = page;
        statusMessage = defaultStatus();
        statusColor = NEUTRAL_COLOR;
        updatePageWidgets();
    }

    private void updatePageWidgets() {
        powerButtons.forEach(button -> button.visible = selectedPage == BookPage.POWERS);
        backButton.visible = selectedPage == BookPage.POWERS;
        forwardButton.visible = selectedPage == BookPage.STATS;
        // Real slots only on the Stats page, and never in the /abyssui preview.
        this.menu.setSlotsVisible(!preview && selectedPage == BookPage.STATS);
    }

    /** Nothing here on purpose: render() draws the background itself, in the right order. */
    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
    }

    /** Minecraft would draw its own "Inventory" label; we draw all text ourselves. */
    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        // 1. Everything that must be BEHIND the slots and buttons.
        guiGraphics.fill(0, 0, this.width, this.height, BACKGROUND_COLOR);
        guiGraphics.blit(RenderPipelines.GUI_TEXTURED, BOOK_TEXTURE,
                this.leftPos, this.topPos, 0.0F, 0.0F,
                AbyssBookMenu.BOOK_SIZE, AbyssBookMenu.BOOK_SIZE, 256, 256);
        if (selectedPage == BookPage.STATS) {
            drawSlotFrames(guiGraphics);
        }

        // 2. Buttons, slots, items, tooltips.
        super.render(guiGraphics, mouseX, mouseY, partialTick);

        // 3. Text on top.
        drawCentered(guiGraphics, selectedPage.getLabel(), HEADING_Y, HEADING_COLOR);
        guiGraphics.drawString(this.font, Component.literal((selectedPage.ordinal() + 1) + " / " + BookPage.values().length),
                this.leftPos + AbyssBookMenu.BOOK_SIZE - 44 - 20, this.topPos + 18, NEUTRAL_COLOR, false);

        if (selectedPage == BookPage.STATS) {
            drawCentered(guiGraphics, Component.translatable("screen.abyss.book.stats.essence", state.essence()),
                    38, TEXT_COLOR);
            drawCentered(guiGraphics, Component.translatable("screen.abyss.book.deposit.heading"),
                    56, HEADING_COLOR);
            drawCentered(guiGraphics, Component.translatable(preview
                            ? "screen.abyss.book.deposit.visual_only"
                            : "screen.abyss.book.deposit.hint"),
                    94, NEUTRAL_COLOR);
        } else {
            drawPowerInfo(guiGraphics);
        }
        drawStatus(guiGraphics);
    }

    /** The small line under each power button: cost and cooldown, or the time left. */
    private void drawPowerInfo(GuiGraphics guiGraphics) {
        for (int i = 0; i < state.powers().size(); i++) {
            BookState.PowerEntry power = state.powers().get(i);
            Component info = power.isReady()
                    ? Component.translatable("screen.abyss.book.power.info", power.cost(), power.cooldownSeconds())
                    : Component.translatable("screen.abyss.book.power.info_recharging", power.remainingSeconds());
            drawCentered(guiGraphics, info,
                    POWER_TOP + i * POWER_PITCH + POWER_BUTTON_HEIGHT + 2,
                    power.isReady() ? NEUTRAL_COLOR : ERROR_COLOR);
        }
    }

    /** The result of the last action, wrapped to the width of the page. */
    private void drawStatus(GuiGraphics guiGraphics) {
        List<FormattedCharSequence> lines = this.font.split(statusMessage, TEXT_WIDTH);
        for (int i = 0; i < Math.min(lines.size(), STATUS_MAX_LINES); i++) {
            FormattedCharSequence line = lines.get(i);
            guiGraphics.drawString(this.font, line,
                    this.leftPos + TEXT_CENTER - this.font.width(line) / 2,
                    this.topPos + STATUS_Y + i * 9, statusColor, false);
        }
    }

    private void drawCentered(GuiGraphics guiGraphics, Component text, int y, int color) {
        guiGraphics.drawString(this.font, text,
                this.leftPos + TEXT_CENTER - this.font.width(text) / 2, this.topPos + y, color, false);
    }

    /** The empty slot frames (Toan's look). The items themselves are drawn by Minecraft on top. */
    private void drawSlotFrames(GuiGraphics guiGraphics) {
        for (int slot = 0; slot < AbyssBookMenu.DEPOSIT_SLOTS; slot++) {
            drawSlotFrame(guiGraphics,
                    this.leftPos + AbyssBookMenu.DEPOSIT_FRAME_X + slot * AbyssBookMenu.SLOT_PITCH,
                    this.topPos + AbyssBookMenu.DEPOSIT_FRAME_Y);
        }
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                drawSlotFrame(guiGraphics,
                        this.leftPos + AbyssBookMenu.INVENTORY_FRAME_X + column * AbyssBookMenu.SLOT_PITCH,
                        this.topPos + AbyssBookMenu.INVENTORY_FRAME_Y + row * AbyssBookMenu.SLOT_PITCH);
            }
        }
        for (int column = 0; column < 9; column++) {
            drawSlotFrame(guiGraphics,
                    this.leftPos + AbyssBookMenu.INVENTORY_FRAME_X + column * AbyssBookMenu.SLOT_PITCH,
                    this.topPos + AbyssBookMenu.HOTBAR_FRAME_Y);
        }
    }

    private void drawSlotFrame(GuiGraphics guiGraphics, int x, int y) {
        guiGraphics.fill(x, y, x + SLOT_SIZE, y + SLOT_SIZE, 0xFF8B8B8B);
        guiGraphics.fill(x, y, x + SLOT_SIZE - 1, y + 1, 0xFFC6C6C6);
        guiGraphics.fill(x, y, x + 1, y + SLOT_SIZE - 1, 0xFFC6C6C6);
        guiGraphics.fill(x + 1, y + 1, x + SLOT_SIZE, y + SLOT_SIZE, 0xFF373737);
        guiGraphics.fill(x + 2, y + 2, x + SLOT_SIZE - 2, y + SLOT_SIZE - 2, 0xFF202020);
    }
}
