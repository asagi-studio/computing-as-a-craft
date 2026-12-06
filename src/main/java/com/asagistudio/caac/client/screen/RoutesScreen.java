package com.asagistudio.caac.client.screen;

import com.asagistudio.caac.menu.RoutesMenu;
import com.asagistudio.caac.network.payload.RouteEdit;
import com.asagistudio.caac.network.routing.RouteTable;
import com.asagistudio.caac.network.topology.CableKind;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * A Basic Router's route table. The top table shows its two NICs (LAN and WAN) with their subnets; the list below
 * shows its static routes as destination and next hop columns. The entry well takes the destination the way the
 * router screen takes a subnet, network address and prefix length in separate fields, so each label sits over its
 * own field. Clicking a route copies it into the fields so it can be changed or removed.
 */
final class RoutesScreen extends AbstractContainerScreen<RoutesMenu> {
    private static final int PLAIN = 0xffe6eeed;
    private static final int DETAIL = 0xffa9bcba;
    private static final int LIST_LEFT = 8;
    private static final int LIST_RIGHT = 240;
    private static final int NIC_TOP = 31;
    private static final int SUBNET_X = 58;
    private static final int ROUTER_IP_X = 158;
    private static final int ROUTES_TOP = 73;
    private static final int ROUTES_BOTTOM = 147;
    private static final int ENTRY_TOP = 153, ENTRY_HEIGHT = 70;
    /** The entry: destination and its prefix on the first row, the next hop with Add and Remove on the second. */
    static final int DEST_X = 11, PREFIX_X = DEST_X + CaacGui.IP_W + 12, PREFIX_W = 24, ROW_2 = 35, HINT_X = PREFIX_X + PREFIX_W + 8;
    private EditBox destination;
    private EditBox prefix;
    private EditBox nextHop;

    RoutesScreen(RoutesMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, CaacGui.W, ENTRY_TOP + ENTRY_HEIGHT + 7);
    }

    @Override protected void init() {
        super.init();
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), button ->
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 0))
            .bounds(leftPos + imageWidth - 50, topPos + 3, 44, 14).build());
        addRenderableWidget(new RouteList(leftPos + LIST_LEFT, topPos + ROUTES_TOP + 16, LIST_RIGHT - LIST_LEFT,
                ROUTES_BOTTOM - ROUTES_TOP - 16, font, menu.view().routes(), this::isEntered, this::pick));
        destination = input(DEST_X, 15, CaacGui.IP_W, 18, "[0-9./]*", "caac.routes.destination");
        prefix = input(PREFIX_X, 15, PREFIX_W, 2, "[0-9]*", "caac.routes.prefix");
        nextHop = input(DEST_X, ROW_2 + 11, CaacGui.IP_W, 15, "[0-9.]*", "caac.routes.next_hop");
        // Typing or pasting "192.168.1.0/24" into the destination moves the prefix into its own field.
        destination.setResponder(text -> {
            int slash = text.indexOf('/');
            if (slash < 0) return;
            prefix.setValue(text.substring(slash + 1).replace("/", ""));
            destination.setValue(text.substring(0, slash));
            setFocused(prefix);
        });
        addRenderableWidget(Button.builder(Component.translatable("caac.routes.add"), button -> send(true))
            .bounds(leftPos + CaacGui.RIGHT - 113, topPos + ENTRY_TOP + ROW_2 + 10, 50, 18).build());
        addRenderableWidget(Button.builder(Component.translatable("caac.routes.remove"), button -> send(false))
            .bounds(leftPos + CaacGui.RIGHT - 60, topPos + ENTRY_TOP + ROW_2 + 10, 60, 18).build());
    }

    private EditBox input(int x, int y, int width, int length, String allowed, String name) {
        var box = new EditBox(font, leftPos + x, topPos + ENTRY_TOP + y, width, 16, Component.translatable(name));
        box.setMaxLength(length);
        box.setFilter(text -> text.matches(allowed));
        return addRenderableWidget(box);
    }

    private String enteredDestination() {
        return prefix.getValue().isEmpty() ? destination.getValue() : destination.getValue() + "/" + prefix.getValue();
    }

    private boolean isEntered(RoutesMenu.Entry entry) {
        return destination != null && entry.route().destination().toString().equals(enteredDestination())
                && entry.route().nextHop().toString().equals(nextHop.getValue());
    }

    private void pick(RoutesMenu.Entry entry) {
        var subnet = entry.route().destination();
        prefix.setValue(Integer.toString(subnet.prefix()));
        destination.setValue(subnet.network().toString());
        nextHop.setValue(entry.route().nextHop().toString());
    }

    private void send(boolean add) {
        ClientPacketDistributor.sendToServer(new RouteEdit(menu.containerId, add, enteredDestination(), nextHop.getValue()));
    }

    @Override public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        for (var child : children()) {
            if (child instanceof RouteList list && list.isMouseOver(x, y)) return list.mouseScrolled(x, y, scrollX, scrollY);
        }
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    @Override public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        int x = leftPos, y = topPos;
        CaacGui.panel(g, x, y, imageWidth, imageHeight);
        CaacGui.inset(g, x + LIST_LEFT, y + NIC_TOP, x + LIST_RIGHT, y + NIC_TOP + 26);
        CaacGui.inset(g, x + LIST_LEFT, y + ROUTES_TOP, x + LIST_RIGHT, y + ROUTES_BOTTOM);
        g.fill(x + LIST_LEFT + 3, y + ROUTES_TOP + 13, x + LIST_RIGHT - 3, y + ROUTES_TOP + 14, CaacGui.LIST_RULE);
        CaacGui.well(g, x + 7, y + ENTRY_TOP, x + CaacGui.WELL_RIGHT, y + ENTRY_TOP + ENTRY_HEIGHT);
    }

    @Override protected void extractLabels(GuiGraphicsExtractor g, int x, int y) {
        g.text(font, title, titleLabelX, titleLabelY, CaacGui.TEXT, false);

        g.text(font, Component.translatable("caac.routes.connected"), 8, 21, CaacGui.TEXT, false);
        g.text(font, Component.translatable("caac.routes.router_ip"), ROUTER_IP_X, 21, CaacGui.MUTED, false);
        int rowY = NIC_TOP + 2;
        for (var kind : CableKind.values()) {
            // The lamp shows the cable and the columns show the address; either can be there without the other.
            var nic = menu.view().nic(kind);
            CaacGui.lamp(g, LIST_LEFT + 4, rowY + 1, menu.view().linked(kind) ? CaacGui.LAMP_ON : CaacGui.LAMP_OFF);
            g.text(font, CaacGui.nicName(kind.key()), LIST_LEFT + 13, rowY, PLAIN, false);
            if (nic.isPresent()) {
                g.text(font, Component.literal(nic.get().iface().subnet().toString()), SUBNET_X, rowY, PLAIN, false);
                g.text(font, Component.literal(nic.get().iface().address().toString()), ROUTER_IP_X, rowY, DETAIL, false);
            } else {
                g.text(font, Component.translatable("caac.routes.not_set"), SUBNET_X, rowY, DETAIL, false);
            }
            rowY += 12;
        }

        g.text(font, Component.translatable("caac.routes.static"), 8, ROUTES_TOP - 10, CaacGui.TEXT, false);
        var count = Component.translatable("caac.routes.count",
                Integer.toString(menu.view().routes().size()), Integer.toString(RouteTable.MAX_ROUTES));
        g.text(font, count, LIST_RIGHT - font.width(count), ROUTES_TOP - 10, CaacGui.MUTED, false);
        g.text(font, Component.translatable("caac.routes.destination"), LIST_LEFT + RouteList.DESTINATION_X, ROUTES_TOP + 3, DETAIL, false);
        g.text(font, Component.translatable("caac.routes.next_hop"), LIST_LEFT + RouteList.NEXT_HOP_X, ROUTES_TOP + 3, DETAIL, false);

        // Each heading sits right above its own field.
        g.text(font, Component.translatable("caac.routes.destination"), DEST_X, ENTRY_TOP + 4, CaacGui.TEXT, false);
        g.text(font, Component.translatable("caac.routes.prefix"), PREFIX_X, ENTRY_TOP + 4, CaacGui.TEXT, false);
        g.text(font, Component.literal("/"), DEST_X + CaacGui.IP_W + 4, ENTRY_TOP + 19, CaacGui.TEXT, false);
        g.text(font, Component.translatable("caac.routes.next_hop"), DEST_X, ENTRY_TOP + ROW_2, CaacGui.TEXT, false);
        int hintY = ENTRY_TOP + 15;
        for (var line : font.split(Component.translatable("caac.routes.hint"), CaacGui.RIGHT - HINT_X)) {
            g.text(font, line, HINT_X, hintY, CaacGui.MUTED, false);
            hintY += 10;
        }
    }

    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        return CaacGui.typing(getFocused(), event) || super.keyPressed(event);
    }
}
