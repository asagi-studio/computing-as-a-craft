package com.asagistudio.caac.network.topology;

import net.minecraft.core.Direction;

/**
 * The two kinds of cable. LAN cable joins devices and their router; fiber optic cable joins Basic Routers. A Basic
 * Router has one NIC per kind, whatever faces the cables touch, and names each NIC by a fixed {@link #key()} face
 * so that settings, reports and saves can refer to it.
 */
public enum CableKind {
    LAN(Direction.DOWN),
    FIBER(Direction.UP);

    private final Direction key;
    CableKind(Direction key) { this.key = key; }

    /** The face that names this kind's NIC on a Basic Router. */
    public Direction key() { return key; }
    /** The NIC a key face names; any face but {@code UP} names the LAN NIC. */
    public static CableKind ofKey(Direction key) { return key == FIBER.key ? FIBER : LAN; }
}
