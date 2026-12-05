package com.asagistudio.caac.client.screen;

import com.asagistudio.caac.menu.AppMenu;
import com.asagistudio.caac.network.payload.AppEdit;
import com.asagistudio.caac.network.transfer.Endpoint;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/** What the application screens share: the panel, Back, "IP : port" fields with Set, and the application names. */
abstract class AppScreen<M extends AppMenu> extends AbstractContainerScreen<M> {
    /** The ":" between each pair of fields, drawn with the labels. */
    private final List<int[]> colons = new ArrayList<>();

    AppScreen(M menu, Inventory inventory, Component title, int height) {
        super(menu, inventory, title, CaacGui.W, height);
        inventoryLabelX = 8;
    }

    @Override protected void init() {
        super.init();
        colons.clear();
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), button ->
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 0))
            .bounds(leftPos + imageWidth - 48, topPos + 3, 42, 14).build());
    }

    /** An "IPv4 : port" pair of fields. */
    record Fields(EditBox ip, EditBox port) {
        String address() { return ip.getValue(); }
        int portNumber() { return port.getValue().isEmpty() ? 0 : Integer.parseInt(port.getValue()); }
    }
    /**
     * An "IPv4 : port" pair at {@code x, y}, {@code h} tall, showing {@code saved}: the address field is
     * {@link CaacGui#IP_W} wide, the port {@code portWidth} wide {@link CaacGui#PORT_GAP} to its right. An unset
     * endpoint leaves both empty with a faint hint.
     */
    Fields fields(int x, int y, int h, int portWidth, Endpoint saved) {
        int ipWidth = CaacGui.IP_W;
        colons.add(new int[] {x + ipWidth + 2, y + (h - 8) / 2});
        var ip = new EditBox(font, leftPos + x, topPos + y, ipWidth, h, Component.translatable("caac.target_ip"));
        ip.setHint(Component.translatable("caac.target_ip"));
        ip.setMaxLength(15);
        ip.setFilter(s -> s.matches("[0-9.]*"));
        ip.setValue(saved.addressText());
        addRenderableWidget(ip);
        var port = new EditBox(font, leftPos + x + ipWidth + CaacGui.PORT_GAP, topPos + y, portWidth, h, Component.translatable("caac.app_port"));
        port.setMaxLength(5);
        port.setFilter(s -> s.matches("[0-9]*"));
        port.setHint(Component.translatable("caac.port_hint"));
        port.setValue(saved.set() ? Integer.toString(saved.port()) : "");
        addRenderableWidget(port);
        return new Fields(ip, port);
    }
    Button button(int x, int y, int w, int h, Component label, Runnable action) {
        return addRenderableWidget(Button.builder(label, b -> action.run()).bounds(leftPos + x, topPos + y, w, h).build());
    }
    void send(String action, String ip, int port) {
        ClientPacketDistributor.sendToServer(new AppEdit(menu.containerId, action, ip, port));
    }
    void send(String action, Fields fields) { send(action, fields.address(), fields.portNumber()); }

    /** What runs at a field's saved address, as {@link AppMenu#probe} coded it, or nothing. */
    static Component app(int code) {
        if (code == AppMenu.DEVICE) return Component.translatable("caac.transfer.device");
        return code == 0 ? Component.empty() : TransferText.service(AppMenu.service(code));
    }

    /** The mouse for labels, from the screen coordinates {@code extractLabels} gets. */
    CaacGui.Mouse mouse(int mouseX, int mouseY) { return new CaacGui.Mouse(mouseX, mouseY, leftPos, topPos); }
    /** The title, cut with "…" before it reaches Back, and the ":" of each "IP : port" pair. */
    void heading(GuiGraphicsExtractor g, CaacGui.Mouse mouse) {
        CaacGui.fitted(g, font, title, titleLabelX, titleLabelY, imageWidth - 48 - 4 - titleLabelX, CaacGui.TEXT, mouse);
        for (var colon : colons) g.text(font, Component.literal(":"), colon[0], colon[1], CaacGui.TEXT, false);
    }
    /** An application name right-aligned at {@code y}, cut with "…" when it would reach {@code left}. */
    void appName(GuiGraphicsExtractor g, Component name, int left, int y, CaacGui.Mouse mouse) {
        int width = Math.min(font.width(name), CaacGui.RIGHT - left);
        CaacGui.fitted(g, font, name, CaacGui.RIGHT - width, y, width, CaacGui.MUTED, mouse);
    }

    /** Wells, bars and graphs drawn on the panel, under the slots. */
    void decorate(GuiGraphicsExtractor g) {}

    @Override public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        CaacGui.panel(g, leftPos, topPos, imageWidth, imageHeight);
        decorate(g);
        for (var slot : menu.slots) CaacGui.slot(g, leftPos + slot.x, topPos + slot.y);
    }
}
