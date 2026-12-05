package com.asagistudio.caac.power;

/**
 * Shares one tick of a generator's output among the routers on its cables. Everyone gets an equal share; what a
 * router has no room for goes to the others, so nothing is held back while someone can still take it. A leftover
 * that does not divide evenly goes to the first ones. Never reads the world.
 */
public final class PowerSplit {
    private PowerSplit() {}

    /** How much of {@code available} each receiver gets, given how much {@code room} each has. */
    public static int[] split(int available, int[] room) {
        int[] given = new int[room.length];
        int left = Math.max(0, available);
        while (left > 0) {
            int open = 0;
            for (int i = 0; i < room.length; i++) if (given[i] < room[i]) open++;
            if (open == 0) break;
            int share = left / open, extra = left % open;
            int handed = 0;
            for (int i = 0; i < room.length; i++) {
                if (given[i] >= room[i]) continue;
                int want = share + (extra > 0 ? 1 : 0);
                if (want == 0) break;
                if (extra > 0) extra--;
                int take = Math.min(want, room[i] - given[i]);
                given[i] += take;
                handed += take;
            }
            left -= handed;
            if (handed == 0) break;
        }
        return given;
    }

    /** The equal share each of {@code receivers} is offered: what the routers' screens count as their supply. */
    public static int offered(int available, int receivers, int index) {
        if (receivers <= 0) return 0;
        return available / receivers + (index < available % receivers ? 1 : 0);
    }
}
