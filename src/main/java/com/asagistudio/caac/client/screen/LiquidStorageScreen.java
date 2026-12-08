package com.asagistudio.caac.client.screen;

import com.asagistudio.caac.application.LiquidStorage;
import com.asagistudio.caac.menu.LiquidStorageMenu;
import com.asagistudio.caac.network.transfer.LiquidUnits;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * A Simple Liquid Storage: {@link LiquidStorage#SLOTS} slots like a large chest, each filled with its liquid and the
 * amount in B at the bottom right, the total at the top right, and the player's inventory. Clicking a slot with a
 * container pours in or draws out; hovering a slot tells the amount in mB.
 */
final class LiquidStorageScreen extends AppScreen<LiquidStorageMenu> {
    private static final int COLUMNS = 9, ROWS = LiquidStorage.SLOTS / COLUMNS;

    LiquidStorageScreen(LiquidStorageMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, LiquidStorageMenu.INVENTORY_Y + 80);
        inventoryLabelY = LiquidStorageMenu.INVENTORY_Y - 11;
    }

    /** The slot at label coordinates {@code x, y}, or -1. */
    static int slotAt(double x, double y) {
        double dx = x - LiquidStorageMenu.GRID_X, dy = y - LiquidStorageMenu.GRID_Y;
        if (dx < 0 || dy < 0) return -1;
        int column = (int) (dx / 18), row = (int) (dy / 18);
        if (column >= COLUMNS || row >= ROWS || dx - column * 18 >= 16 || dy - row * 18 >= 16) return -1;
        return row * COLUMNS + column;
    }

    @Override void decorate(GuiGraphicsExtractor g) {
        for (int slot = 0; slot < LiquidStorage.SLOTS; slot++) {
            int x = leftPos + LiquidStorageMenu.GRID_X + slot % COLUMNS * 18, y = topPos + LiquidStorageMenu.GRID_Y + slot / COLUMNS * 18;
            CaacGui.slot(g, x, y);
            var liquid = menu.slot(slot);
            if (!liquid.isEmpty()) LiquidRender.fill(g, liquid.getFluid(), x, y, 16, 16);
        }
    }

    @Override protected void extractLabels(GuiGraphicsExtractor g, int x, int y) {
        var mouse = mouse(x, y);
        heading(g, mouse);
        g.text(font, Component.translatable("caac.liquid_storage.contents"), 8, LiquidStorageMenu.GRID_Y - 11, CaacGui.TEXT, false);
        TransferText.right(g, font, Component.translatable("caac.liquid_storage.total", LiquidUnits.bucketsTenths(menu.total()),
                LiquidUnits.buckets((long) LiquidStorage.SLOTS * LiquidStorage.SLOT_MB)), CaacGui.RIGHT, LiquidStorageMenu.GRID_Y - 11, CaacGui.MUTED);
        for (int slot = 0; slot < LiquidStorage.SLOTS; slot++) {
            var liquid = menu.slot(slot);
            if (liquid.isEmpty()) continue;
            int sx = LiquidStorageMenu.GRID_X + slot % COLUMNS * 18, sy = LiquidStorageMenu.GRID_Y + slot / COLUMNS * 18;
            var count = LiquidUnits.buckets(liquid.getAmount());
            g.text(font, Component.literal(count), sx + 17 - font.width(count), sy + 9, 0xFFFFFFFF, true);
        }
        g.text(font, Component.translatable("container.inventory"), inventoryLabelX, inventoryLabelY, CaacGui.TEXT, false);
        int hovered = slotAt(x - leftPos, y - topPos);
        if (hovered >= 0 && menu.getCarried().isEmpty()) {
            var liquid = menu.slot(hovered);
            var amount = Component.translatable("caac.liquid_storage.amount", LiquidUnits.milli(liquid.getAmount()),
                    LiquidUnits.milli(LiquidStorage.SLOT_MB)).withStyle(ChatFormatting.GRAY);
            var name = liquid.isEmpty() ? Component.translatable("caac.liquid.empty") : liquid.getHoverName();
            g.setComponentTooltipForNextFrame(font, List.of(name, amount), x, y);
        }
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int slot = slotAt(event.x() - leftPos, event.y() - topPos);
        if (slot >= 0) {
            if (!menu.getCarried().isEmpty()) send("slot", "", slot);
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }
}
