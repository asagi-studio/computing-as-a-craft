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
    /** A route's port field, and its Set button between the port and the route's state. */
    static final int ROUTE_X = 33, ROUTE_PORT_W = 32, ROUTE_SET_X = 179, ROUTE_SET_W = 28;
    private static final int ROUTES_BOTTOM = ConsumerMenu.ROUTES_Y + TransferSettings.CONSUMER_ROUTES * ConsumerMenu.ROUTE_STEP;

    private Fields source;
    private final Fields[] routes = new Fields[TransferSettings.CONSUMER_ROUTES];

    ConsumerScreen(ConsumerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, ConsumerMenu.INVENTORY_Y + 80);
        inventoryLabelY = ConsumerMenu.INVENTORY_Y - 11;
    }

    @Override protected void init() {
        super.init();
        source = fields(11, 34, 14, CaacGui.PORT_W, menu.source, menu::sourceShows);
        button(CaacGui.ROW_SET_X, 33, CaacGui.ROW_SET_W, 16, Component.translatable("caac.set"), () -> send("source", source));
        for (int i = 0; i < TransferSettings.CONSUMER_ROUTES; i++) {
            int y = ConsumerMenu.ROUTES_Y + i * ConsumerMenu.ROUTE_STEP;
            int index = i;
            var route = routes[i] = fields(ROUTE_X, y + 1, 14, ROUTE_PORT_W, menu.destinations[i],
                    (typed, port) -> menu.routeShows(index, typed, port));
            String action = "route" + i;
            button(ROUTE_SET_X, y + 1, ROUTE_SET_W, 14, Component.translatable("caac.set"), () -> send(action, route));
        }
    }

    @Override void decorate(GuiGraphicsExtractor g) {
        CaacGui.well(g, leftPos + 7, topPos + 20, leftPos + CaacGui.WELL_RIGHT, topPos + 52);
        CaacGui.well(g, leftPos + 7, topPos + 56, leftPos + CaacGui.WELL_RIGHT, topPos + ROUTES_BOTTOM);
    }

    @Override protected void extractLabels(GuiGraphicsExtractor g, int x, int y) {
        var mouse = mouse(x, y);
        heading(g, mouse);
        g.text(font, Component.translatable("container.inventory"), inventoryLabelX, inventoryLabelY, CaacGui.TEXT, false);
        g.text(font, Component.translatable("caac.consumer.read_from"), 11, 24, CaacGui.TEXT, false);
        fieldState(g, source, menu.sourceApp(), menu.sourceNote(), 80, 24, mouse);
        g.text(font, Component.translatable("caac.consumer.routes"), 11, 60, CaacGui.TEXT, false);
        for (int i = 0; i < TransferSettings.CONSUMER_ROUTES; i++) {
            int rowY = ConsumerMenu.ROUTES_Y + i * ConsumerMenu.ROUTE_STEP;
            var status = menu.routeStatus(i);
            // A route has no room for a line under it: hovering its field tells what its name stands for.
            var note = menu.routeNote(i);
            var field = routes[i];
            if (field.showsSaved()) TransferText.nameNote(field.savedText(), note).ifPresent(text -> fieldHover(g, field, text, mouse));
            String word = switch (status) {
                case SENDING -> "sent";
                case FULL -> "full";
                case IDLE -> "idle";
                default -> "wait";
            };
            TransferText.right(g, font, Component.translatable("caac.consumer.route." + word), CaacGui.RIGHT, rowY + 4,
                    status == TransferStatus.IDLE ? CaacGui.MUTED : status.fine() ? CaacGui.LAMP_ON_TEXT : CaacGui.LAMP_OFF_TEXT);
        }
        var status = menu.status();
        TransferText.lampLine(g, font, 8, ROUTES_BOTTOM + 8, CaacGui.W - 16,
                TransferText.status(status, Optional.empty(), "2.5"), status.fine(), 2, mouse);
    }
}
