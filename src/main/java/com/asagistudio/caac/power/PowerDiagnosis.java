package com.asagistudio.caac.power;

import com.asagistudio.caac.network.diagnostics.LanReport;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * The power problems the network tester finds on one LAN, from what was read off its routers and generators.
 * Never reads the world.
 */
public final class PowerDiagnosis {
    private PowerDiagnosis() {}

    /** A router on the LAN, named by its address on this LAN or, without one, its position. */
    public record RouterReading(String label, boolean running, int supply, int use, int stored, int capacity) {
        public int percent() { return (int)(stored * 100L / capacity); }
    }
    /**
     * A generator on the LAN. {@code outOfFuel}: nothing burns and nothing waits in its slot. {@code sharedSubnet}:
     * the subnet both of its sides are on, when they are, so it cannot tell which LAN its address belongs to.
     */
    public record GeneratorReading(String label, boolean outOfFuel, Optional<String> sharedSubnet) {}

    /** Problem codes that are warnings about power rather than mistakes in the configuration. */
    public static final List<String> CODES = List.of("no_router", "router_stopped", "router_low_power",
            "generator_no_fuel", "generator_same_subnet");

    /**
     * What several batteries hold together, in whole percent of what they could, rounded down; 0 for none. Counted from
     * the energy, not from each battery's rounded percent, so 39,600 and 43,600 FE of 400,000 each make 10 %, not 9.
     */
    public static int chargePercent(long stored, long capacity) { return capacity <= 0 ? 0 : (int)(stored * 100 / capacity); }
    /** The average of several batteries' charges in percent, rounded down; 0 for none. */
    public static int averagePercent(int[] percents) {
        if (percents.length == 0) return 0;
        long sum = 0;
        for (int percent : percents) sum += percent;
        return (int)(sum / percents.length);
    }

    /**
     * {@code consumers} counts the devices on the LAN that need power (PCs and terminals): without a router there,
     * they have none. A router that is stopped, or that takes in less than it uses and is not full, is reported with
     * its battery.
     */
    public static List<LanReport.Problem> problems(int consumers, List<RouterReading> routers, List<GeneratorReading> generators) {
        var problems = new ArrayList<LanReport.Problem>();
        if (routers.isEmpty() && consumers > 0) problems.add(problem("no_router", consumers));
        for (var router : routers) {
            if (!router.running()) problems.add(problem("router_stopped", router.label(), router.percent()));
            else if (router.supply() < router.use() && router.stored() < router.capacity())
                problems.add(problem("router_low_power", router.label(), router.percent()));
        }
        for (var generator : generators) {
            if (generator.outOfFuel()) problems.add(problem("generator_no_fuel", generator.label()));
            generator.sharedSubnet().ifPresent(subnet -> problems.add(problem("generator_same_subnet", generator.label(), subnet)));
        }
        return problems;
    }

    private static LanReport.Problem problem(String code, Object... args) {
        return new LanReport.Problem(code, Arrays.stream(args).map(String::valueOf).toList());
    }
}
