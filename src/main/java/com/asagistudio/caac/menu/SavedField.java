package com.asagistudio.caac.menu;

import com.asagistudio.caac.network.transfer.Endpoint;

/**
 * What a destination field has saved on the server, sent to the screen as a fingerprint in two short values. The
 * screen shows what the saved destination reaches only while its fields still name the same destination, and the
 * fingerprint follows every Set, so a value just accepted shows its result at once.
 */
public final class SavedField {
    private SavedField() {}

    public static final int VALUES = 2;

    /** The fingerprint of an endpoint: its text as saved ("kiln1.local:0"), so "kiln1" and "KILN1.local" match it. */
    static int print(Endpoint endpoint) { return endpoint.label().hashCode(); }
    /** The value a menu sends at {@code index}: the high half of the fingerprint, then the low half. */
    public static int value(Endpoint endpoint, int index) {
        int print = print(endpoint);
        return index == 0 ? print >>> 16 : print & 0xffff;
    }
    /** Whether the fields, holding {@code typed} and {@code port}, name what the values {@code high} and {@code low} stand for. */
    public static boolean shows(int high, int low, String typed, int port) {
        return print(Endpoint.parse(typed, port)) == ((high << 16) | (low & 0xffff));
    }
    /** What a port field holds as a number: empty or unreadable is 0, as the server reads it. */
    public static int port(String typed) {
        try {
            return typed.isEmpty() ? 0 : Integer.parseInt(typed);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
