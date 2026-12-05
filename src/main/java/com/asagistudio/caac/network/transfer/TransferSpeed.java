package com.asagistudio.caac.network.transfer;

/**
 * How fast a Simple Data Transporter moves items: one item every {@link #interval()} ticks. The Simple tier tops out
 * at 2.5 items a second, and a transporter can be stopped (0 a second); "-" and "+" on its screen step through the levels.
 */
public enum TransferSpeed {
    /** Sends nothing: the transporter stays put until a faster speed is chosen. */
    STOPPED(0, "0"),
    SLOWEST(40, "0.5"),
    SLOW(20, "1.0"),
    FAST(10, "2.0"),
    SIMPLE_MAX(TransferSettings.SIMPLE_INTERVAL, "2.5");

    private final int interval;
    private final String perSecond;

    TransferSpeed(int interval, String perSecond) {
        this.interval = interval;
        this.perSecond = perSecond;
    }
    /** Ticks between two items; 0 when stopped. */
    public int interval() { return interval; }
    /** Items a second, as the screen shows it. */
    public String perSecond() { return perSecond; }
    /** Whether items move at all. */
    public boolean moves() { return interval > 0; }
    public TransferSpeed slower() { return this == STOPPED ? this : values()[ordinal() - 1]; }
    public TransferSpeed faster() { return this == SIMPLE_MAX ? this : values()[ordinal() + 1]; }
    public static TransferSpeed byOrdinal(int ordinal) {
        return ordinal >= 0 && ordinal < values().length ? values()[ordinal] : SIMPLE_MAX;
    }
}
