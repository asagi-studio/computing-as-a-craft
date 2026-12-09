package com.asagistudio.caac.client.screen;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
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

    /**
     * Every screen with a text field gives the keys to it first: one that forgets lets "e" in a name such as
     * press.local close the screen. A screen of an application gets this from {@code AppScreen}.
     */
    @Test
    public void everyScreenWithFieldsKeepsTheirKeys() throws IOException {
        var missing = new java.util.ArrayList<String>();
        try (var files = Files.list(Path.of("src/main/java/com/asagistudio/caac/client/screen"))) {
            for (var file : files.toList()) {
                var source = Files.readString(file);
                boolean fields = source.contains("new EditBox(") || source.contains("destinationBox(") || source.contains("fields(");
                boolean screen = source.contains("extends AbstractContainerScreen");
                if (fields && screen && !source.contains("CaacGui.typing(getFocused(), event)")) missing.add(file.getFileName().toString());
            }
        }
        assertTrue("Screens whose fields lose keys: " + missing, missing.isEmpty());
    }
}
