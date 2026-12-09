package com.asagistudio.caac.client.screen;

import com.asagistudio.caac.CaaC;
import com.asagistudio.caac.item.application.ApplicationCard;
import com.asagistudio.caac.network.payload.ConfigAction;
import com.asagistudio.caac.network.service.Service;
import com.asagistudio.caac.network.topology.CableKind;
import com.asagistudio.caac.menu.DeviceMenu;

import java.util.Locale;
import com.asagistudio.caac.power.Battery;
import com.asagistudio.caac.power.GeneratorCore;
import com.asagistudio.caac.power.PowerSettings;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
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
 * groups its gateway entry and shows what it means below. A Basic Router shows one well per NIC, LAN and fiber.
 */
@EventBusSubscriber(modid = CaaC.MOD_ID, value = Dist.CLIENT)
public final class DeviceScreen extends AbstractContainerScreen<DeviceMenu> {
    private EditBox address;
    private EditBox prefix;
    private EditBox target;
    private EditBox applicationPort;
    /** A Basic Router's inputs, one pair per NIC in {@link CableKind} order. */
    private final EditBox[] nicAddress = new EditBox[CableKind.values().length];
    private final EditBox[] nicPrefix = new EditBox[CableKind.values().length];
    private String lastAddress;
    private boolean lastLink;
    /** Where a Basic Router's NIC well starts, and its height. */
    private static final int NIC_TOP = 18, NIC_STEP = 58;
    /** Where the power well starts on a Simple Router's screen and on a Basic Router's. */
    private static final int SIMPLE_POWER_TOP = 138, BASIC_POWER_TOP = 158;
    /** A router's prefix field, its "−" and "+" after it, and Clear ending at the right edge with Set before it. */
    static final int PREFIX_X = 11 + CaacGui.IP_W + 13, CLEAR_X = CaacGui.RIGHT - 42;
    /** The port field after a destination's IPv4 field. */
    static final int TARGET_PORT_X = 11 + CaacGui.IP_W + CaacGui.PORT_GAP, SLASH_X = 11 + CaacGui.IP_W + 4;
    private static final Identifier FLAME = Identifier.withDefaultNamespace("container/furnace/lit_progress");

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(DeviceMenu.STORAGE.get(), TerminalStorageScreen::new);
        event.register(DeviceMenu.DHCP.get(), DhcpScreen::new);
        event.register(DeviceMenu.DIAGNOSTICS.get(), DiagnosticsScreen::new);
        event.register(DeviceMenu.ROUTES.get(), RoutesScreen::new);
        event.register(DeviceMenu.TRANSPORTER.get(), TransporterScreen::new);
        event.register(DeviceMenu.CRAFTMQ.get(), CraftMqScreen::new);
        event.register(DeviceMenu.CONSUMER.get(), ConsumerScreen::new);
        event.register(DeviceMenu.BALANCER.get(), LoadBalancerScreen::new);
        event.register(DeviceMenu.BATTERY.get(), BatteryScreen::new);
        event.register(DeviceMenu.LIQUID_STORAGE.get(), LiquidStorageScreen::new);
        event.register(DeviceMenu.MACHINE.get(), MachineScreen::new);
        event.register(DeviceMenu.HAND_MACHINE.get(), HandMachineScreen::new);
        event.register(DeviceMenu.TYPE.get(), DeviceScreen::new);
    }
    DeviceScreen(DeviceMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, CaacGui.W, height(menu));
        inventoryLabelY = (menu.generator ? DeviceMenu.GENERATOR_INVENTORY_Y : menu.exporter ? DeviceMenu.EXPORTER_INVENTORY_Y
                : DeviceMenu.inventoryY(menu.cardSlots, routerKind(menu))) - 12;
    }
    private static int routerKind(DeviceMenu menu) { return menu.basicRouter ? 2 : menu.router ? 1 : 0; }
    private static int height(DeviceMenu menu) {
        if (menu.router) return menu.basicRouter ? 236 : 202;
        if (menu.generator) return DeviceMenu.GENERATOR_INVENTORY_Y + 78;
        if (menu.importer) return IMPORTER_HEIGHT;
        if (menu.liquidExporter) return LIQUID_EXPORTER_HEIGHT;
        if (menu.exporter) return DeviceMenu.EXPORTER_INVENTORY_Y + 78;
        if (menu.cardSlots == 1) return 216;
        if (menu.cardSlots > 1) return 256;
        return DeviceMenu.inventoryY(menu.cardSlots, 0) + 80;
    }
    private boolean simpleRouter() { return menu.router && !menu.basicRouter; }

    @Override protected void init() {
        super.init();
        if (menu.basicRouter) {
            for (var kind : CableKind.values()) {
                int i = kind.ordinal(), top = NIC_TOP + i * NIC_STEP;
                var ip = input(11, top + 15, CaacGui.IP_W, "face_ip");
                var length = prefixInput(PREFIX_X, top + 15, 28);
                nicAddress[i] = ip;
                nicPrefix[i] = length;
                addPrefixStep(length, PREFIX_X + 31, top + 14, -1, "−");
                addPrefixStep(length, PREFIX_X + 54, top + 14, 1, "+");
                button(CLEAR_X - 43, top + 35, 40, 18, "set", () -> send(kind.key(), "set", new RouterSubnetFields(ip.getValue(), length.getValue()).cidr()));
                button(CLEAR_X, top + 35, 42, 18, "clear", () -> send(kind.key(), "clear", ""));
            }
            button(8, NIC_TOP + 2 * NIC_STEP + 2, 96, 18, "routes", () -> send(CableKind.LAN.key(), "routes", ""));
        } else if (menu.router) {
            address = input(11, 33, CaacGui.IP_W, "gateway_ip");
            prefix = prefixInput(PREFIX_X, 33, 28);
            addPrefixStep(prefix, PREFIX_X + 31, 32, -1, "−");
            addPrefixStep(prefix, PREFIX_X + 54, 32, 1, "+");
            button(CLEAR_X - 43, 55, 40, 18, "set", () -> send("set", new RouterSubnetFields(address.getValue(), prefix.getValue()).cidr()));
            button(CLEAR_X, 55, 42, 18, "clear", () -> send("clear", ""));
        } else {
            address = input(CaacGui.IP_X, 33, CaacGui.IP_W, "ip");
            button(CaacGui.SET_X, 32, CaacGui.SET_W, 18, "set", () -> send("set", address.getValue()));
            button(CaacGui.AUTO_X, 32, CaacGui.AUTO_W, 18, "auto", () -> send("auto", ""));
        }
        if (menu.importer) {
            target = addRenderableWidget(AppScreen.destinationBox(font, leftPos + 11, topPos + 81, CaacGui.IP_W, 16));
            target.setValue(menu.target);
            applicationPort = portInput(TARGET_PORT_X, 81, menu.targetPort);
            button(CaacGui.ROW_SET_X, 80, CaacGui.ROW_SET_W, 18, "set", () -> send("send", target.getValue()));
        }
        if (menu.terminal()) {
            target = addRenderableWidget(AppScreen.destinationBox(font, leftPos + 11, topPos + 91, CaacGui.IP_W, 16));
            target.setValue(menu.target);
            applicationPort = portInput(TARGET_PORT_X, 91, menu.targetPort);
            button(CaacGui.ROW_SET_X, 90, CaacGui.ROW_SET_W, 18, "connect", () -> send("connect", target.getValue()));
            button(CaacGui.ROW_SET_X, 110, CaacGui.ROW_SET_W, 14, "ping", () -> send("ping", target.getValue()));
        }
        showPort();
    }
    private EditBox portInput(int x, int y, int value) {
        var box = addRenderableWidget(new EditBox(font, leftPos + x, topPos + y, CaacGui.PORT_W, 16, Component.translatable("caac.app_port")));
        box.setMaxLength(5);
        box.setFilter(s -> s.matches("[0-9]*"));
        box.setValue(Integer.toString(value));
        return box;
    }
    private EditBox prefixInput(int x, int y, int w) {
        var box = addRenderableWidget(new EditBox(font, leftPos + x, topPos + y, w, 16, Component.translatable("caac.prefix_length")));
        box.setMaxLength(2);
        box.setFilter(s -> s.matches("[0-9]{0,2}"));
        return box;
    }
    private void addPrefixStep(EditBox field, int x, int y, int delta, String label) {
        addRenderableWidget(Button.builder(Component.literal(label), b -> {
            int current = field.getValue().isEmpty() ? 24 : Integer.parseInt(field.getValue());
            field.setValue(Integer.toString(Math.clamp(current + delta, 0, 30)));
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
        lastAddress = shownConfiguration();
        lastLink = link();
        if (menu.basicRouter) {
            for (var kind : CableKind.values()) {
                var fields = RouterSubnetFields.fromSaved(menu.configuration(kind.key()));
                nicAddress[kind.ordinal()].setValue(fields.address());
                nicPrefix[kind.ordinal()].setValue(fields.prefix());
            }
        } else if (menu.router) {
            var fields = RouterSubnetFields.fromSaved(lastAddress);
            address.setValue(fields.address());
            prefix.setValue(fields.prefix());
        } else {
            address.setValue(lastAddress);
        }
    }
    /** What the server last sent: a Basic Router's two NICs, or another device's one address. */
    private String shownConfiguration() {
        if (!menu.basicRouter) return menu.configuration(menu.face);
        return menu.configuration(CableKind.LAN.key()) + "|" + menu.configuration(CableKind.FIBER.key())
                + menu.connected(CableKind.LAN.key()) + menu.connected(CableKind.FIBER.key());
    }
    /** Whether a cable is attached: to either NIC of a Basic Router, or to any face of another device. */
    private boolean link() {
        return menu.basicRouter ? menu.connected(CableKind.LAN.key()) || menu.connected(CableKind.FIBER.key()) : menu.cabled();
    }
    @Override protected void containerTick() {
        super.containerTick();
        if (!shownConfiguration().equals(lastAddress) || link() != lastLink) showPort();
    }
    private void send(String action, String ip) { send(menu.face, action, ip); }
    /** {@code face} names the NIC: any face for a single-address device, the NIC's key face for a Basic Router. */
    private void send(Direction face, String action, String ip) {
        ClientPacketDistributor.sendToServer(new ConfigAction(menu.containerId, face, action, ip,
                applicationPort == null || applicationPort.getValue().isEmpty() ? -1 : Integer.parseInt(applicationPort.getValue())));
    }

    @Override public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        int x = leftPos, y = topPos;
        CaacGui.panel(g, x, y, imageWidth, imageHeight);
        if (simpleRouter()) {
            CaacGui.well(g, x + 7, y + 18, x + CaacGui.WELL_RIGHT, y + 78);
            CaacGui.well(g, x + 7, y + 84, x + CaacGui.WELL_RIGHT, y + 132);
        } else if (menu.basicRouter) {
            for (int i = 0; i < CableKind.values().length; i++) {
                int top = y + NIC_TOP + i * NIC_STEP;
                CaacGui.well(g, x + 7, top, x + CaacGui.WELL_RIGHT, top + 54);
            }
        } else if (menu.generator) {
            CaacGui.well(g, x + 7, y + 66, x + CaacGui.WELL_RIGHT, y + GENERATOR_WELL_BOTTOM);
            if (menu.burn() > 0) {
                // The furnace's flame, burnt down from the top as the fuel runs out.
                int lit = Mth.ceil(menu.burn() / 1000F * 13) + 1;
                g.blitSprite(RenderPipelines.GUI_TEXTURED, FLAME, 14, 14, 0, 14 - lit, x + 13, y + 82 + 14 - lit, 14, lit);
            }
        } else if (menu.importer) {
            CaacGui.well(g, x + 7, y + 66, x + CaacGui.WELL_RIGHT, y + 136);
        } else if (menu.liquidExporter) {
            CaacGui.well(g, x + 7, y + 66, x + CaacGui.WELL_RIGHT, y + LIQUID_EXPORTER_HEIGHT - 8);
        } else if (menu.exporter) {
            CaacGui.well(g, x + 7, y + 66, x + CaacGui.WELL_RIGHT, y + 106);
        } else if (menu.terminal()) {
            CaacGui.well(g, x + 7, y + 66, x + CaacGui.WELL_RIGHT, y + 126);
        } else if (menu.cardSlots > 0) {
            CaacGui.well(g, x + 7, y + 66, x + CaacGui.WELL_RIGHT, y + (menu.cardSlots == 1 ? 106 : 152));
        }
        if (menu.router) {
            int top = y + powerTop();
            CaacGui.well(g, x + 7, top, x + CaacGui.WELL_RIGHT, top + (menu.powerOn() ? 60 : 71));
        }
        for (var slot : menu.slots) CaacGui.slot(g, x + slot.x, y + slot.y);
    }
    private int powerTop() { return menu.basicRouter ? BASIC_POWER_TOP : SIMPLE_POWER_TOP; }

    private CaacGui.Mouse mouse = new CaacGui.Mouse(0, 0, 0, 0);
    @Override protected void extractLabels(GuiGraphicsExtractor g, int x, int y) {
        mouse = new CaacGui.Mouse(x, y, leftPos, topPos);
        // The lamp stays on the title row: a long title is cut with "…" before it.
        var status = statusLabel();
        int lampX = CaacGui.TITLE_RIGHT - font.width(status) - 8;
        CaacGui.fitted(g, font, title, titleLabelX, titleLabelY, lampX - 4 - titleLabelX, CaacGui.TEXT, mouse);
        if (!menu.router && !menu.importer && !menu.liquidExporter) g.text(font, Component.translatable("container.inventory"), inventoryLabelX, inventoryLabelY, CaacGui.TEXT, false);
        CaacGui.status(g, font, CaacGui.TITLE_RIGHT, status, lastLink);
        if (menu.basicRouter) {
            nicLabels(g);
            powerLabels(g, powerTop());
            return;
        }
        if (simpleRouter()) {
            routerLabels(g);
            powerLabels(g, powerTop());
            return;
        }
        g.text(font, Component.translatable("caac.ip"), 8, 22, CaacGui.TEXT, false);
        lanLabel().ifPresent(lan -> g.text(font, lan, 8, 54, CaacGui.MUTED, false));
        if (menu.terminal()) terminalLabels(g);
        else if (menu.importer) importerLabels(g);
        else if (menu.liquidExporter) liquidExporterLabels(g);
        else if (menu.exporter) exporterLabels(g);
        else if (menu.generator) generatorLabels(g);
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
    /** Each NIC's name and cable lamp, the "/" between its fields, and the subnet its entry describes. */
    private void nicLabels(GuiGraphicsExtractor g) {
        for (var kind : CableKind.values()) {
            int i = kind.ordinal(), top = NIC_TOP + i * NIC_STEP;
            g.text(font, CaacGui.nicName(kind.key()), 11, top + 4, CaacGui.TEXT, false);
            boolean cabled = menu.connected(kind.key());
            var cable = Component.translatable(cabled ? "caac.link" : "caac.offline");
            int right = CaacGui.RIGHT - font.width(cable);
            CaacGui.lamp(g, right - 8, top + 5, cabled ? CaacGui.LAMP_ON : CaacGui.LAMP_OFF);
            g.text(font, cable, right, top + 4, cabled ? CaacGui.LAMP_ON_TEXT : CaacGui.LAMP_OFF_TEXT, false);
            g.text(font, Component.literal("/"), SLASH_X, top + 19, CaacGui.TEXT, false);
            new RouterSubnetFields(nicAddress[i].getValue(), nicPrefix[i].getValue()).preview().ifPresent(preview ->
                    g.text(font, Component.literal(preview.subnet().toString()), 11, top + 40, CaacGui.MUTED, false));
        }
    }
    private void routerLabels(GuiGraphicsExtractor g) {
        g.text(font, Component.translatable("caac.gateway_ip"), 11, 22, CaacGui.TEXT, false);
        g.text(font, Component.translatable("caac.prefix_length"), PREFIX_X, 22, CaacGui.TEXT, false);
        g.text(font, Component.literal("/"), SLASH_X, 37, CaacGui.TEXT, false);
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
        g.text(font, Component.translatable("caac.app_port"), TARGET_PORT_X, 81, CaacGui.MUTED, false);
        g.text(font, Component.literal(":"), 11 + CaacGui.IP_W + 2, 95, CaacGui.TEXT, false);
        // What runs at the saved destination, while the fields still show it. A name says what it stands for there
        // instead, and the application moves up beside the heading.
        boolean saved = showsSavedTarget();
        if (!saved) return;
        var note = menu.targetNote();
        var said = TransferText.nameNote(savedTargetText(), note);
        if (said.isPresent()) {
            CaacGui.fitted(g, font, said.get(), 11, 112, CaacGui.ROW_SET_X - 4 - 11, TransferText.nameNoteColor(note), mouse);
            menu.targetService().ifPresent(service -> rightName(g, serviceName(Optional.of(service)), 80, 70));
            return;
        }
        menu.targetService().ifPresent(service -> CaacGui.fitted(g, font,
                Component.translatable("caac.target_service", serviceName(Optional.of(service)), Integer.toString(com.asagistudio.caac.menu.SavedField.port(applicationPort.getValue()))),
                11, 112, CaacGui.ROW_SET_X - 4 - 11, CaacGui.MUTED, mouse));
    }
    /**
     * Whether the destination fields name what the terminal or importer has saved now, also just after a Set, so
     * what the server tells about it fits. "kiln1" names what was saved as "kiln1.local".
     */
    private boolean showsSavedTarget() {
        return menu.targetShows(target.getValue(), com.asagistudio.caac.menu.SavedField.port(applicationPort.getValue()));
    }
    /** The destination as the server saves it: "kiln1" reads "kiln1.local". */
    private String savedTargetText() {
        return com.asagistudio.caac.network.transfer.Endpoint.parse(target.getValue(), 0).text();
    }
    private static final int IMPORTER_HEIGHT = 162;
    private static final int LIQUID_EXPORTER_HEIGHT = 126;
    /** An application name right-aligned on a heading row at {@code y}, cut with "…" when it would reach {@code left}. */
    private void rightName(GuiGraphicsExtractor g, Component name, int left, int y) {
        int width = Math.min(font.width(name), CaacGui.RIGHT - left);
        CaacGui.fitted(g, font, name, CaacGui.RIGHT - width, y, width, CaacGui.MUTED, mouse);
    }
    /** The block a plate sticks to, by name, as this side of the game sees it. */
    private Component attachedName() {
        var level = minecraft.level;
        var state = level == null ? null : level.getBlockState(menu.pos);
        if (state == null || !state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING))
            return Component.translatable("caac.transfer.nothing");
        var attached = menu.pos.relative(state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING).getOpposite());
        var block = level.getBlockState(attached);
        return block.isAir() ? Component.translatable("caac.transfer.nothing") : block.getBlock().getName();
    }
    private void importerLabels(GuiGraphicsExtractor g) {
        g.text(font, Component.translatable("caac.transfer.send_to"), 11, 70, CaacGui.TEXT, false);
        g.text(font, Component.literal(":"), 11 + CaacGui.IP_W + 2, 85, CaacGui.TEXT, false);
        // The application at the saved destination, while the fields still show it.
        boolean saved = showsSavedTarget();
        if (saved) {
            menu.targetService().ifPresent(service -> rightName(g, TransferText.service(Optional.of(service)), 80, 70));
            // Under the field: what the saved name stands for now, or why it stands for nothing.
            var note = menu.targetNote();
            TransferText.nameNote(savedTargetText(), note).ifPresent(said ->
                    CaacGui.fitted(g, font, said, 11, 102, CaacGui.RIGHT - 11, TransferText.nameNoteColor(note), mouse));
        }
        CaacGui.fitted(g, font, Component.translatable("caac.transfer.takes_from", attachedName()), 11, 118,
                CaacGui.RIGHT - 11, CaacGui.MUTED, mouse);
        if (menu.liquid) liquidBuffer(g, 129);
        var status = menu.transportStatus();
        TransferText.lampLine(g, font, 8, 144, CaacGui.W - 16, TransferText.status(status, menu.transportService(),
                com.asagistudio.caac.network.transfer.TransferSpeed.SIMPLE_MAX.perSecond()), status.fine(), 1, mouse);
    }
    /** A liquid plate's buffer at {@code y}: "Buffer: Water 2,500 / 4,000 mB", or that it is empty. */
    private void liquidBuffer(GuiGraphicsExtractor g, int y) {
        var cap = com.asagistudio.caac.network.transfer.LiquidUnits.milli(com.asagistudio.caac.block.transport.LiquidPlateEntity.BUFFER_MB);
        var held = menu.bufferAmount();
        var text = held <= 0 ? Component.translatable("caac.transfer.liquid_buffer_empty", cap)
                : Component.translatable("caac.transfer.liquid_buffer", new net.neoforged.neoforge.fluids.FluidStack(menu.bufferLiquid(), 1).getHoverName(),
                        com.asagistudio.caac.network.transfer.LiquidUnits.milli(held), cap);
        CaacGui.fitted(g, font, text, 11, y, CaacGui.RIGHT - 11, CaacGui.MUTED, mouse);
    }
    /** A liquid exporter: where it receives, what it pours into, its state and its buffer. It never overflows. */
    private void liquidExporterLabels(GuiGraphicsExtractor g) {
        var ip = menu.address(menu.face).isEmpty() ? Component.translatable("caac.transfer.no_ip") : Component.literal(menu.address(menu.face));
        g.text(font, Component.translatable("caac.transfer.receives_on", ip, "0"), 11, 70, CaacGui.TEXT, false);
        CaacGui.fitted(g, font, Component.translatable("caac.transfer.pours_into", attachedName()), 11, 81, CaacGui.RIGHT - 11, CaacGui.TEXT, mouse);
        var status = menu.transportStatus();
        var text = status == com.asagistudio.caac.network.transfer.TransferStatus.SENDING
                ? Component.translatable("caac.transfer.status.pouring") : TransferText.status(status, Optional.empty(), "");
        TransferText.lampLine(g, font, 11, 93, CaacGui.RIGHT - 11, text, status.fine(), 1, mouse);
        liquidBuffer(g, 106);
    }
    private void exporterLabels(GuiGraphicsExtractor g) {
        var ip = menu.address(menu.face).isEmpty() ? Component.translatable("caac.transfer.no_ip") : Component.literal(menu.address(menu.face));
        g.text(font, Component.translatable("caac.transfer.receives_on", ip, "0"), 11, 70, CaacGui.TEXT, false);
        CaacGui.fitted(g, font, Component.translatable("caac.transfer.puts_into", attachedName()), 11, 81, CaacGui.RIGHT - 11, CaacGui.TEXT, mouse);
        var status = menu.transportStatus();
        var text = status == com.asagistudio.caac.network.transfer.TransferStatus.SENDING
                ? Component.translatable("caac.transfer.status.putting") : TransferText.status(status, Optional.empty(), "");
        TransferText.lampLine(g, font, 11, 93, CaacGui.RIGHT - 11, text, status.fine(), 1, mouse);
        if (menu.dropped() > 0) g.text(font, Component.translatable("caac.transfer.overflow", number(menu.dropped())),
                11, DeviceMenu.EXPORTER_BUFFER_Y + 21, CaacGui.LAMP_OFF_TEXT, false);
    }
    private void cardLabels(GuiGraphicsExtractor g) {
        g.text(font, Component.translatable("caac.cards"), 11, 70, CaacGui.TEXT, false);
        for (int port = 0; port < menu.cardSlots; port++) {
            var portName = Component.translatable("caac.app_port").append(" " + port);
            var app = serviceName(menu.getSlot(port).getItem().getItem() instanceof ApplicationCard card
                    ? Optional.of(card.service()) : Optional.empty());
            // One row per port: the card, then "Port n" with its application below it in the muted colour.
            int textX = DeviceMenu.CARD_X + 21, slotY = DeviceMenu.cardY(menu.cardSlots, port);
            g.text(font, portName, textX, slotY, CaacGui.TEXT, false);
            CaacGui.fitted(g, font, app, textX, slotY + 9, CaacGui.RIGHT - textX, CaacGui.MUTED, mouse);
        }
    }
    /** A lamp and its word, right-aligned to {@code right} at label row {@code y}. */
    private void state(GuiGraphicsExtractor g, int right, int y, Component label, boolean on) {
        int x = right - font.width(label);
        CaacGui.lamp(g, x - 8, y + 1, on ? CaacGui.LAMP_ON : CaacGui.LAMP_OFF);
        g.text(font, label, x, y, on ? CaacGui.LAMP_ON_TEXT : CaacGui.LAMP_OFF_TEXT, false);
    }
    /** A charge bar sunk into the panel, amber while the router is stopped. */
    private static void bar(GuiGraphicsExtractor g, int x0, int y0, int x1, int stored, int capacity, boolean low) {
        CaacGui.inset(g, x0, y0, x1, y0 + 6);
        int filled = capacity <= 0 ? 0 : (int)Math.round((x1 - x0) * Math.min(1.0, (double)stored / capacity));
        g.fill(x0, y0, x0 + filled, y0 + 6, low ? CaacGui.LAMP_OFF : CaacGui.LAMP_ON);
    }
    static String number(int value) { return String.format(Locale.US, "%,d", value); }

    /** The router's power: running or stopped, its battery, and what comes in and goes out. */
    private void powerLabels(GuiGraphicsExtractor g, int top) {
        boolean on = menu.powerOn();
        g.text(font, Component.translatable("caac.power.title"), 11, top + 4, CaacGui.TEXT, false);
        state(g, CaacGui.RIGHT, top + 4, Component.translatable(on ? "caac.power.running" : "caac.power.stopped"), on);
        bar(g, 11, top + 16, CaacGui.RIGHT, menu.stored(), menu.capacity(), !on);
        g.text(font, Component.translatable("caac.power.battery", number(menu.stored()), number(menu.capacity())), 11, top + 25, CaacGui.MUTED, false);
        Component[][] rows = {
                {Component.translatable("caac.power.supply"), Component.translatable("caac.power.rate", number(menu.supply())), sources()},
                {Component.translatable("caac.power.use"), Component.translatable("caac.power.rate", number(menu.use())), users()}};
        int valueX = 50;
        for (var row : rows) valueX = Math.max(valueX, 15 + font.width(row[0]));
        int whyX = valueX + 46;
        for (int i = 0; i < rows.length; i++) {
            int y = top + 36 + i * 11;
            g.text(font, rows[i][0], 11, y, CaacGui.MUTED, false);
            g.text(font, rows[i][1], valueX, y, CaacGui.TEXT, false);
            g.text(font, rows[i][2], whyX, y, CaacGui.MUTED, false);
        }
        if (!on) {
            int restart = Battery.restartLevel(menu.capacity());
            g.text(font, Component.translatable("caac.power.restarts", Integer.toString(PowerSettings.RESTART_PERCENT), number(restart)),
                    11, top + 58, CaacGui.LAMP_OFF_TEXT, false);
        }
    }
    /** Where a router's power comes from: its generators and pipes. */
    private Component sources() {
        int generators = menu.sources();
        Component fromGenerators = generators == 0 ? null : generators == 1 ? Component.translatable("caac.power.generator")
                : Component.translatable("caac.power.generators", Integer.toString(generators));
        Component pipe = menu.piped() ? Component.translatable("caac.power.pipe") : null;
        int batteries = menu.batteries();
        Component fromBatteries = batteries == 0 ? null : batteries == 1 ? Component.translatable("caac.power.battery_one")
                : Component.translatable("caac.power.batteries", Integer.toString(batteries));
        Component said = null;
        for (var source : new Component[]{fromGenerators, pipe, fromBatteries}) {
            if (source == null) continue;
            said = said == null ? source : Component.translatable("caac.power.and", said, source);
        }
        return said != null ? said : Component.translatable("caac.power.none");
    }
    private Component users() {
        int devices = menu.poweredDevices();
        if (devices == 0) return Component.translatable("caac.power.use_router");
        return devices == 1 ? Component.translatable("caac.power.use_device")
                : Component.translatable("caac.power.use_devices", Integer.toString(devices));
    }
    /** The generator's fuel: what it does, its buffer, and how many routers it reaches. */
    private void generatorLabels(GuiGraphicsExtractor g) {
        g.text(font, Component.translatable("caac.generator.fuel"), 11, 70, CaacGui.TEXT, false);
        var state = menu.generatorState();
        var label = switch (state) {
            case GENERATING -> Component.translatable("caac.generator.generating", Integer.toString(PowerSettings.GENERATOR_RATE));
            case IDLE -> Component.translatable("caac.generator.idle");
            case NO_FUEL -> Component.translatable("caac.generator.no_fuel");
        };
        state(g, CaacGui.RIGHT, 70, label, state == GeneratorCore.State.GENERATING);
        bar(g, 40, 86, CaacGui.RIGHT, menu.stored(), menu.capacity(), false);
        g.text(font, Component.translatable("caac.generator.buffer", number(menu.stored()), number(menu.capacity())), 40, 96, CaacGui.MUTED, false);
        int routers = menu.sources(), batteries = menu.batteries();
        int chargeY = GENERATOR_POWERING_Y;
        if (routers > 0) {
            g.text(font, routers == 1 ? Component.translatable("caac.generator.powering_one")
                    : Component.translatable("caac.generator.powering", Integer.toString(routers)), 40, GENERATOR_POWERING_Y, CaacGui.TEXT, false);
            chargeY = GENERATOR_CHARGING_Y;
        } else if (batteries == 0) {
            g.text(font, Component.translatable("caac.generator.no_router"), 40, GENERATOR_POWERING_Y, CaacGui.LAMP_OFF_TEXT, false);
        }
        // Under the routers, the batteries it charges with what they have no room for; alone when it reaches only batteries.
        if (batteries > 0) {
            var charging = batteries == 1 ? Component.translatable("caac.generator.charging_one", number(menu.charging()))
                    : Component.translatable("caac.generator.charging", Integer.toString(batteries), number(menu.charging()));
            CaacGui.fitted(g, font, charging, 40, chargeY, CaacGui.RIGHT - 40, CaacGui.TEXT, mouse);
        }
    }
    /** The generator's rows under its buffer: the routers it powers, then the batteries it charges, inside its well. */
    static final int GENERATOR_POWERING_Y = 109, GENERATOR_CHARGING_Y = 120, GENERATOR_WELL_BOTTOM = 134;
    private static Component serviceName(Optional<Service> service) {
        return Component.translatable(service.map(s -> "caac.service." + s.name().toLowerCase(Locale.ROOT)).orElse("caac.service.none"));
    }

    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        return CaacGui.typing(getFocused(), event) || super.keyPressed(event);
    }
}
