package com.asagistudio.caac.client.screen;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import com.asagistudio.caac.network.diagnostics.DeviceReport;
import com.asagistudio.caac.network.diagnostics.LanReport;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.Test;

/** The rows of a device's page in the network tester: a battery's or a generator's are named by the side they leave on. */
public class DiagnosticsHeadingTest {
    private static DeviceReport report(LanReport.NodePower.Source source, Direction... sides) {
        var faces = new java.util.ArrayList<DeviceReport.Face>();
        for (var side : sides) faces.add(new DeviceReport.Face(side, Optional.empty(), -1));
        var power = source == null ? Optional.<LanReport.NodePower>empty()
                : Optional.of(new LanReport.NodePower(source, true, 0, 0, 50, 0));
        return new DeviceReport("block.caac.x", BlockPos.ZERO, false, faces, List.of(), List.of(), power);
    }
    private static TranslatableContents contents(Component text) { return (TranslatableContents) text.getContents(); }
    private static String side(Component heading) {
        return contents((Component) contents(heading).getArgs()[0]).getKey();
    }

    @Test
    public void aBatteryNamesEachSideWithoutAnIp() {
        var battery = report(LanReport.NodePower.Source.BATTERY, Direction.EAST, Direction.WEST);
        assertTrue(battery.bySide());
        var east = DiagnosticsScreen.heading(battery, battery.faces().get(0));
        var west = DiagnosticsScreen.heading(battery, battery.faces().get(1));
        assertEquals("caac.diag.side_only", contents(east).getKey());
        assertEquals("caac.diag.side.east", side(east));
        assertEquals("caac.diag.side.west", side(west));
        assertNotEquals("east and west can be told apart", side(east), side(west));
    }

    @Test
    public void aGeneratorNamesTheSideAndItsIp() {
        var generator = report(LanReport.NodePower.Source.GENERATOR, Direction.NORTH);
        var north = DiagnosticsScreen.heading(generator, generator.faces().get(0));
        assertEquals("caac.diag.face", contents(north).getKey());
        assertEquals("caac.diag.side.north", side(north));
    }

    @Test
    public void routersAndOtherDevicesKeepTheirNics() {
        assertFalse(report(LanReport.NodePower.Source.ROUTER, Direction.DOWN).bySide());
        assertFalse(report(null, Direction.DOWN).bySide());
        var pc = report(null, Direction.DOWN);
        assertEquals("caac.diag.nic", contents(DiagnosticsScreen.heading(pc, pc.faces().get(0))).getKey());
    }

    @Test
    public void everySideHasAName() {
        // The language files name every side, in both languages.
        for (var side : Direction.values()) {
            for (var lang : List.of("en_us", "ja_jp")) {
                var json = ScreenTextTest.lang(lang);
                assertTrue(lang + " names " + side, json.containsKey("caac.diag.side." + side.getSerializedName()));
            }
        }
        assertTrue(ScreenTextTest.lang("ja_jp").containsKey("caac.diag.side_only"));
        assertTrue(ScreenTextTest.lang("en_us").containsKey("caac.diag.side_only"));
    }

}
