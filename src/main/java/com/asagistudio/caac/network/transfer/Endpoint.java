package com.asagistudio.caac.network.transfer;

import com.asagistudio.caac.network.address.Ipv4Address;
import com.asagistudio.caac.network.naming.Destination;
import java.util.Optional;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * An application at "address : port", where items come from or go to; empty until the player sets it. The address
 * is an IPv4 address or a name, kept as typed and looked up each time items move.
 */
public record Endpoint(Optional<Destination> destination, int port) {
    public static final Endpoint NONE = new Endpoint(Optional.empty(), 0);

    public static Endpoint of(Ipv4Address address, int port) { return of(new Destination.Address(address), port); }
    public static Endpoint of(Destination destination, int port) { return new Endpoint(Optional.of(destination), port); }
    public boolean set() { return destination.isPresent(); }
    /** "192.168.1.10:0" or "kiln1.local:0", or empty when unset. */
    public String label() { return destination.map(d -> d.text() + ":" + port).orElse(""); }
    /** The address or name as typed, or empty when unset. */
    public String text() { return destination.map(Destination::text).orElse(""); }

    public void save(ValueOutput out, String name) {
        destination.ifPresent(d -> {
            out.putString(name, d.text());
            out.putInt(name + "_port", port);
        });
    }
    public static Endpoint load(ValueInput in, String name) { return parse(in.getStringOr(name, ""), in.getIntOr(name + "_port", 0)); }
    /** The endpoint {@code text} names, or {@link #NONE} when it names nothing. */
    public static Endpoint parse(String text, int port) {
        var parsed = Destination.parse(text);
        return parsed.ok() ? of(parsed.destination(), Math.max(0, port)) : NONE;
    }
}
