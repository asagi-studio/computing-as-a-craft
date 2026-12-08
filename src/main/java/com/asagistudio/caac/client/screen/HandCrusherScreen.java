package com.asagistudio.caac.client.screen;

import com.asagistudio.caac.block.machine.hand.HandCrank;
import com.asagistudio.caac.menu.HandCrusherMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

/**
 * A Hand Crusher's screen. The title row says it needs no power. The "Crush" well holds the material, the arrow that
 * fills one turn at a time, and the dust; on its right, the turns so far, the Turn button and "or right-click the
 * block". When the dust would not fit, an orange lamp and "Result full: take the dust out" stand in for the button.
 * Under the well, a line on hoppers; then the player's inventory.
 */
public final class HandCrusherScreen extends AbstractContainerScreen<HandCrusherMenu> {
    private static final Identifier ARROW = Identifier.withDefaultNamespace("container/furnace/burn_progress");
    static final int HEIGHT = HandCrusherMenu.INVENTORY_Y + 82;
    private Button turn;
    private CaacGui.Mouse mouse = new CaacGui.Mouse(0, 0, 0, 0);

    HandCrusherScreen(HandCrusherMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, CaacGui.W, HEIGHT);
        inventoryLabelY = HandCrusherMenu.INVENTORY_Y - 11;
    }

    @Override protected void init() {
        super.init();
        turn = addRenderableWidget(Button.builder(Component.translatable("caac.hand_crusher.turn"), b -> {
            if (minecraft != null && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, HandCrusherMenu.TURN_BUTTON);
        }).bounds(leftPos + HandCrusherMenu.COLUMN_X, topPos + HandCrusherMenu.TURN_Y, HandCrusherMenu.TURN_W, 18).build());
        update();
    }
    @Override protected void containerTick() {
        super.containerTick();
        update();
    }
    /** The button shows while a turn can crush, and can be pressed while there is a material. */
    private void update() {
        var next = menu.next();
        turn.visible = next != HandCrank.Turn.FULL;
        turn.active = next == HandCrank.Turn.TURNED;
    }

    @Override public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        int x = leftPos, y = topPos;
        CaacGui.panel(g, x, y, imageWidth, imageHeight);
        CaacGui.well(g, x + 7, y + HandCrusherMenu.WELL_TOP, x + CaacGui.WELL_RIGHT, y + HandCrusherMenu.WELL_BOTTOM);
        // The arrow from the material to the dust: a dark track, an eighth filled for each turn.
        int arrowX = x + HandCrusherMenu.ARROW_X, arrowY = y + HandCrusherMenu.SLOT_Y;
        CaacGui.inset(g, arrowX, arrowY + 6, arrowX + 22, arrowY + 10);
        int filled = Math.round(menu.turns() * 24F / HandCrank.TURNS);
        if (filled > 0) g.blitSprite(RenderPipelines.GUI_TEXTURED, ARROW, 24, 16, 0, 0, arrowX, arrowY, filled, 16);
        for (var slot : menu.slots) if (slot.isActive()) CaacGui.slot(g, x + slot.x, y + slot.y);
    }

    @Override protected void extractLabels(GuiGraphicsExtractor g, int x, int y) {
        mouse = new CaacGui.Mouse(x, y, leftPos, topPos);
        var free = Component.translatable("caac.hand_crusher.no_power");
        int freeX = CaacGui.TITLE_RIGHT - font.width(free);
        CaacGui.fitted(g, font, title, titleLabelX, titleLabelY, freeX - 4 - titleLabelX, CaacGui.TEXT, mouse);
        g.text(font, free, freeX, 6, CaacGui.MUTED, false);

        g.text(font, Component.translatable("caac.hand_crusher.crush"), 11, HandCrusherMenu.WELL_TOP + 4, CaacGui.TEXT, false);
        int column = HandCrusherMenu.COLUMN_X, width = CaacGui.RIGHT - column;
        CaacGui.fitted(g, font, Component.translatable("caac.hand_crusher.turns", Integer.toString(menu.turns()), Integer.toString(HandCrank.TURNS)),
                column, HandCrusherMenu.TURNS_Y, width, CaacGui.TEXT, mouse);
        if (menu.next() == HandCrank.Turn.FULL) {
            CaacGui.lamp(g, column, HandCrusherMenu.TURN_Y + 6, CaacGui.LAMP_OFF);
            lines(g, Component.translatable("caac.hand_crusher.full"), column + 8, HandCrusherMenu.TURN_Y + 5, width - 8, CaacGui.LAMP_OFF_TEXT);
        } else {
            CaacGui.fitted(g, font, Component.translatable("caac.hand_crusher.or_click"), column, HandCrusherMenu.OR_Y, width, CaacGui.MUTED, mouse);
        }
        lines(g, Component.translatable("caac.hand_crusher.note"), 8, HandCrusherMenu.NOTE_Y, CaacGui.RIGHT - 8, CaacGui.MUTED);
        g.text(font, Component.translatable("container.inventory"), inventoryLabelX, inventoryLabelY, CaacGui.TEXT, false);
    }
    /** {@code text} over two lines at most. */
    private void lines(GuiGraphicsExtractor g, Component text, int x, int y, int width, int color) {
        var split = font.split(text, width);
        for (int i = 0; i < Math.min(2, split.size()); i++) g.text(font, split.get(i), x, y + i * (font.lineHeight + 1), color, false);
    }
}
