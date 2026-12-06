package com.asagistudio.caac.client.screen;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import net.minecraft.client.input.KeyEvent;
import org.junit.Test;

/** A focused edit box keeps the keys a player types, so letters such as "e" do not close the screen. */
public class FieldKeysTest {
    private static KeyEvent key(int code) { return new KeyEvent(code, 0, 0); }

    @Test
    public void lettersDigitsAndEditingKeysStayInTheField() {
        // e (the inventory key), q (drop), 1 and 9 (hotbar), Backspace, Delete, the arrows, Home, End and Enter.
        for (int code : new int[] {69, 81, 49, 57, 259, 261, 262, 263, 268, 269, 257}) {
            assertTrue("Key " + code + " stays in the field", CaacGui.fieldKeeps(key(code)));
        }
        assertTrue("Ctrl+A stays in the field", CaacGui.fieldKeeps(new KeyEvent(65, 0, 2)));
    }

    @Test
    public void escapeClosesAndTabMovesOn() {
        assertFalse("Escape closes the screen", CaacGui.fieldKeeps(key(256)));
        assertFalse("Tab moves to the next field", CaacGui.fieldKeeps(key(258)));
    }
}
