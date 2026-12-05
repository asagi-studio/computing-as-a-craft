package com.asagistudio.caac.client.screen;

import com.asagistudio.caac.menu.AppMenu;
import com.asagistudio.caac.network.payload.AppEdit;
import com.asagistudio.caac.network.transfer.Endpoint;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/** What the application screens share: the panel, Back, "IP : port" fields with Set, and the application names. */
abstract class AppScreen<M extends AppMenu> extends AbstractContainerScreen<M> {
    AppScreen(M menu, Inventory inventory, Component title, int height) { super(menu, inventory, title, 214, height); }

    @Override protected void init() {
        super.init();
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), button ->
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 0))
            .bounds(leftPos + imageWidth - 48, topPos + 3, 42, 14).build());
    }

    /** An "IPv4 : port" pair of fields at {@code x, y} showing {@code saved}; {@code ipWidth} sizes the address. */
    record Fields(EditBox ip, EditBox port) {
        String address() { return ip.getValue(); }
        int portNumber() { return port.getValue().isEmpty() ? 0 : Integer.parseInt(port.getValue()); }
    }
    Fields fields(int x, int y, int ipWidth, int portWidth, Endpoint saved) {
        var ip = new EditBox(font, leftPos + x, topPos + y, ipWidth, 16, Component.translatable("caac.target_ip"));
        ip.setHint(Component.translatable("caac.target_ip"));
        ip.setMaxLength(15);
        ip.setFilter(s -> s.matches("[0-9.]*"));
        ip.setValue(saved.addressText());
        addRenderableWidget(ip);
        var port = new EditBox(font, leftPos + x + ipWidth + 6, topPos + y, portWidth, 16, Component.translatable("caac.app_port"));
        port.setMaxLength(5);
        port.setFilter(s -> s.matches("[0-9]*"));
        port.setValue(Integer.toString(saved.port()));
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

    /** Wells, bars and graphs drawn on the panel, under the slots. */
    void decorate(GuiGraphicsExtractor g) {}

    @Override public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        CaacGui.panel(g, leftPos, topPos, imageWidth, imageHeight);
        decorate(g);
        for (var slot : menu.slots) CaacGui.slot(g, leftPos + slot.x, topPos + slot.y);
    }
}
