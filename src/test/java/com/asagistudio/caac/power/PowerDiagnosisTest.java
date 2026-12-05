package com.asagistudio.caac.power;

import com.asagistudio.caac.network.diagnostics.LanReport;
import java.util.List;
import java.util.Optional;
import org.junit.Test;
import static org.junit.Assert.*;

public final class PowerDiagnosisTest {
    private static PowerDiagnosis.RouterReading router(boolean running, int supply, int use, int stored) {
        return new PowerDiagnosis.RouterReading("192.168.20.1", running, supply, use, stored, 20_000);
    }
    private static List<String> codes(List<LanReport.Problem> problems) { return problems.stream().map(LanReport.Problem::code).toList(); }

    @Test
    public void aHealthyLanHasNoPowerProblems() {
        assertEquals(List.of(), PowerDiagnosis.problems(2, List.of(router(true, 20, 7, 17_000)), List.of()));
        assertEquals("a full battery is not short yet", List.of(), PowerDiagnosis.problems(2, List.of(router(true, 0, 7, 20_000)), List.of()));
        assertEquals("no devices, no router needed", List.of(), PowerDiagnosis.problems(0, List.of(), List.of()));
    }

    @Test
    public void devicesWithoutARouterHaveNoPower() {
        var problems = PowerDiagnosis.problems(3, List.of(), List.of());
        assertEquals(List.of("no_router"), codes(problems));
        assertEquals(List.of("3"), problems.getFirst().args());
    }

    @Test
    public void namesTheRouterThatIsShortOrStopped() {
        var short_ = PowerDiagnosis.problems(2, List.of(router(true, 0, 7, 8_400)), List.of());
        assertEquals(List.of("router_low_power"), codes(short_));
        assertEquals(List.of("192.168.20.1", "42"), short_.getFirst().args());
        var stopped = PowerDiagnosis.problems(2, List.of(router(false, 4, 7, 200)), List.of());
        assertEquals(List.of("router_stopped"), codes(stopped));
        assertEquals(List.of("192.168.20.1", "1"), stopped.getFirst().args());
    }

    /**
     * One generator's 20 FE/t shared by two routers, the first with room for only 2: the second receives 18, which
     * covers its 14, so it is not short although an equal share (10) would not.
     */
    @Test
    public void judgesARouterByWhatItReceived() {
        int[] given = PowerSplit.split(20, new int[]{2, 15_000});
        assertArrayEquals(new int[]{2, 18}, given);
        assertEquals(List.of(), PowerDiagnosis.problems(3, List.of(router(true, given[1], 14, 5_000)), List.of()));
        assertEquals("the equal share alone would have been short", List.of("router_low_power"),
                codes(PowerDiagnosis.problems(3, List.of(router(true, 10, 14, 5_000)), List.of())));
    }

    @Test
    public void reportsGenerators() {
        var problems = PowerDiagnosis.problems(1, List.of(router(true, 20, 7, 17_000)), List.of(
                new PowerDiagnosis.GeneratorReading("192.168.20.5", true, Optional.empty()),
                new PowerDiagnosis.GeneratorReading("3, 64, 5", false, Optional.of("192.168.20.0/24"))));
        assertEquals(List.of("generator_no_fuel", "generator_same_subnet"), codes(problems));
        assertEquals(List.of("3, 64, 5", "192.168.20.0/24"), problems.get(1).args());
        assertTrue(PowerDiagnosis.CODES.containsAll(codes(problems)));
    }
}
