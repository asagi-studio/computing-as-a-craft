package com.asagistudio.caac;

import com.asagistudio.caac.block.router.RouterBlockEntity;

/**
 * Power for tests about something else. Every LAN needs a running router; a full battery runs one for longer than
 * any such test lasts, without a generator on its cables. The power tests themselves use generators.
 */
public final class TestPower {
    private TestPower() {}

    public static void charge(RouterBlockEntity... routers) {
        for (var router : routers) router.battery().load(router.battery().capacity(), true);
    }
    /** Keeps the routers full for a long test whose machines would drain a battery: charged again each tick. */
    public static void keepCharged(net.minecraft.gametest.framework.GameTestHelper test, RouterBlockEntity... routers) {
        charge(routers);
        test.onEachTick(() -> charge(routers));
    }
}
