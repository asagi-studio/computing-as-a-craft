package com.asagistudio.caac.network.diagnostics;

import com.asagistudio.caac.network.address.Ipv4Address;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;

/**
 * A device's NICs as the network tester reports them, with a {@link LanReport} for each cabled one, and for a Basic
 * Router its static routes. A single-address device has one NIC, listed once; {@code perFace} marks a Basic Router,
 * whose two NICs (LAN and fiber) are listed under their {@link com.asagistudio.caac.network.topology.CableKind#key() key} faces.
 */
public record DeviceReport(String block, BlockPos pos, boolean perFace, List<Face> faces, List<LanReport> lans,
                           List<RouteCheck> routes, Optional<LanReport.NodePower> power) {
    public DeviceReport(String block, BlockPos pos, boolean perFace, List<Face> faces, List<LanReport> lans, List<RouteCheck> routes) {
        this(block, pos, perFace, faces, lans, routes, Optional.empty());
    }
    /** {@code lan} indexes {@link DeviceReport#lans()} when the NIC is cabled, and is -1 otherwise. */
    public record Face(Direction face, Optional<Ipv4Address> address, int lan) {}
    /** A static route and the {@code caac.*} problem that stops its next hop, or an empty problem when it works. */
    public record RouteCheck(String destination, String nextHop, String problem) {}

    /**
     * Whether its rows are the faces themselves (a generator or a battery: one LAN per cabled face, named by the side
     * it leaves on), so two faces on look-alike LANs can still be told apart.
     */
    public boolean bySide() { return power.filter(p -> !p.router()).isPresent(); }

    public DeviceReport {
        faces = List.copyOf(faces);
        lans = List.copyOf(lans);
        routes = List.copyOf(routes);
    }

    public static void write(FriendlyByteBuf buf, DeviceReport report) {
        buf.writeUtf(report.block);
        buf.writeBlockPos(report.pos);
        buf.writeBoolean(report.perFace);
        buf.writeVarInt(report.faces.size());
        for (var face : report.faces) {
            buf.writeEnum(face.face());
            LanReport.writeAddress(buf, face.address());
            buf.writeVarInt(face.lan() + 1);
        }
        buf.writeVarInt(report.lans.size());
        for (var lan : report.lans) LanReport.write(buf, lan);
        buf.writeVarInt(report.routes.size());
        for (var route : report.routes) {
            buf.writeUtf(route.destination());
            buf.writeUtf(route.nextHop());
            buf.writeUtf(route.problem());
        }
        LanReport.NodePower.write(buf, report.power);
    }

    public static DeviceReport read(FriendlyByteBuf buf) {
        var block = buf.readUtf();
        var pos = buf.readBlockPos();
        boolean perFace = buf.readBoolean();
        var faces = new ArrayList<Face>();
        for (int i = 0, n = LanReport.count(buf, 6); i < n; i++)
            faces.add(new Face(buf.readEnum(Direction.class), LanReport.readAddress(buf), buf.readVarInt() - 1));
        var lans = new ArrayList<LanReport>();
        for (int i = 0, n = LanReport.count(buf, 6); i < n; i++) lans.add(LanReport.read(buf));
        for (var face : faces) {
            if (face.lan() < -1 || face.lan() >= lans.size()) throw new DecoderException("Bad LAN index");
        }
        var routes = new ArrayList<RouteCheck>();
        for (int i = 0, n = LanReport.count(buf, 64); i < n; i++) routes.add(new RouteCheck(buf.readUtf(), buf.readUtf(), buf.readUtf()));
        return new DeviceReport(block, pos, perFace, faces, lans, routes, LanReport.NodePower.read(buf));
    }
}
