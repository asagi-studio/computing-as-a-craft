package com.asagistudio.caac.power;

import com.asagistudio.caac.block.NetworkDeviceEntity;
import com.asagistudio.caac.block.router.RouterBlockEntity;
import com.asagistudio.caac.network.topology.CableNetwork;
import java.util.List;
import net.minecraft.core.Direction;

/**
 * Whether the devices on a LAN have power. Power comes from the routers on the LAN's cables, configured or not: the
 * devices run while one of them runs. A LAN without a router has no power at all.
 */
public final class LanPower {
    /** {@code error} names the {@code caac.*} message when the LAN has no power, with {@code details} as its arguments. */
    public record Status(String error, List<String> details) {
        public static final Status RUNNING = new Status(null, List.of());
        public boolean running() { return error == null; }
    }
    private LanPower() {}

    public static Status of(CableNetwork lan) {
        RouterBlockEntity stopped = null;
        for (var port : lan.ports()) {
            if (!(port.device() instanceof RouterBlockEntity router)) continue;
            if (router.running()) return Status.RUNNING;
            if (stopped == null) stopped = router;
        }
        return stopped == null ? new Status("no_router_power", List.of()) : new Status("router_stopped", List.of(stopped.label()));
    }

    /** The power of the LAN {@code device} is on. A device with no cable has none. */
    public static Status of(NetworkDeviceEntity device) {
        Direction face = device.nic(device.summaryFace());
        if (!device.connected(face)) return new Status("disconnected", List.of());
        return of(CableNetwork.scan(device, face));
    }
}
