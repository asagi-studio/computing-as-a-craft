package com.asagistudio.caac.client.screen;

import com.asagistudio.caac.CaaC;
import com.asagistudio.caac.item.application.ApplicationCard;
import com.asagistudio.caac.network.payload.ConfigAction;
import com.asagistudio.caac.network.service.Service;
import com.asagistudio.caac.menu.DeviceMenu;

import java.util.Locale;
import java.util.Optional;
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
 * touch, so their screen has no face to choose; a lamp on the title row says whether a cable is attached. A PC shows
 * its application cards in a well, one port each; a terminal groups its destination as "IP : port"; a Simple Router
 * groups its gateway entry and shows what it means below. Only a Basic Router, whose faces are separate NICs, cycles faces.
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
        super(menu, inventory, title, 214, height(menu));
        inventoryLabelY = DeviceMenu.inventoryY(menu.cardSlots, routerKind(menu)) - 12;
    }
    private static int routerKind(DeviceMenu menu) { return menu.basicRouter ? 2 : menu.router ? 1 : 0; }
    private static int height(DeviceMenu menu) {
        if (menu.router) return menu.basicRouter ? 200 : 140;
        return DeviceMenu.inventoryY(menu.cardSlots, 0) + 80;
    }
    private boolean simpleRouter() { return menu.router && !menu.basicRouter; }

    @Override protected void init() {
        super.init();
        if (menu.basicRouter) {
            side = button(8, 22, 196, 18, "port", () -> {
                menu.face = Direction.values()[(menu.face.ordinal() + 1) % Direction.values().length];
                showPort();
            });
            address = input(8, 56, 96, "face_ip");
            prefix = prefixInput(124, 56, 32);
            addPrefixStep(160, 55, -1, "−");
            addPrefixStep(184, 55, 1, "+");
            button(112, 79, 42, 18, "set", () -> send("set", new RouterSubnetFields(address.getValue(), prefix.getValue()).cidr()));
            button(156, 79, 49, 18, "clear", () -> send("clear", ""));
            button(8, 79, 96, 18, "routes", () -> send("routes", ""));
        } else if (menu.router) {
            address = input(11, 33, 108, "gateway_ip");
            prefix = prefixInput(128, 33, 28);
            addPrefixStep(159, 32, -1, "−");
            addPrefixStep(182, 32, 1, "+");
            button(118, 55, 40, 18, "set", () -> send("set", new RouterSubnetFields(address.getValue(), prefix.getValue()).cidr()));
            button(161, 55, 42, 18, "clear", () -> send("clear", ""));
        } else {
            address = input(8, 33, 96, "ip");
            button(108, 32, 40, 18, "set", () -> send("set", address.getValue()));
            button(150, 32, 55, 18, "auto", () -> send("auto", ""));
        }
        if (menu.terminal()) {
            target = input(11, 91, 96, "target");
            target.setValue(menu.target);
            applicationPort = addRenderableWidget(new EditBox(font, leftPos + 113, topPos + 91, 30, 16, Component.translatable("caac.app_port")));
            applicationPort.setMaxLength(5);
            applicationPort.setFilter(s -> s.matches("[0-9]*"));
            applicationPort.setValue(Integer.toString(menu.targetPort));
            button(148, 90, 55, 18, "connect", () -> send("connect", target.getValue()));
            button(148, 110, 55, 14, "ping", () -> send("ping", target.getValue()));
        }
        showPort();
    }
    private EditBox prefixInput(int x, int y, int w) {
        var box = addRenderableWidget(new EditBox(font, leftPos + x, topPos + y, w, 16, Component.translatable("caac.prefix_length")));
        box.setMaxLength(2);
        box.setFilter(s -> s.matches("[0-9]{0,2}"));
        return box;
    }
    private void addPrefixStep(int x, int y, int delta, String label) {
        addRenderableWidget(Button.builder(Component.literal(label), b -> {
            int current = prefix.getValue().isEmpty() ? 24 : Integer.parseInt(prefix.getValue());
            prefix.setValue(Integer.toString(Math.clamp(current + delta, 0, 30)));
        }).bounds(leftPos + x, topPos + y, 21, 18).build());
    }
    private EditBox input(int x, int y, int w, String key) {
        var box = new EditBox(font, leftPos + x, topPos + y, w, 16, Component.translatable("caac." + key));
        box.setHint(Component.translatable("caac." + key));
        box.setMaxLength(15);
        box.setFilter(s -> s.matches("[0-9.]*"));
        return addRenderableWidget(box);
    }
    private Button button(int x, int y, int w, int h, String key, Runnable action) {
        return addRenderableWidget(Button.builder(Component.translatable("caac." + key), b -> action.run())
                .bounds(leftPos + x, topPos + y, w, h).build());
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
        int x = leftPos, y = topPos;
        CaacGui.panel(g, x, y, imageWidth, imageHeight);
        if (simpleRouter()) {
            CaacGui.well(g, x + 7, y + 18, x + 207, y + 78);
            CaacGui.well(g, x + 7, y + 84, x + 207, y + 132);
        } else if (menu.terminal()) {
            CaacGui.well(g, x + 7, y + 66, x + 207, y + 126);
        } else if (menu.cardSlots > 0) {
            CaacGui.well(g, x + 7, y + 66, x + 207, y + (menu.cardSlots == 1 ? 104 : 124));
        }
        for (var slot : menu.slots) CaacGui.slot(g, x + slot.x, y + slot.y);
    }

    @Override protected void extractLabels(GuiGraphicsExtractor g, int x, int y) {
        g.text(font, title, titleLabelX, titleLabelY, CaacGui.TEXT, false);
        if (!simpleRouter()) g.text(font, Component.translatable("container.inventory"), inventoryLabelX, inventoryLabelY, CaacGui.TEXT, false);
        if (menu.basicRouter) {
            g.text(font, Component.translatable("caac.face_ip"), 8, 44, CaacGui.TEXT, false);
            g.text(font, Component.translatable("caac.prefix_length"), 124, 44, CaacGui.TEXT, false);
            new RouterSubnetFields(address.getValue(), prefix.getValue()).preview().ifPresent(preview ->
                    g.text(font, Component.translatable("caac.subnet_preview", preview.subnet().toString(), preview.hosts()),
                            8, 98, CaacGui.MUTED, false));
            return;
        }
        CaacGui.status(g, font, imageWidth - 8, statusLabel(), lastLink);
        if (simpleRouter()) {
            routerLabels(g);
            return;
        }
        g.text(font, Component.translatable("caac.ip"), 8, 22, CaacGui.TEXT, false);
        lanLabel().ifPresent(lan -> g.text(font, lan, 8, 54, CaacGui.MUTED, false));
        if (menu.terminal()) terminalLabels(g);
        else cardLabels(g);
    }
    private Component statusLabel() {
        if (!lastLink) return Component.translatable("caac.offline");
        if (simpleRouter() && menu.lanCabled()) return Component.translatable("caac.devices", Integer.toString(menu.lanDevices()));
        return Component.translatable("caac.link");
    }
    /** The LAN a host's address belongs to, named by its router's subnet. */
    private Optional<Component> lanLabel() {
        if (!lastLink || !menu.lanCabled()) return Optional.empty();
        return Optional.of(menu.lanSubnet().<Component>map(subnet -> Component.translatable("caac.lan", subnet.toString()))
                .orElseGet(() -> Component.translatable("caac.lan_no_router")));
    }
    private void routerLabels(GuiGraphicsExtractor g) {
        g.text(font, Component.translatable("caac.gateway_ip"), 11, 22, CaacGui.TEXT, false);
        g.text(font, Component.translatable("caac.prefix_length"), 128, 22, CaacGui.TEXT, false);
        g.text(font, Component.literal("/"), 121, 37, CaacGui.TEXT, false);
        var preview = new RouterSubnetFields(address.getValue(), prefix.getValue()).preview();
        if (preview.isEmpty()) {
            g.text(font, Component.translatable("caac.preview.incomplete"), 11, 89, CaacGui.MUTED, false);
            return;
        }
        var lan = preview.get();
        String[] keys = {"network", "devices", "broadcast"};
        String[] values = {lan.subnet().toString(), lan.hosts(), lan.broadcast().toString()};
        // Values line up after the widest label, so a longer translation pushes them right instead of overlapping.
        int valueX = 70;
        for (var key : keys) valueX = Math.max(valueX, 17 + font.width(Component.translatable("caac.preview." + key)));
        for (int row = 0; row < keys.length; row++) {
            g.text(font, Component.translatable("caac.preview." + keys[row]), 11, 89 + row * 13, CaacGui.MUTED, false);
            g.text(font, Component.literal(values[row]), valueX, 89 + row * 13, CaacGui.TEXT, false);
        }
    }
    private void terminalLabels(GuiGraphicsExtractor g) {
        g.text(font, Component.translatable("caac.destination"), 11, 70, CaacGui.TEXT, false);
        g.text(font, Component.translatable("caac.target_ip"), 11, 81, CaacGui.MUTED, false);
        g.text(font, Component.translatable("caac.app_port"), 113, 81, CaacGui.MUTED, false);
        g.text(font, Component.literal(":"), 109, 95, CaacGui.TEXT, false);
        // What runs at the saved destination, while the fields still show it.
        boolean saved = target.getValue().equals(menu.target) && applicationPort.getValue().equals(Integer.toString(menu.targetPort));
        if (saved) menu.targetService().ifPresent(service -> g.text(font,
                Component.translatable("caac.target_service", serviceName(Optional.of(service)), Integer.toString(menu.targetPort)),
                11, 112, CaacGui.MUTED, false));
    }
    private void cardLabels(GuiGraphicsExtractor g) {
        g.text(font, Component.translatable("caac.cards"), 11, 70, CaacGui.TEXT, false);
        for (int port = 0; port < menu.cardSlots; port++) {
            var portName = Component.translatable("caac.app_port").append(" " + port);
            var app = serviceName(menu.getSlot(port).getItem().getItem() instanceof ApplicationCard card
                    ? Optional.of(card.service()) : Optional.empty());
            int slotX = DeviceMenu.cardX(menu.cardSlots, port), slotY = DeviceMenu.cardY(menu.cardSlots);
            if (menu.cardSlots == 1) {
                g.text(font, portName, slotX + 21, slotY, CaacGui.TEXT, false);
                g.text(font, app, slotX + 21, slotY + 10, CaacGui.MUTED, false);
            } else {
                CaacGui.centered(g, font, portName, slotX + 8, slotY + 20, CaacGui.TEXT);
                CaacGui.centered(g, font, app, slotX + 8, slotY + 30, CaacGui.MUTED);
            }
        }
    }
    private static Component serviceName(Optional<Service> service) {
        return Component.translatable(service.map(s -> "caac.service." + s.name().toLowerCase(Locale.ROOT)).orElse("caac.service.none"));
    }
}
