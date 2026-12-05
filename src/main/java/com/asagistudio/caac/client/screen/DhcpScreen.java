package com.asagistudio.caac.client.screen;

import com.asagistudio.caac.menu.DhcpMenu;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.payload.DhcpScopeEdit;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/** Chooses which hosts of the router subnet the DHCP server leases: one checkbox per address, plus Select All. */
final class DhcpScreen extends AbstractContainerScreen<DhcpMenu> {
    private static final int TEXT = CaacGui.TEXT;
    private DhcpScopeList list;

    DhcpScreen(DhcpMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, CaacGui.W, 200);
    }

    @Override protected void init() {
        super.init();
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), button ->
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 0))
            .bounds(leftPos + imageWidth - 48, topPos + 3, 42, 14).build());
        menu.view().subnet().ifPresent(subnet -> {
            addRenderableWidget(new SelectAllBox(leftPos + 8, topPos + 31, font, Component.translatable("caac.dhcp.select_all"),
                    () -> menu.scope().offersAll(subnet), this::toggleAll));
            list = addRenderableWidget(new DhcpScopeList(leftPos + 8, topPos + 52, imageWidth - 16, imageHeight - 60,
                    font, subnet, menu, this::toggle));
        });
    }

    private void toggle(Ipv4Address address) { send(DhcpMenu.Edit.TOGGLE, address); }
    /** Checks every host, or clears them all when every host is already checked. */
    private void toggleAll() {
        var subnet = menu.view().subnet().orElseThrow();
        send(menu.scope().offersAll(subnet) ? DhcpMenu.Edit.OFFER_NONE : DhcpMenu.Edit.OFFER_ALL, menu.view().server());
    }
    private void send(DhcpMenu.Edit edit, Ipv4Address address) {
        if (menu.edit(edit, address)) ClientPacketDistributor.sendToServer(new DhcpScopeEdit(menu.containerId, edit, address.bits()));
    }

    @Override public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (list != null && list.isMouseOver(x, y)) return list.mouseScrolled(x, y, scrollX, scrollY);
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    @Override public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        CaacGui.panel(g, leftPos, topPos, imageWidth, imageHeight);
        if (list != null) CaacGui.inset(g, list.getX(), list.getY(), list.getRight(), list.getBottom());
    }

    @Override protected void extractLabels(GuiGraphicsExtractor g, int x, int y) {
        g.text(font, title, titleLabelX, titleLabelY, TEXT, false);
        var subnet = menu.view().subnet();
        if (subnet.isEmpty()) {
            int lineY = 30;
            for (var line : font.split(Component.translatable("caac.dhcp_no_router"), imageWidth - 16)) {
                g.text(font, line, 8, lineY, TEXT, false);
                lineY += font.lineHeight + 1;
            }
            return;
        }
        var lan = subnet.get();
        g.text(font, Component.translatable("caac.dhcp.subnet", lan.hostRange()), 8, 20, CaacGui.MUTED, false);
        var count = Component.translatable("caac.dhcp.count", Long.toString(menu.scope().offeredHosts(lan)), Long.toString(lan.hostCount()));
        g.text(font, count, imageWidth - 8 - font.width(count), 36, TEXT, false);
    }
}
