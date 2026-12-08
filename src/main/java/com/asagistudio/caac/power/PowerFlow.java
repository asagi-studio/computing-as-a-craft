package com.asagistudio.caac.power;

/**
 * How one tick of power is shared between routers and Simple Batteries. A generator gives to its routers first and
 * charges its batteries with the rest; a router draws on the batteries on its LAN only for what its generators and
 * pipes left short. Batteries never charge each other. Never reads the world.
 */
public final class PowerFlow {
    private PowerFlow() {}

    /** What a generator hands out in one tick: to each router, and to each battery. */
    public record Hand(int[] routers, int[] batteries) {
        public int routerTotal() { return sum(routers); }
        public int batteryTotal() { return sum(batteries); }
    }

    /**
     * Shares {@code available} among routers with {@code routerRoom} first, equally, and what they have no room for
     * among batteries with {@code batteryRoom}, equally.
     */
    public static Hand hand(int available, int[] routerRoom, int[] batteryRoom) {
        int[] routers = PowerSplit.split(available, routerRoom);
        int[] batteries = PowerSplit.split(available - sum(routers), batteryRoom);
        return new Hand(routers, batteries);
    }

    /**
     * What each battery gives a router whose own battery still has {@code shortfall} of room after what its generators
     * and pipes delivered: the shortfall, shared equally among the batteries by what each can give, and nothing more.
     */
    public static int[] discharge(int shortfall, int[] available) { return PowerSplit.split(shortfall, available); }

    static int sum(int[] values) {
        int total = 0;
        for (int value : values) total += value;
        return total;
    }
}
