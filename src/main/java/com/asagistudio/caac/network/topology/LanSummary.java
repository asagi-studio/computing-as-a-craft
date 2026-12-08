package com.asagistudio.caac.network.topology;

import com.asagistudio.caac.block.NetworkDeviceEntity;
import com.asagistudio.caac.block.router.RouterBlockEntity;
import com.asagistudio.caac.network.address.Ipv4Subnet;
import java.util.Optional;
import net.minecraft.core.Direction;

/**
 * What a device's settings screen tells about the LAN behind one of its NICs: the subnet its router serves, and
 * how many devices other than routers are attached. {@code cabled} is false when no cable reaches that NIC.
 */
public record LanSummary(boolean cabled, Optional<Ipv4Subnet> subnet, int devices) {
    public static final LanSummary UNPLUGGED = new LanSummary(false, Optional.empty(), 0);

    /**
     * A router reports the subnet it serves itself. Any other device reports the subnet of the LAN's one router
     * face, or none when the LAN has no router face or more than one.
     */
    public static LanSummary of(NetworkDeviceEntity device, Direction face) {
        face = device.nic(face);
        if (!device.connected(face)) return UNPLUGGED;
        var lan = CableNetwork.scan(device, face);
        // A device cabled to the LAN on two faces (a battery, a PC) is one device.
        int devices = (int)lan.ports().stream().map(port -> port.device()).filter(d -> !(d instanceof RouterBlockEntity)).distinct().count();
        Optional<Ipv4Subnet> subnet = device instanceof RouterBlockEntity router ? router.subnet(face)
                : lan.gateways().size() == 1 ? Optional.of(lan.gateways().getFirst().subnet()) : Optional.empty();
        return new LanSummary(true, subnet, devices);
    }
}
