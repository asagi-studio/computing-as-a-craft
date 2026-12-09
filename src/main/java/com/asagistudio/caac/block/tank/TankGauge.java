package com.asagistudio.caac.block.tank;

/** How full a liquid tank looks: the liquid's height behind the glass, and the bar on the item. */
public final class TankGauge {
    private TankGauge() {}

    /** The inside of the tank, in blocks: the liquid sits on the floor and reaches the ceiling when full. */
    public static final float FLOOR = 1F / 16, CEILING = 15F / 16;
    /**
     * The glass window in each side, in blocks: the frame hides the rest. The level is drawn across the window, so a
     * bucket already shows above its bottom edge and a full tank fills it.
     */
    public static final float WINDOW_BOTTOM = 4F / 16, WINDOW_TOP = 12F / 16;
    /** The least the liquid shows in the window, so that a drop in the tank is still seen. */
    public static final float THINNEST = 1F / 16;

    /** Where the liquid's top is, in blocks from the tank's bottom; the floor for an empty tank. */
    public static float top(int amount, int capacity) {
        if (amount <= 0 || capacity <= 0) return FLOOR;
        if (amount >= capacity) return CEILING;
        float fill = (float) amount / capacity;
        return WINDOW_BOTTOM + THINNEST + fill * (WINDOW_TOP - WINDOW_BOTTOM - THINNEST);
    }

    /** The item's bar, {@code width} pixels at full: at least one pixel while it holds any liquid. */
    public static int bar(int amount, int capacity, int width) {
        if (amount <= 0 || capacity <= 0) return 0;
        return Math.max(1, Math.min(width, Math.round((float) width * amount / capacity)));
    }
}
