package com.asagistudio.caac.network.transfer;

/** Lets one item go every {@code interval} ticks. The first item goes as soon as the pacer is asked. */
public final class Pacer {
    private int waited = Integer.MAX_VALUE / 2;

    /** Counts one tick; answers whether an item may go now. */
    public boolean tick(int interval) {
        if (++waited < interval) return false;
        waited = 0;
        return true;
    }
}
