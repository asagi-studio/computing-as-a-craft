package com.asagistudio.caac.client.screen;

import com.asagistudio.caac.client.screen.ReportList.Row;
import com.asagistudio.caac.menu.RoutesMenu;
import com.asagistudio.caac.network.payload.RouteEdit;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/** A Basic Router's connected subnets and static routes; a route row fills the inputs so it can be edited or removed. */
final class RoutesScreen extends AbstractContainerScreen<RoutesMenu> {
    private static final int TEXT = 0xff253537;
    private static final int PLAIN = 0xffe6eeed;
    private static final int HEADER = 0xffffffff;
    private static final int GOOD = 0xff9be79b;
    private static final int BAD = 0xffff8a80;
    private EditBox destination;
    private EditBox nextHop;

    RoutesScreen(RoutesMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 248, 222);
    }

    @Override protected void init() {
        super.init();
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), button ->
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 0))
            .bounds(leftPos + imageWidth - 50, topPos + 3, 44, 14).build());
        addRenderableWidget(new ReportList(leftPos + 8, topPos + 18, imageWidth - 16, 128, font, rows()));
        destination = input(8, 163, 112, 18, "[0-9./]*", "caac.routes.destination");
        nextHop = input(124, 163, 84, 15, "[0-9.]*", "caac.routes.next_hop");
        addRenderableWidget(Button.builder(Component.translatable("caac.routes.add"), button -> send(true))
            .bounds(leftPos + 8, topPos + 186, 60, 18).build());
        addRenderableWidget(Button.builder(Component.translatable("caac.routes.remove"), button -> send(false))
            .bounds(leftPos + 72, topPos + 186, 60, 18).build());
    }

    private EditBox input(int x, int y, int width, int length, String allowed, String hint) {
        var box = new EditBox(font, leftPos + x, topPos + y, width, 16, Component.translatable(hint));
        box.setHint(Component.translatable(hint));
        box.setMaxLength(length);
        box.setFilter(text -> text.matches(allowed));
        return addRenderableWidget(box);
    }

    private List<Row> rows() {
        var rows = new ArrayList<Row>();
        var view = menu.view();
        rows.add(Row.plain(Component.translatable("caac.routes.connected"), HEADER));
        if (view.connected().isEmpty()) rows.add(Row.plain(Component.translatable("caac.routes.no_connected"), PLAIN));
        for (var connected : view.connected()) {
            rows.add(Row.plain(Component.translatable("caac.routes.connected_row", connected.iface().subnet().toString(),
                    Component.translatable("caac." + connected.face().getSerializedName()), connected.iface().address().toString()), PLAIN));
        }
        rows.add(Row.plain(Component.translatable("caac.routes.static", Integer.toString(view.routes().size())), HEADER));
        if (view.routes().isEmpty()) rows.add(Row.plain(Component.translatable("caac.routes.none"), PLAIN));
        for (var entry : view.routes()) {
            var route = entry.route();
            boolean ok = entry.problem().isEmpty();
            var detail = ok ? Component.translatable("caac.diag.route_ok")
                    : Component.translatable("caac.diag.route_problem." + entry.problem(), route.nextHop().toString());
            rows.add(new Row(Component.translatable("caac.diag.route", route.destination().toString(), route.nextHop().toString()),
                    detail, ok ? GOOD : BAD, () -> {
                        destination.setValue(route.destination().toString());
                        nextHop.setValue(route.nextHop().toString());
                    }));
        }
        return rows;
    }

    private void send(boolean add) {
        ClientPacketDistributor.sendToServer(new RouteEdit(menu.containerId, add, destination.getValue(), nextHop.getValue()));
    }

    @Override public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        for (var child : children()) {
            if (child instanceof ReportList list && list.isMouseOver(x, y)) return list.mouseScrolled(x, y, scrollX, scrollY);
        }
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    @Override public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        g.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xffbdcbc9);
    }

    @Override protected void extractLabels(GuiGraphicsExtractor g, int x, int y) {
        g.text(font, title, titleLabelX, titleLabelY, TEXT, false);
        g.text(font, Component.translatable("caac.routes.destination"), 8, 152, TEXT, false);
        g.text(font, Component.translatable("caac.routes.next_hop"), 124, 152, TEXT, false);
    }
}
