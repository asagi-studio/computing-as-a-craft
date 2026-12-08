package com.asagistudio.caac.client.screen;

import com.asagistudio.caac.client.screen.ReportList.Row;
import com.asagistudio.caac.menu.DiagnosticsMenu;
import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.diagnostics.DeviceReport;
import com.asagistudio.caac.network.diagnostics.LanReport;
import com.asagistudio.caac.network.service.Service;
import com.asagistudio.caac.power.GeneratorCore;
import com.asagistudio.caac.power.PowerDiagnosis;
import com.asagistudio.caac.power.SimpleBatteryCore;
import java.util.*;
import java.util.stream.Collectors;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Inventory;

/**
 * The network tester's report. A cable shows its LAN: problems first, then every attached device NIC.
 * A device shows its NICs (one for a single-address device, six faces for a Basic Router); choosing a cabled one
 * shows its LAN, and Back returns to the NICs.
 */
final class DiagnosticsScreen extends AbstractContainerScreen<DiagnosticsMenu> {
    private static final int TEXT = CaacGui.TEXT;
    /** The full height, for a LAN or a Basic Router's six faces; a simple device's one LAN fits a short screen. */
    private static final int TALL = 222;
    private static final int SHORT = 84;
    private static final int PLAIN = 0xffe6eeed;
    private static final int HEADER = 0xffffffff;
    private static final int GOOD = 0xff9be79b;
    private static final int BAD = 0xffff8a80;
    private static final int WARN = 0xffffcc66;
    private final List<LanReport> lans;
    /** Index into {@link #lans}, or -1 for a device's faces. */
    private int shown;
    /** The panel's height. imageHeight is final, so the screen keeps its own and centres the panel by it. */
    private int panelHeight;

    DiagnosticsScreen(DiagnosticsMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 248, TALL);
        lans = menu.device().map(DeviceReport::lans).orElseGet(() -> menu.lan().map(List::of).orElse(List.of()));
        shown = menu.device().isPresent() || lans.isEmpty() ? -1 : 0;
        panelHeight = heightFor(shown);
    }
    private int heightFor(int lan) {
        boolean oneLan = menu.device().map(device -> !device.perFace() && device.routes().isEmpty() && device.power().isEmpty()
                && !device.block().equals("block.caac.basic_router")).orElse(false);
        return lan < 0 && oneLan ? SHORT : TALL;
    }

    @Override protected void init() {
        super.init();
        topPos = (height - panelHeight) / 2;
        addRenderableWidget(Button.builder(Component.translatable("caac.diag.refresh"), button ->
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 0))
            .bounds(leftPos + imageWidth - 58, topPos + 3, 52, 14).build());
        if (menu.device().isPresent() && shown >= 0) {
            addRenderableWidget(Button.builder(Component.translatable("gui.back"), button -> show(-1))
                .bounds(leftPos + imageWidth - 104, topPos + 3, 44, 14).build());
        }
        List<Row> rows = shown >= 0 ? lanRows(lans.get(shown)) : menu.device().map(this::faceRows).orElse(List.of());
        int listTop = shown < 0 && menu.device().flatMap(DeviceReport::power).isPresent() ? 54 : 44;
        addRenderableWidget(new ReportList(leftPos + 8, topPos + listTop, imageWidth - 16, panelHeight - listTop - 8, font, rows));
    }

    private void show(int lan) {
        shown = lan;
        panelHeight = heightFor(lan);
        rebuildWidgets();
    }

    private List<Row> faceRows(DeviceReport device) {
        var rows = new ArrayList<Row>();
        for (var face : device.faces()) {
            var heading = heading(device, face);
            if (face.lan() < 0) {
                rows.add(new Row(heading, Component.translatable("caac.diag.unplugged"), PLAIN, null));
                continue;
            }
            var lan = lans.get(face.lan());
            var summary = Component.translatable("caac.diag.face_summary", router(lan),
                    Integer.toString(lan.nodes().size() + lan.omittedNodes()), Integer.toString(lan.problems().size()));
            int index = face.lan();
            rows.add(new Row(heading, summary, HEADER, () -> show(index), lamp(lan)));
        }
        if (!device.routes().isEmpty() || device.block().equals("block.caac.basic_router")) {
            rows.add(Row.rule());
            rows.add(Row.plain(Component.translatable("caac.diag.route_table", Integer.toString(device.routes().size())), HEADER));
            if (device.routes().isEmpty()) rows.add(Row.plain(Component.translatable("caac.diag.no_routes"), PLAIN));
            for (var route : device.routes()) {
                boolean ok = route.problem().isEmpty();
                var detail = ok ? Component.translatable("caac.diag.route_ok")
                        : Component.translatable("caac.diag.route_problem." + route.problem(), route.nextHop());
                rows.add(new Row(Component.translatable("caac.diag.route", route.destination(), route.nextHop()), detail, ok ? PLAIN : BAD, null));
            }
        }
        return rows;
    }

    private List<Row> lanRows(LanReport lan) {
        var rows = new ArrayList<Row>();
        if (lan.problems().isEmpty()) {
            rows.add(Row.plain(Component.translatable("caac.diag.no_problems"), GOOD));
        } else {
            rows.add(Row.plain(Component.translatable("caac.diag.problems", Integer.toString(lan.problems().size())), HEADER));
            for (var problem : lan.problems()) {
                int color = PowerDiagnosis.CODES.contains(problem.code()) ? WARN : BAD;
                rows.add(Row.plain(Component.translatable("caac.diag.problem." + problem.code(), problem.args().toArray()), color));
            }
        }
        rows.add(Row.rule());
        rows.add(Row.plain(Component.translatable("caac.diag.nodes", Integer.toString(lan.nodes().size() + lan.omittedNodes())), HEADER));
        var duplicated = lan.nodes().stream().map(LanReport.Node::address).flatMap(Optional::stream)
                .collect(Collectors.groupingBy(ip -> ip, Collectors.counting()));
        for (var node : lan.nodes()) {
            boolean conflict = node.address().map(ip -> duplicated.get(ip) > 1).orElse(false);
            // A named address shows its name after it: "192.168.20.7 kiln1.local".
            var shown = node.name().<Component>map(name -> Component.translatable("caac.diag.named", address(node.address()), name))
                    .orElseGet(() -> address(node.address()));
            var heading = Component.translatable("caac.diag.node", shown, Component.translatable(node.block()));
            boolean optional = node.power().filter(power -> !power.router()).isPresent();
            int color = conflict ? BAD : weak(node) || node.address().isEmpty() && !optional ? WARN : PLAIN;
            rows.add(new Row(heading, nodeDetail(node), color, null));
        }
        if (lan.omittedNodes() > 0)
            rows.add(Row.plain(Component.translatable("caac.diag.omitted", Integer.toString(lan.omittedNodes())), PLAIN));
        return rows;
    }

    /** A router that is stopped, a generator that has nothing to burn, or a battery that is empty. */
    private static boolean weak(LanReport.Node node) { return node.power().map(DiagnosticsScreen::weak).orElse(false); }
    private static boolean weak(LanReport.NodePower power) {
        if (power.battery()) return batteryState(power) == SimpleBatteryCore.State.EMPTY;
        return power.router() ? !power.on()
                : power.state() == GeneratorCore.State.NO_FUEL.ordinal();
    }
    private static SimpleBatteryCore.State batteryState(LanReport.NodePower power) {
        return SimpleBatteryCore.State.values()[Math.clamp(power.state(), 0, SimpleBatteryCore.State.values().length - 1)];
    }
    private static String batteryWord(LanReport.NodePower power) {
        return batteryState(power).name().toLowerCase(Locale.ROOT);
    }
    /** What a node adds about its power: a router whether it runs and its battery, a generator what it does. */
    private static Component powerDetail(LanReport.NodePower power) {
        if (power.battery()) return Component.translatable("caac.diag.node_battery",
                Component.translatable("caac.battery.state." + batteryWord(power)), Integer.toString(power.percent()));
        if (power.router()) return Component.translatable(power.on() ? "caac.diag.node_running" : "caac.diag.node_stopped",
                Integer.toString(power.percent()));
        return Component.translatable(switch (GeneratorCore.State.values()[Math.clamp(power.state(), 0, 2)]) {
            case GENERATING -> "caac.diag.node_generating";
            case IDLE -> "caac.diag.node_idle";
            case NO_FUEL -> "caac.diag.node_no_fuel";
        });
    }
    /** The power line under a device's title: a router's state and figures, or a generator's. */
    private static Component[] devicePower(LanReport.NodePower power) {
        if (power.battery()) {
            var state = batteryState(power);
            var rate = switch (state) {
                case CHARGING -> Integer.toString(power.supply());
                case DISCHARGING -> Integer.toString(power.use());
                default -> "";
            };
            return new Component[]{Component.translatable("caac.diag.battery_" + batteryWord(power), rate),
                    Component.translatable("caac.diag.battery_detail", Integer.toString(power.percent()),
                            Integer.toString(power.supply()), Integer.toString(power.use()))};
        }
        if (power.router()) {
            return new Component[]{Component.translatable(power.on() ? "caac.diag.power_running" : "caac.diag.power_stopped"),
                    Component.translatable("caac.diag.power_detail", Integer.toString(power.supply()), Integer.toString(power.use()),
                            Integer.toString(power.percent()))};
        }
        var state = GeneratorCore.State.values()[Math.clamp(power.state(), 0, 2)];
        return new Component[]{Component.translatable(switch (state) {
            case GENERATING -> "caac.diag.generator_generating";
            case IDLE -> "caac.diag.generator_idle";
            case NO_FUEL -> "caac.diag.generator_no_fuel";
        }, Integer.toString(power.supply())), Component.translatable("caac.diag.generator_detail", Integer.toString(power.percent()))};
    }
    /** The charge of a LAN's Simple Batteries together: they are all alike, so the mean of their percents, rounded down. */
    static int lanBatteryPercent(int[] percents) { return com.asagistudio.caac.power.PowerDiagnosis.averagePercent(percents); }
    /** Green when the LAN has no problems, amber when it has some. */
    private static int lamp(LanReport lan) { return lan.problems().isEmpty() ? CaacGui.LAMP_ON : CaacGui.LAMP_OFF; }

    private static MutableComponent nodeDetail(LanReport.Node node) {
        var pos = node.pos();
        var x = Integer.toString(pos.getX());
        var y = Integer.toString(pos.getY());
        var z = Integer.toString(pos.getZ());
        var detail = node.perFace() ? Component.translatable("caac.diag.node_detail", faceName(node.face()), x, y, z)
                : Component.translatable("caac.diag.node_position", x, y, z);
        for (int port = 0; port < node.ports().size(); port++) {
            detail.append(Component.translatable("caac.diag.port", Integer.toString(port), service(node.ports().get(port))));
        }
        node.power().ifPresent(power -> detail.append(powerDetail(power)));
        return detail;
    }

    private static Component service(Optional<Service> service) {
        return Component.translatable(service.map(s -> "caac.service." + s.name().toLowerCase(Locale.ROOT)).orElse("caac.service.none"));
    }
    /** A Basic Router's NIC, named by its cable kind. */
    private static Component faceName(Direction key) { return CaacGui.nicName(key); }
    /**
     * A row's heading on a device's page: "IP: 192.168.1.10" for a single-address device, "LAN side: …" for a Basic
     * Router's NICs, and the side itself for a generator ("North: IP not set") or a battery, which has no IP ("North face").
     */
    static Component heading(DeviceReport device, DeviceReport.Face face) {
        if (device.bySide()) {
            var side = Component.translatable("caac.diag.side." + face.face().getSerializedName());
            return device.power().filter(LanReport.NodePower::battery).isPresent() ? Component.translatable("caac.diag.side_only", side)
                    : Component.translatable("caac.diag.face", side, address(face.address()));
        }
        return device.perFace() ? Component.translatable("caac.diag.face", faceName(face.face()), address(face.address()))
                : Component.translatable("caac.diag.nic", address(face.address()));
    }
    private static Component address(Optional<Ipv4Address> address) {
        return address.<Component>map(ip -> Component.literal(ip.toString())).orElseGet(() -> Component.translatable("caac.diag.no_ip"));
    }
    private static Component router(LanReport lan) {
        var gateways = lan.gateways();
        if (gateways.isEmpty()) return Component.translatable(lan.fiber() ? "caac.diag.no_link_router" : "caac.diag.no_router");
        if (lan.fiber() || gateways.size() > 1) {
            var subnet = gateways.getFirst().subnet();
            boolean transit = lan.fiber() && gateways.stream().allMatch(gateway -> gateway.subnet().equals(subnet));
            return transit ? Component.translatable("caac.diag.transit", subnet.toString(), Integer.toString(gateways.size()))
                    : Component.translatable("caac.diag.routers", Integer.toString(gateways.size()));
        }
        var gateway = gateways.getFirst();
        return Component.translatable("caac.diag.router", gateway.address().toString(), gateway.subnet().toString());
    }

    @Override public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        for (var child : children()) {
            if (child instanceof ReportList list && list.isMouseOver(x, y)) return list.mouseScrolled(x, y, scrollX, scrollY);
        }
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    @Override public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        CaacGui.panel(g, leftPos, topPos, imageWidth, panelHeight);
        for (var child : children()) {
            if (child instanceof ReportList list) CaacGui.inset(g, list.getX(), list.getY(), list.getRight(), list.getBottom());
        }
    }

    @Override protected void extractLabels(GuiGraphicsExtractor g, int x, int y) {
        g.text(font, title, titleLabelX, titleLabelY, TEXT, false);
        if (shown < 0) {
            menu.device().ifPresent(device -> {
                var pos = device.pos();
                g.text(font, Component.translatable("caac.diag.position", Integer.toString(pos.getX()),
                        Integer.toString(pos.getY()), Integer.toString(pos.getZ())), 8, 20, CaacGui.MUTED, false);
                if (device.power().isPresent()) {
                    // Power first: a stopped router answers nothing below it, so say why before its NICs.
                    var power = device.power().get();
                    var lines = devicePower(power);
                    boolean good = !weak(power) && !(power.battery() && batteryState(power) == SimpleBatteryCore.State.DISCHARGING);
                    CaacGui.lamp(g, 8, 32, good ? CaacGui.LAMP_ON : CaacGui.LAMP_OFF);
                    g.text(font, lines[0], 17, 31, good ? CaacGui.LAMP_ON_TEXT : CaacGui.LAMP_OFF_TEXT, false);
                    g.text(font, lines[1], 17, 41, CaacGui.MUTED, false);
                    return;
                }
                g.text(font, Component.translatable(device.perFace() ? "caac.diag.choose_face" : "caac.diag.choose_lan"),
                        8, 31, TEXT, false);
            });
            return;
        }
        var lan = lans.get(shown);
        CaacGui.lamp(g, 8, 21, lamp(lan));
        g.text(font, router(lan), 17, 20, TEXT, false);
        var size = Component.translatable("caac.diag.size", Integer.toString(lan.cables()),
                Integer.toString(lan.nodes().size() + lan.omittedNodes()));
        var face = menu.device().filter(DeviceReport::perFace)
                .flatMap(device -> device.faces().stream().filter(f -> f.lan() == shown).findFirst());
        var routerPower = lan.fiber() ? Optional.<LanReport.NodePower>empty() : lan.nodes().stream().map(LanReport.Node::power)
                .flatMap(Optional::stream).filter(LanReport.NodePower::router).findFirst();
        if (routerPower.isPresent()) {
            // A LAN's power is its router's: what comes in against what the LAN uses.
            var power = routerPower.get();
            // With Simple Batteries on its cables, their average charge, over the whole LAN as the server counted it.
            var line = lan.batteries() == 0
                    ? Component.translatable("caac.diag.lan_power", Integer.toString(power.supply()), Integer.toString(power.use()),
                            Integer.toString(power.percent()))
                    : Component.translatable("caac.diag.lan_power_batteries", Integer.toString(power.supply()), Integer.toString(power.use()),
                            Integer.toString(power.percent()), Integer.toString(lan.batteryPercent()));
            CaacGui.fitted(g, font, line, 17, 31, imageWidth - 8 - 17, CaacGui.MUTED, new CaacGui.Mouse(x, y, leftPos, topPos));
            return;
        }
        g.text(font, face.<Component>map(f -> Component.translatable("caac.diag.face_size", faceName(f.face()), size)).orElse(size),
                17, 31, CaacGui.MUTED, false);
    }
}
