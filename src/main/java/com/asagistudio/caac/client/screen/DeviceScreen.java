package com.asagistudio.caac.client.screen;

import com.asagistudio.caac.CaaC;
import com.asagistudio.caac.network.payload.ConfigAction;
import com.asagistudio.caac.menu.DeviceMenu;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * A device's settings. Simple devices (PCs, terminals, Simple Routers) have one address whatever face their cables
 * touch, so their screen has no face to choose. Only a Basic Router, whose faces are separate NICs, cycles faces.
 */
@EventBusSubscriber(modid = CaaC.MOD_ID, value = Dist.CLIENT)
public final class DeviceScreen extends AbstractContainerScreen<DeviceMenu> {
    private EditBox address;
    private EditBox prefix;
    private EditBox target;
    private EditBox applicationPort;
    private Button side;
    private String lastAddress;
    private boolean lastLink;

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(DeviceMenu.STORAGE.get(), TerminalStorageScreen::new);
        event.register(DeviceMenu.DHCP.get(), DhcpScreen::new);
        event.register(DeviceMenu.DIAGNOSTICS.get(), DiagnosticsScreen::new);
        event.register(DeviceMenu.ROUTES.get(), RoutesScreen::new);
        event.register(DeviceMenu.TYPE.get(), DeviceScreen::new);
    }
    DeviceScreen(DeviceMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 214, menu.terminal() ? 222 : 200);
        inventoryLabelY = menu.terminal() ? 130 : 108;
    }
    @Override protected void init() {
        super.init();
        if (menu.basicRouter) {
            side = button(8, 22, 196, "port", () -> {
                menu.face = Direction.values()[(menu.face.ordinal() + 1) % Direction.values().length];
                showPort();
            });
        }
        if (menu.router) {
            address = input(8, 56, menu.basicRouter ? "face_ip" : "gateway_ip");
            prefix = addRenderableWidget(new EditBox(font, leftPos + 124, topPos + 56, 32, 16,
                    Component.translatable("caac.prefix_length")));
            prefix.setMaxLength(2);
            prefix.setFilter(s -> s.matches("[0-9]{0,2}"));
            addPrefixStep(160, -1, "−");
            addPrefixStep(184, 1, "+");
            button(112, 79, 42, "set", () -> send("set", new RouterSubnetFields(address.getValue(), prefix.getValue()).cidr()));
            button(156, 79, 49, "clear", () -> send("clear", ""));
            if (menu.basicRouter) button(8, 79, 96, "routes", () -> send("routes", ""));
        } else {
            address = input(8, 48, "ip");
            button(108, 47, 40, "set", () -> send("set", address.getValue()));
            button(150, 47, 55, "auto", () -> send("auto", ""));
        }
        if (!menu.router && menu.cardSlots == 0) {
            target = input(8, 84, "target");
            target.setValue(menu.target);
            applicationPort = addRenderableWidget(new EditBox(font, leftPos + 108, topPos + 84, 36, 16, Component.translatable("caac.app_port")));
            applicationPort.setMaxLength(5);
            applicationPort.setFilter(s -> s.matches("[0-9]*"));
            applicationPort.setValue(Integer.toString(menu.targetPort));
            button(150, 83, 55, "connect", () -> send("connect", target.getValue()));
            button(150, 105, 55, "ping", () -> send("ping", target.getValue()));
        }
        showPort();
    }
    private void addPrefixStep(int x, int delta, String label) {
        addRenderableWidget(Button.builder(Component.literal(label), b -> {
            int current = prefix.getValue().isEmpty() ? 24 : Integer.parseInt(prefix.getValue());
            prefix.setValue(Integer.toString(Math.clamp(current + delta, 0, 30)));
        }).bounds(leftPos + x, topPos + 55, 21, 18).build());
    }
    private EditBox input(int x, int y, String key) {
        var box = new EditBox(font, leftPos + x, topPos + y, 96, 16, Component.translatable("caac." + key));
        box.setHint(Component.translatable("caac." + key));
        box.setMaxLength(15);
        box.setFilter(s -> s.matches("[0-9.]*"));
        return addRenderableWidget(box);
    }
    private Button button(int x, int y, int w, String key, Runnable action) {
        return addRenderableWidget(Button.builder(Component.translatable("caac." + key), b -> action.run())
                .bounds(leftPos + x, topPos + y, w, 18).build());
    }
    private void showPort() {
        lastAddress = menu.configuration(menu.face);
        lastLink = link();
        if (menu.router) {
            var fields = RouterSubnetFields.fromSaved(lastAddress);
            address.setValue(fields.address());
            prefix.setValue(fields.prefix());
        } else {
            address.setValue(lastAddress);
        }
        if (side != null) side.setMessage(Component.translatable("caac.port",
                Component.translatable("caac." + menu.face.getSerializedName()),
                Component.translatable(lastLink ? "caac.link" : "caac.offline")));
    }
    /** A Basic Router shows the chosen face's cable; any other device is linked when any face has a cable. */
    private boolean link() { return menu.basicRouter ? menu.connected(menu.face) : menu.cabled(); }
    @Override protected void containerTick() {
        super.containerTick();
        if (!menu.configuration(menu.face).equals(lastAddress) || link() != lastLink) showPort();
    }
    private void send(String action, String ip) {
        ClientPacketDistributor.sendToServer(new ConfigAction(menu.containerId, menu.face, action, ip,
                applicationPort == null || applicationPort.getValue().isEmpty() ? -1 : Integer.parseInt(applicationPort.getValue())));
    }
    @Override public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        g.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xffbdcbc9);
        for (var slot : menu.slots) {
            int x = leftPos + slot.x, y = topPos + slot.y;
            g.fill(x - 1, y - 1, x + 17, y + 17, 0xffedf3f2);
            g.fill(x - 1, y - 1, x + 16, y + 16, 0xff63787a);
        }
    }
    @Override protected void extractLabels(GuiGraphicsExtractor g, int x, int y) {
        super.extractLabels(g, x, y);
        if (!menu.basicRouter) {
            g.text(font, Component.translatable(lastLink ? "caac.link" : "caac.offline"), 8, 24,
                    lastLink ? 0xff2f6b35 : 0xff7a4a00, false);
        }
        if (menu.router) {
            g.text(font, Component.translatable(menu.basicRouter ? "caac.face_ip" : "caac.gateway_ip"), 8, 44, 0xff253537);
            g.text(font, Component.translatable("caac.prefix_length"), 124, 44, 0xff253537);
            new RouterSubnetFields(address.getValue(), prefix.getValue()).preview().ifPresent(preview ->
                    g.text(font, Component.translatable("caac.subnet_preview", preview.subnet().toString(), preview.hosts()),
                            8, 98, 0xff3c5052, false));
        } else {
            g.text(font, Component.translatable("caac.ip"), 8, 37, 0xff253537, false);
        }
        if (!menu.router && menu.cardSlots == 0) {
            g.text(font, Component.translatable("caac.target"), 8, 72, 0xff253537);
            g.text(font, Component.translatable("caac.app_port"), 108, 72, 0xff253537);
        } else {
            for (int port = 0; port < menu.cardSlots; port++) {
                g.text(font, Component.translatable("caac.app_port").append(" " + port), 8 + port * 48, 72, 0xff253537);
            }
        }
    }
}
