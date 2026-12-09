package com.asagistudio.caac.block.tank;

/** How full a liquid tank looks: the liquid's height behind the glass, and the bar on the item. */
public final class TankGauge {
    private TankGauge() {}

    /** The inside of the tank, in sixteenths of a block: the liquid sits from the floor to at most the ceiling. */
    public static final float FLOOR = 1F / 16, CEILING = 15F / 16;
    /** The thinnest the liquid is drawn, so that a drop in the tank still shows. */
    public static final float THINNEST = 1F / 16;

    /** Where the liquid's top is, in blocks from the tank's bottom; the floor for an empty tank. */
    public static float top(int amount, int capacity) {
        if (amount <= 0 || capacity <= 0) return FLOOR;
        float fill = Math.min(1F, (float) amount / capacity);
        return FLOOR + Math.max(THINNEST, fill * (CEILING - FLOOR));
    }

    /** The item's bar, {@code width} pixels at full: at least one pixel while it holds any liquid. */
    public static int bar(int amount, int capacity, int width) {
        if (amount <= 0 || capacity <= 0) return 0;
        return Math.max(1, Math.min(width, Math.round((float) width * amount / capacity)));
    }
}
