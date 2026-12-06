package com.asagistudio.caac.menu;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.asagistudio.caac.network.transfer.Endpoint;
import org.junit.Test;

/** A screen shows what a saved destination reaches only while its fields name exactly that destination. */
public class SavedFieldTest {
    @Test
    public void aNameMatchesHoweverItIsTyped() {
        var saved = Endpoint.parse("kiln1", 0);
        assertTrue(SavedField.shows(saved, "kiln1", 0));
        assertTrue(SavedField.shows(saved, "KILN1.local", 0));
        assertFalse("Another name", SavedField.shows(saved, "kiln2", 0));
        assertFalse("Another port", SavedField.shows(saved, "kiln1", 1));
        assertFalse("Not set yet", SavedField.shows(Endpoint.NONE, "kiln1", 0));
    }

    /** "an.local" and "c0.local" have the same String hash: an unsaved c0.local must not show what an.local reaches. */
    @Test
    public void namesWithTheSameHashAreStillDifferent() {
        assertEquals("an.local:0".hashCode(), "c0.local:0".hashCode());
        var saved = Endpoint.parse("an.local", 0);
        assertTrue(SavedField.shows(saved, "an.local", 0));
        assertFalse(SavedField.shows(saved, "c0.local", 0));
    }

    @Test
    public void addressesAndNothing() {
        var saved = Endpoint.parse("192.168.1.10", 2);
        assertTrue(SavedField.shows(saved, "192.168.1.10", 2));
        assertFalse(SavedField.shows(saved, "192.168.1.11", 2));
        assertTrue("Empty fields show an unset destination", SavedField.shows(Endpoint.NONE, "", 0));
    }

    @Test
    public void portFieldsReadAsTheServerDoes() {
        assertEquals(0, SavedField.port(""));
        assertEquals(12, SavedField.port("12"));
        assertEquals(0, SavedField.port("99999999999"));
    }
}
