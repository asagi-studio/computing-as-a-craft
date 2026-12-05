package com.asagistudio.caac.network.transfer;

import java.util.Collection;

/**
 * How a Simple Data Transporter uses its filter. It sends every item, or only the kinds the filter names. With "only
 * the filter" an empty filter sends nothing, so swapping its items while the transporter runs never lets other items
 * through.
 */
public enum FilterMode {
    /** Sends every item; the filter slots are not used (their items are kept). */
    ALL,
    /** Sends only the kinds the filter names; nothing while it is empty. */
    LISTED;

    public FilterMode toggled() { return this == ALL ? LISTED : ALL; }

    public static FilterMode byOrdinal(int ordinal) { return ordinal == LISTED.ordinal() ? LISTED : ALL; }

    /** What a card saved before modes existed means: its filter, if it had one, otherwise everything. */
    public static FilterMode fromOldFilter(boolean filterEmpty) { return filterEmpty ? ALL : LISTED; }
}
