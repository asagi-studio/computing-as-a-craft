package com.asagistudio.caac.menu;

import com.asagistudio.caac.network.transfer.Endpoint;

/**
 * Whether a screen's destination fields still name what the server has saved. The server sends the saved text and
 * port when the screen opens and again after every Set it accepts ({@link
 * com.asagistudio.caac.network.payload.SavedDestination}), and the screen shows what the saved destination reaches
 * only while the fields name exactly that destination.
 */
public final class SavedField {
    private SavedField() {}

    /** Whether fields holding {@code typed} and {@code port} name {@code saved}: "kiln1" names what was saved as "kiln1.local". */
    public static boolean shows(Endpoint saved, String typed, int port) {
        return saved.label().equals(Endpoint.parse(typed, port).label());
    }
    /** What a port field holds as a number: empty or unreadable is 0, as the server reads it. */
    public static int port(String typed) {
        try {
            return typed.isEmpty() ? 0 : Integer.parseInt(typed);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** A menu whose screen has destination fields, told what the server saved for one of them. */
    public interface Holder {
        void saved(String field, Endpoint endpoint);
    }
}
