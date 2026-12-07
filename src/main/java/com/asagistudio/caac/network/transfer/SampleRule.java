package com.asagistudio.caac.network.transfer;

/**
 * What a click on a filter slot (or a consumer's route slot) shows. With an empty hand the slot is cleared. A
 * container that holds liquid (a bucket of water, another mod's tank) names its liquid; with Shift it names the
 * container itself, as an item. Anything else names itself. Items and liquids share the same slots.
 */
public final class SampleRule {
    public enum Sample { CLEAR, ITEM, LIQUID }

    private SampleRule() {}

    public static Sample choose(boolean emptyHand, boolean holdsLiquid, boolean shift) {
        if (emptyHand) return Sample.CLEAR;
        return holdsLiquid && !shift ? Sample.LIQUID : Sample.ITEM;
    }
}
