package com.asagistudio.caac.network.topology;

/**
 * A count that goes up whenever the cabling changes anywhere: a cable or a device placed or removed, or a cable cut or
 * joined again with the wiring wrench. Routers and generators keep what their cables reach (batteries, routers) between
 * scans; when the count has moved since they looked, they look again before moving power, so a battery cut off or
 * taken away gives and takes nothing more, not even for the rest of the window.
 */
public final class CableTopology {
    private static long changes;

    private CableTopology() {}

    /** The cabling changed. Server thread only. */
    public static void changed() { changes++; }
    /** How many times the cabling has changed: compare with the count from the last scan. */
    public static long changes() { return changes; }
}
