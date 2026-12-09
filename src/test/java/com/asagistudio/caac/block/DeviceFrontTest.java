package com.asagistudio.caac.block;

import static org.junit.Assert.assertEquals;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import org.junit.Test;

/** A PC, a router or a generator shows its front to the player who placed it, and turns with a structure. */
public class DeviceFrontTest {
    @Test
    public void theFrontFacesThePlayerWhoPlacedIt() {
        // A player north of the block looks south at it: the front faces north, back at the player.
        assertEquals(Direction.NORTH, DeviceFront.placed(Direction.SOUTH));
        assertEquals(Direction.SOUTH, DeviceFront.placed(Direction.NORTH));
        assertEquals(Direction.EAST, DeviceFront.placed(Direction.WEST));
        assertEquals(Direction.WEST, DeviceFront.placed(Direction.EAST));
    }

    @Test
    public void aTurnedStructureTurnsTheFront() {
        assertEquals(Direction.NORTH, DeviceFront.rotated(Direction.NORTH, Rotation.NONE));
        assertEquals(Direction.EAST, DeviceFront.rotated(Direction.NORTH, Rotation.CLOCKWISE_90));
        assertEquals(Direction.SOUTH, DeviceFront.rotated(Direction.NORTH, Rotation.CLOCKWISE_180));
        assertEquals(Direction.WEST, DeviceFront.rotated(Direction.NORTH, Rotation.COUNTERCLOCKWISE_90));
        assertEquals(Direction.NORTH, DeviceFront.rotated(Direction.WEST, Rotation.CLOCKWISE_90));
    }

    @Test
    public void aReflectedStructureReflectsTheFront() {
        // FRONT_BACK flips east and west; LEFT_RIGHT flips north and south.
        assertEquals(Direction.WEST, DeviceFront.mirrored(Direction.EAST, Mirror.FRONT_BACK));
        assertEquals(Direction.NORTH, DeviceFront.mirrored(Direction.NORTH, Mirror.FRONT_BACK));
        assertEquals(Direction.SOUTH, DeviceFront.mirrored(Direction.NORTH, Mirror.LEFT_RIGHT));
        assertEquals(Direction.EAST, DeviceFront.mirrored(Direction.EAST, Mirror.LEFT_RIGHT));
        assertEquals(Direction.SOUTH, DeviceFront.mirrored(Direction.SOUTH, Mirror.NONE));
    }
}
