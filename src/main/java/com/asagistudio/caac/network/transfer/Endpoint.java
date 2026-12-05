package com.asagistudio.caac.network.transfer;

import com.asagistudio.caac.network.address.Ipv4Address;
import java.util.Optional;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** An application at "IPv4 : port", where items come from or go to; empty until the player sets it. */
public record Endpoint(Optional<Ipv4Address> address, int port) {
    public static final Endpoint NONE = new Endpoint(Optional.empty(), 0);

    public static Endpoint of(Ipv4Address address, int port) { return new Endpoint(Optional.of(address), port); }
    public boolean set() { return address.isPresent(); }
    /** "192.168.1.10:0", or empty when unset. */
    public String label() { return address.map(ip -> ip + ":" + port).orElse(""); }
    public String addressText() { return address.map(Ipv4Address::toString).orElse(""); }

    public void save(ValueOutput out, String name) {
        address.ifPresent(ip -> {
            out.putString(name, ip.toString());
            out.putInt(name + "_port", port);
        });
    }
    public static Endpoint load(ValueInput in, String name) {
        return Ipv4Address.parse(in.getStringOr(name, ""))
                .map(ip -> of(ip, Math.max(0, in.getIntOr(name + "_port", 0)))).orElse(NONE);
    }
}
