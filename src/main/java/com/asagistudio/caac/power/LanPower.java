package com.asagistudio.caac.power;

import com.asagistudio.caac.block.router.RouterBlockEntity;
import com.asagistudio.caac.network.topology.CableNetwork;
import java.util.List;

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
}
