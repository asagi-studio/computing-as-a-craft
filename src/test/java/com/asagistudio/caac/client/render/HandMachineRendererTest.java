package com.asagistudio.caac.client.render;

import static com.asagistudio.caac.client.render.HandMachineRenderer.Lying.MADE;
import static com.asagistudio.caac.client.render.HandMachineRenderer.Lying.MATERIAL;
import static com.asagistudio.caac.client.render.HandMachineRenderer.Lying.NOTHING;
import static com.asagistudio.caac.client.render.HandMachineRenderer.Lying.RESULT;
import static com.asagistudio.caac.client.render.HandMachineRenderer.Lying.WORKED;
import static org.junit.Assert.assertEquals;

import com.asagistudio.caac.block.machine.hand.HandWork;
import org.junit.Test;

/** What the hand machines draw: the coil's thickness, and what lies on a press's bed or a wire drawer's die as it turns. */
public class HandMachineRendererTest {
    @Test
    public void theCoilGrowsAt1_17And49Wires() {
        assertEquals(0, HandMachineRenderer.coil(0));
        assertEquals(1, HandMachineRenderer.coil(1));
        assertEquals(1, HandMachineRenderer.coil(16));
        assertEquals(2, HandMachineRenderer.coil(17));
        assertEquals(2, HandMachineRenderer.coil(48));
        assertEquals(3, HandMachineRenderer.coil(49));
        assertEquals(3, HandMachineRenderer.coil(64));
    }

    /** The last ingot is taken as its turn begins: the press still shows it until its head is down, then the plate. */
    @Test
    public void thePressShowsTheLastIngotUntilItsHeadIsDown() {
        assertEquals(WORKED, HandMachineRenderer.lying(HandWork.PRESS, false, true, true, 0.2F));
        assertEquals(MADE, HandMachineRenderer.lying(HandWork.PRESS, false, true, true, 0.6F));
        assertEquals(RESULT, HandMachineRenderer.lying(HandWork.PRESS, false, true, true, 1F));
        // A hopper that takes the plate at once does not matter: the plate is drawn from the ingot it was.
        assertEquals(MADE, HandMachineRenderer.lying(HandWork.PRESS, true, true, true, 0.9F));
        // With ingots left, the plate shows as the head goes back up, and the next ingot once it is up.
        assertEquals(WORKED, HandMachineRenderer.lying(HandWork.PRESS, true, true, true, 0.2F));
        assertEquals(MADE, HandMachineRenderer.lying(HandWork.PRESS, true, true, true, 0.6F));
        assertEquals(MATERIAL, HandMachineRenderer.lying(HandWork.PRESS, true, true, true, 1F));
        assertEquals(MATERIAL, HandMachineRenderer.lying(HandWork.PRESS, true, true, false, 0.2F));
    }

    /** The wire drawer shows the last plate until its turn ends, and nothing once it is drawn. */
    @Test
    public void theWireDrawerShowsTheLastPlateUntilTheTurnEnds() {
        assertEquals(WORKED, HandMachineRenderer.lying(HandWork.WIRE_DRAWER, false, true, true, 0.9F));
        assertEquals(NOTHING, HandMachineRenderer.lying(HandWork.WIRE_DRAWER, false, true, true, 1F));
        assertEquals(NOTHING, HandMachineRenderer.lying(HandWork.WIRE_DRAWER, false, false, false, 1F));
        assertEquals(MATERIAL, HandMachineRenderer.lying(HandWork.WIRE_DRAWER, true, true, false, 0.5F));
        // A plate put in during the last turn waits until the turn is done.
        assertEquals(WORKED, HandMachineRenderer.lying(HandWork.WIRE_DRAWER, true, true, true, 0.5F));
        assertEquals(MATERIAL, HandMachineRenderer.lying(HandWork.WIRE_DRAWER, true, true, true, 1F));
    }
}
