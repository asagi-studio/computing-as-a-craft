package com.asagistudio.caac.block;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;

/** Which way the front of a box-shaped device faces: back at the player who placed it, turned as a structure turns. */
public final class DeviceFront {
    private DeviceFront() {}

    /** The front when a player looking toward {@code looking} places the device. */
    public static Direction placed(Direction looking) { return looking.getOpposite(); }
    /** The front after the device is turned, as a structure turns it. */
    public static Direction rotated(Direction front, Rotation rotation) { return rotation.rotate(front); }
    /** The front after the device is reflected, as a structure reflects it. */
    public static Direction mirrored(Direction front, Mirror mirror) { return mirror.mirror(front); }
}
