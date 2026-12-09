package com.asagistudio.caac.client.screen;

import com.asagistudio.caac.block.machine.hand.HandCrank;
import com.asagistudio.caac.menu.HandMachineMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

/**
 * A hand machine's screen. These are not electronics, so it is drawn in the grey of the game's own screens, not in
 * CaaC's blue-green. It only puts the material in and takes the result out: there is no button to turn the crank. The
 * well holds the material, the arrow that fills one turn at a time, and the result; on its right, the turns so far and
 * "close this and right-click the block to turn it", or in red "Result full" when the result would not fit. Under the
 * well, a line on hoppers; then the player's inventory.
 */
public final class HandMachineScreen extends AbstractContainerScreen<HandMachineMenu> {
    private static final Identifier ARROW = Identifier.withDefaultNamespace("container/furnace/burn_progress");
    /** The colours of the game's own screens. */
    static final int EDGE = 0xff000000, PANEL = 0xffc6c6c6, HILITE = 0xffffffff, SHADE = 0xff555555,
            SLOT_DARK = 0xff373737, SLOT_FILL = 0xff8b8b8b, TEXT = 0xff404040, FULL = 0xffa02020;
    static final int HEIGHT = HandMachineMenu.INVENTORY_Y + 82;
    private CaacGui.Mouse mouse = new CaacGui.Mouse(0, 0, 0, 0);

    HandMachineScreen(HandMachineMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, CaacGui.W, HEIGHT);
        inventoryLabelY = HandMachineMenu.INVENTORY_Y - 11;
    }

    @Override public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        int x = leftPos, y = topPos, w = imageWidth, h = imageHeight;
        // The game's panel: a black edge with cut corners, a white light on the top and left, a grey shade below.
        g.fill(x + 1, y, x + w - 1, y + h, EDGE);
        g.fill(x, y + 1, x + w, y + h - 1, EDGE);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, PANEL);
        g.fill(x + 1, y + 1, x + w - 3, y + 3, HILITE);
        g.fill(x + 1, y + 1, x + 3, y + h - 3, HILITE);
        g.fill(x + 3, y + h - 3, x + w - 1, y + h - 1, SHADE);
        g.fill(x + w - 3, y + 3, x + w - 1, y + h - 1, SHADE);
        // The well: a line above and below, as the game separates parts of a screen.
        g.fill(x + 7, y + HandMachineMenu.WELL_TOP, x + CaacGui.WELL_RIGHT, y + HandMachineMenu.WELL_TOP + 1, SHADE);
        g.fill(x + 7, y + HandMachineMenu.WELL_BOTTOM, x + CaacGui.WELL_RIGHT, y + HandMachineMenu.WELL_BOTTOM + 1, HILITE);
        // The arrow from the material to the result: a grey track, filled a turn at a time.
        int arrowX = x + HandMachineMenu.ARROW_X, arrowY = y + HandMachineMenu.SLOT_Y;
        g.fill(arrowX, arrowY + 6, arrowX + 22, arrowY + 10, SLOT_FILL);
        int filled = Math.round(menu.turns() * 24F / menu.work().turns());
        if (filled > 0) g.blitSprite(RenderPipelines.GUI_TEXTURED, ARROW, 24, 16, 0, 0, arrowX, arrowY, filled, 16);
        for (var slot : menu.slots) if (slot.isActive()) slot(g, x + slot.x, y + slot.y);
    }
    /** The game's slot: dark on the top and left, white on the bottom and right. */
    private static void slot(GuiGraphicsExtractor g, int x, int y) {
        g.fill(x - 1, y - 1, x + 17, y + 17, HILITE);
        g.fill(x - 1, y - 1, x + 16, y + 16, SLOT_DARK);
        g.fill(x, y, x + 16, y + 16, SLOT_FILL);
    }

    @Override protected void extractLabels(GuiGraphicsExtractor g, int x, int y) {
        mouse = new CaacGui.Mouse(x, y, leftPos, topPos);
        var free = Component.translatable("caac.hand_machine.no_power");
        int freeX = CaacGui.TITLE_RIGHT - font.width(free);
        CaacGui.fitted(g, font, title, titleLabelX, titleLabelY, freeX - 4 - titleLabelX, TEXT, mouse);
        g.text(font, free, freeX, 6, TEXT, false);

        g.text(font, Component.translatable("caac." + menu.work().id() + ".verb"), 11, HandMachineMenu.WELL_TOP + 4, TEXT, false);
        int column = HandMachineMenu.COLUMN_X, width = CaacGui.RIGHT - column;
        CaacGui.fitted(g, font, Component.translatable("caac.hand_machine.turns", Integer.toString(menu.turns()), Integer.toString(menu.work().turns())),
                column, HandMachineMenu.TURNS_Y, width, TEXT, mouse);
        boolean full = menu.next() == HandCrank.Turn.FULL;
        lines(g, Component.translatable(full ? "caac.hand_machine.full" : "caac.hand_machine.click"), column, HandMachineMenu.CLICK_Y, width, full ? FULL : TEXT);
        lines(g, Component.translatable("caac.hand_machine.note"), 8, HandMachineMenu.NOTE_Y, CaacGui.RIGHT - 8, TEXT);
        g.text(font, Component.translatable("container.inventory"), inventoryLabelX, inventoryLabelY, TEXT, false);
    }
    /** {@code text} over two lines at most. */
    private void lines(GuiGraphicsExtractor g, Component text, int x, int y, int width, int color) {
        var split = font.split(text, width);
        for (int i = 0; i < Math.min(2, split.size()); i++) g.text(font, split.get(i), x, y + i * (font.lineHeight + 1), color, false);
    }
}
