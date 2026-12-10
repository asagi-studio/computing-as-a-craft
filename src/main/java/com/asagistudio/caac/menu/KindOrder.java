package com.asagistudio.caac.menu;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Which kinds a storage screen shows, and in what order: those whose name holds what is typed in the search, any case,
 * most first (ties by name) or by name.
 */
public final class KindOrder {
    private KindOrder() {}

    /** The indices of the kinds named {@code names}, holding {@code amounts}, that the screen shows, in order. */
    public static List<Integer> shown(List<String> names, List<Long> amounts, String search, boolean byName) {
        var query = search.strip().toLowerCase(Locale.ROOT);
        var shown = new ArrayList<Integer>();
        for (int kind = 0; kind < names.size(); kind++)
            if (query.isEmpty() || names.get(kind).toLowerCase(Locale.ROOT).contains(query)) shown.add(kind);
        Comparator<Integer> byNames = Comparator.comparing(kind -> names.get(kind).toLowerCase(Locale.ROOT));
        shown.sort(byName ? byNames : Comparator.<Integer>comparingLong(amounts::get).reversed().thenComparing(byNames));
        return shown;
    }
}
