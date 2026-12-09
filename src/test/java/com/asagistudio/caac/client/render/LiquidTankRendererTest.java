package com.asagistudio.caac.client.render;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Liquid that gives off light (lava) glows in the tank; other liquid takes the light where the tank stands. */
public class LiquidTankRendererTest {
    private static int packed(int block, int sky) { return block << 4 | sky << 20; }

    @Test
    public void lavaRaisesTheBlockLight() {
        assertEquals(packed(15, 3), LiquidTankRenderer.glowing(packed(2, 3), 15));
    }

    @Test
    public void waterKeepsTheLight() {
        assertEquals(packed(2, 3), LiquidTankRenderer.glowing(packed(2, 3), 0));
    }

    @Test
    public void aColourWithoutAlphaIsOpaqueAndOneWithAlphaKeepsIt() {
        assertEquals(0xFF3F76E4, LiquidTankRenderer.opaqueUnlessSet(0x3F76E4));
        assertEquals(0x803F76E4, LiquidTankRenderer.opaqueUnlessSet(0x803F76E4));
        assertEquals(-1, LiquidTankRenderer.opaqueUnlessSet(-1));
    }

    @Test
    public void aBrighterPlaceStaysBright() {
        assertEquals(packed(14, 15), LiquidTankRenderer.glowing(packed(14, 15), 10));
    }
}
