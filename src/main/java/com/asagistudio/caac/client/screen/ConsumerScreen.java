package com.asagistudio.caac.client.screen;

import com.asagistudio.caac.menu.ConsumerMenu;
import com.asagistudio.caac.network.transfer.TransferSettings;
import com.asagistudio.caac.network.transfer.TransferStatus;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** A Simple Consumer: the CraftMQ it reads from, and its routes, each "item → IP : port" with what it last did. */
final class ConsumerScreen extends AppScreen<ConsumerMenu> {
    ConsumerScreen(ConsumerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, ConsumerMenu.INVENTORY_Y + 78);
        inventoryLabelX = 27;
        inventoryLabelY = ConsumerMenu.INVENTORY_Y - 11;
    }

    @Override protected void init() {
        super.init();
        var source = fields(11, 30, 96, 30, menu.source);
        button(148, 29, 55, 18, Component.translatable("caac.set"), () -> send("source", source));
        for (int i = 0; i < TransferSettings.CONSUMER_ROUTES; i++) {
            int y = ConsumerMenu.ROUTES_Y + i * ConsumerMenu.ROUTE_STEP;
            var route = fields(42, y, 72, 24, menu.destinations[i]);
            String action = "route" + i;
            button(148, y - 1, 28, 18, Component.translatable("caac.set"), () -> send(action, route));
        }
    }

    @Override void decorate(GuiGraphicsExtractor g) {
        CaacGui.well(g, leftPos + 7, topPos + 16, leftPos + 207, topPos + 52);
        CaacGui.well(g, leftPos + 7, topPos + 56, leftPos + 207, topPos + ConsumerMenu.ROUTES_Y + 3 * ConsumerMenu.ROUTE_STEP);
    }

    @Override protected void extractLabels(GuiGraphicsExtractor g, int x, int y) {
        g.text(font, title, titleLabelX, titleLabelY, CaacGui.TEXT, false);
        g.text(font, Component.translatable("container.inventory"), inventoryLabelX, inventoryLabelY, CaacGui.TEXT, false);
        g.text(font, Component.translatable("caac.consumer.read_from"), 11, 20, CaacGui.TEXT, false);
        TransferText.right(g, font, app(menu.sourceApp()), 203, 20, CaacGui.MUTED);
        g.text(font, Component.literal(":"), 109, 34, CaacGui.TEXT, false);
        g.text(font, Component.translatable("caac.consumer.routes"), 11, 60, CaacGui.TEXT, false);
        for (int i = 0; i < TransferSettings.CONSUMER_ROUTES; i++) {
            int rowY = ConsumerMenu.ROUTES_Y + i * ConsumerMenu.ROUTE_STEP;
            g.text(font, Component.literal("→"), 31, rowY + 4, CaacGui.TEXT, false);
            g.text(font, Component.literal(":"), 115, rowY + 4, CaacGui.TEXT, false);
            var status = menu.routeStatus(i);
            String word = switch (status) {
                case SENDING -> "sent";
                case FULL -> "full";
                case IDLE -> "idle";
                default -> "wait";
            };
            g.text(font, Component.translatable("caac.consumer.route." + word), 179, rowY + 4,
                    status == TransferStatus.IDLE ? CaacGui.MUTED : status.fine() ? CaacGui.LAMP_ON_TEXT : CaacGui.LAMP_OFF_TEXT, false);
        }
        var status = menu.status();
        TransferText.lampLine(g, font, 11, ConsumerMenu.ROUTES_Y + 3 * ConsumerMenu.ROUTE_STEP + 4, 192,
                TransferText.status(status, Optional.empty(), "2.5"), status.fine());
    }
}
