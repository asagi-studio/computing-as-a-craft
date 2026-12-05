package com.asagistudio.caac.menu;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.asagistudio.caac.network.transfer.Endpoint;
import org.junit.Test;

/** A screen knows whether its fields still name what the server has saved, from two short values. */
public class SavedFieldTest {
    /** The values as the client receives them: a data slot carries a short. */
    private static boolean shows(Endpoint saved, String typed, int port) {
        return SavedField.shows((short) SavedField.value(saved, 0), (short) SavedField.value(saved, 1), typed, port);
    }

    @Test
    public void aNameMatchesHoweverItIsTyped() {
        var saved = Endpoint.parse("kiln1", 0);
        assertTrue(shows(saved, "kiln1", 0));
        assertTrue(shows(saved, "KILN1.local", 0));
        assertFalse("Another name", shows(saved, "kiln2", 0));
        assertFalse("Another port", shows(saved, "kiln1", 1));
        assertFalse("Not set yet", shows(Endpoint.NONE, "kiln1", 0));
    }

    @Test
    public void addressesAndNothing() {
        var saved = Endpoint.parse("192.168.1.10", 2);
        assertTrue(shows(saved, "192.168.1.10", 2));
        assertFalse(shows(saved, "192.168.1.11", 2));
        assertTrue("Empty fields show an unset destination", shows(Endpoint.NONE, "", 0));
    }

    @Test
    public void everyFingerprintSurvivesTheShorts() {
        for (var text : new String[] {"a", "kiln1", "furnace-line-07", "10.0.0.1", "zz"}) {
            for (int port = 0; port < 3; port++) assertTrue(text + ":" + port, shows(Endpoint.parse(text, port), text, port));
        }
    }

    @Test
    public void portFieldsReadAsTheServerDoes() {
        assertEquals(0, SavedField.port(""));
        assertEquals(12, SavedField.port("12"));
        assertEquals(0, SavedField.port("99999999999"));
    }
}
