package com.asagistudio.caac.network.diagnostics;

import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.address.Ipv4Subnet;
import com.asagistudio.caac.network.service.Service;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;

/**
 * One network as the network tester reports it: its cables, router interfaces, the device NICs attached to it,
 * and the problems found. {@code omittedNodes} counts NICs left out beyond {@link #MAX_NODES}. {@code fiber} marks
 * a router-to-router link of fiber optic cable.
 */
public record LanReport(int cables, List<Gateway> gateways, List<Node> nodes, int omittedNodes, List<Problem> problems,
                        boolean fiber, int batteries, int batteryPercent) {
    public static final int MAX_NODES = 1024;
    public static final int MAX_PROBLEMS = 256;
    /** The longest name a node shows: a label and its domain. */
    private static final int MAX_NAME = 64;

    /** A configured router NIC: {@code forwards} marks a Basic Router, which may share a fiber link with other Basic Routers. */
    public record Gateway(BlockPos router, Direction face, Ipv4Subnet subnet, Ipv4Address address, boolean forwards) {}
    /**
     * A device NIC attached to the LAN. {@code block} is the block's translation key. {@code perFace} marks a device
     * with more than one NIC (a Basic Router), whose {@code face} is then the NIC's {@link
     * com.asagistudio.caac.network.topology.CableKind#key() key}, the only case where it means something to the player. {@code ports}
     * lists what each application port runs, and is empty for devices without card slots. {@code name} is the
     * address's {@code .local} name on this LAN, when the LAN's DHCP server gives it one.
     */
    public record Node(String block, BlockPos pos, Direction face, boolean perFace, Optional<Ipv4Address> address,
                       List<Optional<Service>> ports, Optional<NodePower> power, Optional<String> name) {
        public Node(String block, BlockPos pos, Direction face, boolean perFace, Optional<Ipv4Address> address,
                    List<Optional<Service>> ports) {
            this(block, pos, face, perFace, address, ports, Optional.empty(), Optional.empty());
        }
    }
    /**
     * The power of a router, generator or Simple Battery. A router tells whether it runs, what it is offered and uses per
     * tick, and its battery in percent. A generator tells whether it burns, what it hands out, its buffer in percent, and
     * its {@code state} ({@link com.asagistudio.caac.power.GeneratorCore.State} ordinal). A battery tells what comes in
     * ({@code supply}) and goes out ({@code use}) per tick, its charge in percent, and its {@code state}
     * ({@link com.asagistudio.caac.power.SimpleBatteryCore.State} ordinal).
     */
    public record NodePower(Source source, boolean on, int supply, int use, int percent, int state) {
        public enum Source { ROUTER, GENERATOR, BATTERY }
        public boolean router() { return source == Source.ROUTER; }
        public boolean battery() { return source == Source.BATTERY; }
        static void write(FriendlyByteBuf buf, Optional<NodePower> power) {
            buf.writeBoolean(power.isPresent());
            power.ifPresent(p -> {
                buf.writeEnum(p.source);
                buf.writeBoolean(p.on);
                buf.writeVarInt(p.supply);
                buf.writeVarInt(p.use);
                buf.writeVarInt(p.percent);
                buf.writeVarInt(p.state);
            });
        }
        static Optional<NodePower> read(FriendlyByteBuf buf) {
            if (!buf.readBoolean()) return Optional.empty();
            return Optional.of(new NodePower(buf.readEnum(Source.class), buf.readBoolean(), buf.readVarInt(), buf.readVarInt(),
                    buf.readVarInt(), buf.readVarInt()));
        }
    }
    /** A finding shown as {@code caac.diag.problem.<code>} with {@code args}. */
    public record Problem(String code, List<String> args) {}

    /** A report with no Simple Batteries on its cables. */
    public LanReport(int cables, List<Gateway> gateways, List<Node> nodes, int omittedNodes, List<Problem> problems, boolean fiber) {
        this(cables, gateways, nodes, omittedNodes, problems, fiber, 0, 0);
    }
    /**
     * {@code batteries} counts every Simple Battery on its cables, and {@code batteryPercent} is their average charge,
     * both over the whole LAN, not only the {@link #MAX_NODES} nodes it lists.
     */
    public LanReport {
        gateways = List.copyOf(gateways);
        nodes = List.copyOf(nodes);
        problems = List.copyOf(problems);
    }

    public static void write(FriendlyByteBuf buf, LanReport report) {
        buf.writeVarInt(report.cables);
        buf.writeVarInt(report.gateways.size());
        for (var gateway : report.gateways) {
            buf.writeBlockPos(gateway.router());
            buf.writeEnum(gateway.face());
            buf.writeInt(gateway.subnet().network().bits());
            buf.writeByte(gateway.subnet().prefix());
            buf.writeInt(gateway.address().bits());
            buf.writeBoolean(gateway.forwards());
        }
        buf.writeVarInt(report.nodes.size());
        for (var node : report.nodes) {
            buf.writeUtf(node.block());
            buf.writeBlockPos(node.pos());
            buf.writeEnum(node.face());
            buf.writeBoolean(node.perFace());
            writeAddress(buf, node.address());
            buf.writeVarInt(node.ports().size());
            for (var service : node.ports()) buf.writeVarInt(service.map(s -> s.ordinal() + 1).orElse(0));
            NodePower.write(buf, node.power());
            buf.writeBoolean(node.name().isPresent());
            node.name().ifPresent(name -> buf.writeUtf(name, MAX_NAME));
        }
        buf.writeVarInt(report.omittedNodes);
        buf.writeVarInt(report.problems.size());
        for (var problem : report.problems) {
            buf.writeUtf(problem.code());
            buf.writeVarInt(problem.args().size());
            for (var arg : problem.args()) buf.writeUtf(arg);
        }
        buf.writeBoolean(report.fiber);
        buf.writeVarInt(report.batteries);
        buf.writeVarInt(report.batteryPercent);
    }

    public static LanReport read(FriendlyByteBuf buf) {
        int cables = buf.readVarInt();
        var gateways = new ArrayList<Gateway>();
        for (int i = 0, n = count(buf, MAX_NODES); i < n; i++) {
            var pos = buf.readBlockPos();
            var face = buf.readEnum(Direction.class);
            var network = new Ipv4Address(buf.readInt());
            int prefix = buf.readUnsignedByte();
            var subnet = Ipv4Subnet.parse(network + "/" + prefix).orElseThrow(() -> new DecoderException("Invalid subnet"));
            gateways.add(new Gateway(pos, face, subnet, new Ipv4Address(buf.readInt()), buf.readBoolean()));
        }
        var nodes = new ArrayList<Node>();
        for (int i = 0, n = count(buf, MAX_NODES); i < n; i++) {
            var block = buf.readUtf();
            var pos = buf.readBlockPos();
            var face = buf.readEnum(Direction.class);
            boolean perFace = buf.readBoolean();
            var address = readAddress(buf);
            var ports = new ArrayList<Optional<Service>>();
            for (int p = 0, portCount = count(buf, 16); p < portCount; p++) {
                int value = buf.readVarInt();
                if (value < 0 || value > Service.values().length) throw new DecoderException("Unknown service " + value);
                ports.add(value == 0 ? Optional.empty() : Optional.of(Service.values()[value - 1]));
            }
            var power = NodePower.read(buf);
            nodes.add(new Node(block, pos, face, perFace, address, ports, power,
                    buf.readBoolean() ? Optional.of(buf.readUtf(MAX_NAME)) : Optional.empty()));
        }
        int omitted = buf.readVarInt();
        var problems = new ArrayList<Problem>();
        for (int i = 0, n = count(buf, MAX_PROBLEMS); i < n; i++) {
            var code = buf.readUtf();
            var args = new ArrayList<String>();
            for (int a = 0, m = count(buf, 8); a < m; a++) args.add(buf.readUtf());
            problems.add(new Problem(code, args));
        }
        boolean fiber = buf.readBoolean();
        int batteries = buf.readVarInt(), batteryPercent = buf.readVarInt();
        if (batteries < 0 || batteryPercent < 0 || batteryPercent > 100) throw new DecoderException("Bad battery charge");
        return new LanReport(cables, gateways, nodes, omitted, problems, fiber, batteries, batteryPercent);
    }

    static void writeAddress(FriendlyByteBuf buf, Optional<Ipv4Address> address) {
        buf.writeBoolean(address.isPresent());
        address.ifPresent(ip -> buf.writeInt(ip.bits()));
    }
    static Optional<Ipv4Address> readAddress(FriendlyByteBuf buf) {
        return buf.readBoolean() ? Optional.of(new Ipv4Address(buf.readInt())) : Optional.empty();
    }
    static int count(FriendlyByteBuf buf, int limit) {
        int count = buf.readVarInt();
        if (count < 0 || count > limit) throw new DecoderException("Too many entries: " + count);
        return count;
    }
}
