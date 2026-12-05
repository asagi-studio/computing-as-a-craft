package com.asagistudio.caac.client.screen;

import com.asagistudio.caac.menu.TransporterMenu;
import com.asagistudio.caac.network.transfer.TransferStatus;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** A Simple Data Transporter: From and To as "IP : port", the filter, the speed with "-" and "+", and its state. */
final class TransporterScreen extends AppScreen<TransporterMenu> {
    TransporterScreen(TransporterMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, TransporterMenu.INVENTORY_Y + 78);
        inventoryLabelX = 27;
        inventoryLabelY = TransporterMenu.INVENTORY_Y - 11;
    }

    @Override protected void init() {
        super.init();
        var from = fields(11, 30, 96, 30, menu.from);
        button(148, 29, 55, 18, Component.translatable("caac.set"), () -> send("from", from));
        var to = fields(11, 62, 96, 30, menu.to);
        button(148, 61, 55, 18, Component.translatable("caac.set"), () -> send("to", to));
        button(118, 124, 20, 16, Component.literal("−"), () -> send("slower", "", 0));
        button(183, 124, 20, 16, Component.literal("+"), () -> send("faster", "", 0));
    }

    @Override void decorate(GuiGraphicsExtractor g) {
        CaacGui.well(g, leftPos + 7, topPos + 16, leftPos + 207, topPos + 86);
    }

    @Override protected void extractLabels(GuiGraphicsExtractor g, int x, int y) {
        g.text(font, title, titleLabelX, titleLabelY, CaacGui.TEXT, false);
        g.text(font, Component.translatable("container.inventory"), inventoryLabelX, inventoryLabelY, CaacGui.TEXT, false);
        g.text(font, Component.translatable("caac.transporter.from"), 11, 20, CaacGui.TEXT, false);
        TransferText.right(g, font, app(menu.fromApp()), 203, 20, CaacGui.MUTED);
        g.text(font, Component.literal(":"), 109, 34, CaacGui.TEXT, false);
        g.text(font, Component.translatable("caac.transporter.to"), 11, 52, CaacGui.TEXT, false);
        TransferText.right(g, font, app(menu.toApp()), 203, 52, CaacGui.MUTED);
        g.text(font, Component.literal(":"), 109, 66, CaacGui.TEXT, false);
        g.text(font, Component.translatable("caac.transporter.filter"), 11, TransporterMenu.FILTER_Y - 11, CaacGui.TEXT, false);
        g.text(font, Component.translatable("caac.transporter.speed"), 11, 128, CaacGui.TEXT, false);
        var speed = Component.translatable("caac.transporter.rate", menu.speed().perSecond());
        CaacGui.centered(g, font, speed, 160, 128, CaacGui.TEXT);
        var status = menu.status();
        TransferText.lampLine(g, font, 11, 146, 192,
                TransferText.status(status, com.asagistudio.caac.menu.AppMenu.service(menu.statusService()), menu.speed().perSecond()), status.fine());
    }
}
