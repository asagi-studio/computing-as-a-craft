package com.asagistudio.caac.client.screen;

import com.asagistudio.caac.menu.CraftMqMenu;
import com.asagistudio.caac.network.transfer.TransferStatus;
import com.asagistudio.caac.network.transfer.LiquidUnits;
import java.util.Optional;
import java.util.function.IntUnaryOperator;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * A Simple CraftMQ: the topic's bar and lag, the item that goes next, the consumer that reads it, and two graphs of
 * the last minute: events in and out per second, and the lag.
 */
final class CraftMqScreen extends AppScreen<CraftMqMenu> {
    private static final int IN = 0xff3fa34a, OUT = 0xff4f8fd0;
    private static final int GRAPH_X0 = 8, GRAPH_X1 = CaacGui.W - 8;
    private static final int EVENTS_TOP = 106, EVENTS_BOTTOM = 138, LAG_TOP = 154, LAG_BOTTOM = 182;

    CraftMqScreen(CraftMqMenu menu, Inventory inventory, Component title) { super(menu, inventory, title, 202); }

    @Override void decorate(GuiGraphicsExtractor g) {
        int x = leftPos, y = topPos;
        CaacGui.well(g, x + 7, y + 16, x + CaacGui.WELL_RIGHT, y + 92);
        // The topic: how much of its capacity waits.
        CaacGui.inset(g, x + 11, y + 29, x + CaacGui.RIGHT, y + 35);
        int filled = (int)Math.round((CaacGui.RIGHT - 11.0) * Math.min(1.0, (double)menu.lag() / ((long) menu.capacity() * LiquidUnits.ITEM_WEIGHT)));
        g.fill(x + 11, y + 29, x + 11 + filled, y + 35, menu.lag() >= (long) menu.capacity() * LiquidUnits.ITEM_WEIGHT ? CaacGui.LAMP_OFF : CaacGui.LAMP_ON);
        int n = menu.history();
        int peak = 1;
        for (int i = 0; i < n; i++) peak = Math.max(peak, Math.max(menu.in(i), menu.out(i)));
        graph(g, EVENTS_TOP, EVENTS_BOTTOM, menu::in, peak, IN);
        graph(g, EVENTS_TOP, EVENTS_BOTTOM, menu::out, peak, OUT);
        int lagPeak = 1;
        for (int i = 0; i < n; i++) lagPeak = Math.max(lagPeak, menu.lagAt(i));
        graph(g, LAG_TOP, LAG_BOTTOM, menu::lagAt, lagPeak, CaacGui.LAMP_OFF);
    }
    /** A line of the last minute, oldest on the left, scaled so {@code peak} reaches the top. */
    private void graph(GuiGraphicsExtractor g, int top, int bottom, IntUnaryOperator value, int peak, int color) {
        int x0 = leftPos + GRAPH_X0, x1 = leftPos + GRAPH_X1, y0 = topPos + top, y1 = topPos + bottom;
        if (color != OUT) CaacGui.inset(g, x0, y0, x1, y1);
        int n = menu.history();
        int lastX = -1, lastY = -1;
        for (int i = 0; i < n; i++) {
            int px = x0 + (x1 - x0 - 1) * i / (n - 1);
            int py = y1 - 1 - (int)Math.round((double)(y1 - y0 - 2) * Math.min(value.applyAsInt(i), peak) / peak);
            if (lastX >= 0) {
                for (int sx = lastX; sx <= px; sx++) {
                    int sy = lastY + (py - lastY) * (sx - lastX) / Math.max(1, px - lastX);
                    g.fill(sx, Math.min(sy, lastY), sx + 1, Math.max(sy, lastY) + 1, color);
                    lastY = sy;
                }
            }
            lastX = px;
            lastY = py;
        }
    }

    @Override protected void extractLabels(GuiGraphicsExtractor g, int x, int y) {
        var mouse = mouse(x, y);
        heading(g, mouse);
        g.text(font, Component.translatable("caac.craftmq.topic"), 11, 19, CaacGui.TEXT, false);
        TransferText.right(g, font, Component.translatable("caac.craftmq.lag", LiquidUnits.units(menu.lag()),
                DeviceScreen.number(menu.capacity())), CaacGui.RIGHT, 19, CaacGui.MUTED);
        var next = menu.getSlot(0).getItem();
        CaacGui.fitted(g, font, next.isEmpty() ? Component.translatable("caac.craftmq.next_none")
                : Component.translatable("caac.craftmq.next", next.getHoverName()), 32, CraftMqMenu.NEXT_Y + 4, CaacGui.RIGHT - 32, CaacGui.TEXT, mouse);
        var reader = menu.reader();
        if (reader.isPresent()) {
            var status = menu.readerStatus();
            TransferText.lampLine(g, font, 11, 70, CaacGui.RIGHT - 11, Component.translatable("caac.craftmq.consumer", reader.get(),
                    TransferText.status(status, Optional.empty(), "2.5")), status.fine(), 1, mouse);
        } else {
            TransferText.lampLine(g, font, 11, 70, CaacGui.RIGHT - 11, Component.translatable("caac.craftmq.no_consumer"), false, 1, mouse);
        }
        if (menu.unrouted() > 0) g.text(font, Component.translatable("caac.craftmq.unrouted", LiquidUnits.units(menu.unrouted())),
                11, 82, CaacGui.LAMP_OFF_TEXT, false);
        g.text(font, Component.translatable("caac.craftmq.events"), GRAPH_X0, EVENTS_TOP - 10, CaacGui.TEXT, false);
        var legendOut = Component.translatable("caac.craftmq.out");
        var legendIn = Component.translatable("caac.craftmq.in");
        TransferText.right(g, font, legendOut, CaacGui.TITLE_RIGHT, EVENTS_TOP - 10, OUT);
        TransferText.right(g, font, legendIn, CaacGui.TITLE_RIGHT - font.width(legendOut) - 8, EVENTS_TOP - 10, IN);
        g.text(font, Component.translatable("caac.craftmq.lag_graph"), GRAPH_X0, LAG_TOP - 10, CaacGui.TEXT, false);
        g.text(font, Component.literal("-60s"), GRAPH_X0, LAG_BOTTOM + 3, CaacGui.MUTED, false);
        TransferText.right(g, font, Component.translatable("caac.craftmq.now"), CaacGui.TITLE_RIGHT, LAG_BOTTOM + 3, CaacGui.MUTED);
    }
}
