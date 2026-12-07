package com.asagistudio.caac.client.screen;

import com.asagistudio.caac.menu.ConsumerMenu;
import com.asagistudio.caac.menu.SlotLayout;
import com.asagistudio.caac.menu.TransporterMenu;
import com.asagistudio.caac.network.transfer.TransferSettings;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.Test;
import static org.junit.Assert.assertTrue;

/**
 * Checks that the words on the device and application screens fit where they are drawn, in English and Japanese, and
 * that the parts of each screen do not overlap. The game's font is not available here, so widths are estimated a little
 * wider than it draws them: its ASCII widths, and 9 pixels for any other character (a full-width Japanese glyph).
 */
public final class ScreenTextTest {
    private static final List<String> LANGS = List.of("en_us", "ja_jp");

    /** The width the game's default font gives {@code text}, rounded up for characters outside ASCII. */
    static int width(String text) {
        int width = 0;
        for (int i = 0; i < text.length(); i++) width += advance(text.charAt(i));
        return width;
    }
    private static int advance(char c) {
        if (c > 126) return 9;
        return switch (c) {
            case ' ', 'I', 't', '(', ')', '[', ']', '{', '}', '*', '"' -> 4;
            case '!', '\'', ',', '.', ':', ';', 'i', '|' -> 2;
            case 'l', '`' -> 3;
            case 'f', 'k', '<', '>' -> 5;
            case '@', '~' -> 7;
            default -> 6;
        };
    }
    /** How many lines {@code text} takes wrapped to {@code width}: at spaces, or anywhere in a word that is too long. */
    static int lines(String text, int width) {
        int lines = 1, line = 0;
        for (var word : text.split("(?<= )")) {
            int w = width(word);
            if (line + width(word.strip()) <= width) { line += w; continue; }
            if (line > 0) { lines++; line = 0; }
            for (int i = 0; i < word.length(); i++) {
                int a = advance(word.charAt(i));
                if (line + a > width && line > 0) { lines++; line = 0; }
                line += a;
            }
        }
        return lines;
    }

    private static Map<String, String> lang(String name) {
        try {
            var json = Files.readString(Path.of("src/main/resources/assets/caac/lang/" + name + ".json"), StandardCharsets.UTF_8);
            var map = new TreeMap<String, String>();
            JsonParser.parseString(json).getAsJsonObject().entrySet().forEach(e -> map.put(e.getKey(), e.getValue().getAsString()));
            return map;
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }
    private static void fits(String lang, String key, String text, int room) {
        assertTrue(lang + " " + key + " \"" + text + "\" is " + width(text) + " wide, room " + room, width(text) <= room);
    }
    /** The longest application name, filled into status lines that name one. */
    private static String longestService(Map<String, String> words) {
        String longest = words.get("caac.transfer.destination");
        for (var e : words.entrySet())
            if ((e.getKey().startsWith("caac.service.") || e.getKey().equals("caac.transfer.device")) && width(e.getValue()) > width(longest))
                longest = e.getValue();
        return longest;
    }

    @Test
    public void everyIpv4FieldHoldsTheLongestAddress() {
        // An edit box draws its text 4 pixels inside each side.
        fits("-", "ip", "255.255.255.255", CaacGui.IP_W - 8);
        fits("-", "port", "999", CaacGui.PORT_W - 8);
        fits("-", "prefix", "30", RoutesScreen.PREFIX_W - 8);
    }

    @Test
    public void fieldHintsAndHeadingsFit() {
        for (var name : LANGS) {
            var words = lang(name);
            for (var key : List.of("caac.ip", "caac.target_ip", "caac.gateway_ip", "caac.face_ip"))
                fits(name, key, words.get(key), CaacGui.IP_W - 8);
            fits(name, "caac.port_hint", words.get("caac.port_hint"), Math.min(CaacGui.PORT_W, ConsumerScreen.ROUTE_PORT_W) - 8);
            // The route table's entry: each heading over its own field, the hint beside the prefix.
            fits(name, "caac.routes.destination", words.get("caac.routes.destination"), RoutesScreen.PREFIX_X - RoutesScreen.DEST_X - 4);
            fits(name, "caac.routes.prefix", words.get("caac.routes.prefix"), RoutesScreen.HINT_X - RoutesScreen.PREFIX_X + 8);
            fits(name, "caac.routes.next_hop", words.get("caac.routes.next_hop"), CaacGui.IP_W);
            int hint = lines(words.get("caac.routes.hint"), CaacGui.RIGHT - RoutesScreen.HINT_X);
            assertTrue(name + " route hint takes " + hint + " lines", hint <= 2);
            // The router's prefix heading over its field and the "−" "+" after it.
            fits(name, "caac.prefix_length", words.get("caac.prefix_length"), CaacGui.RIGHT - DeviceScreen.PREFIX_X);
        }
    }

    @Test
    public void buttonLabelsFit() {
        for (var name : LANGS) {
            var words = lang(name);
            // A button keeps 2 pixels each side; one more is kept for rounding.
            fits(name, "caac.set", words.get("caac.set"), Math.min(CaacGui.SET_W, ConsumerScreen.ROUTE_SET_W) - 6);
            fits(name, "caac.auto", words.get("caac.auto"), CaacGui.AUTO_W - 6);
            fits(name, "caac.connect", words.get("caac.connect"), CaacGui.ROW_SET_W - 6);
            fits(name, "caac.ping", words.get("caac.ping"), CaacGui.ROW_SET_W - 6);
            fits(name, "caac.clear", words.get("caac.clear"), 42 - 6);
            fits(name, "caac.routes.add", words.get("caac.routes.add"), 50 - 6);
            fits(name, "caac.routes.remove", words.get("caac.routes.remove"), 60 - 6);
            fits(name, "caac.routes", words.get("caac.routes"), 96 - 6);
            for (var mode : List.of("caac.transporter.mode.all", "caac.transporter.mode.listed"))
                fits(name, mode, words.get(mode), TransporterScreen.MODE_W - 6);
        }
    }

    @Test
    public void applicationNamesAndStatesFitTheirRows() {
        for (var name : LANGS) {
            var words = lang(name);
            String service = longestService(words);
            // A PC's card rows: "Port n", and the application under it.
            fits(name, "card application", service, CaacGui.RIGHT - (SlotLayout.CARD_X + 21));
            // Labels with the application right-aligned after them.
            fits(name, "caac.transporter.from", words.get("caac.transporter.from"), 70 - 11 - 4);
            fits(name, "caac.transporter.to", words.get("caac.transporter.to"), 70 - 11 - 4);
            fits(name, "transporter application", service, CaacGui.RIGHT - 70);
            fits(name, "caac.consumer.read_from", words.get("caac.consumer.read_from"), 80 - 11 - 4);
            fits(name, "caac.transfer.send_to", words.get("caac.transfer.send_to"), 80 - 11 - 4);
            // A consumer route's state, right-aligned after its Set button.
            for (var word : List.of("sent", "full", "idle", "wait"))
                fits(name, "caac.consumer.route." + word, words.get("caac.consumer.route." + word),
                        CaacGui.RIGHT - (ConsumerScreen.ROUTE_SET_X + ConsumerScreen.ROUTE_SET_W) - 2);
            // The speed row: label, "−", the rate centred at 112, "+", and the most there is.
            fits(name, "caac.transporter.speed", words.get("caac.transporter.speed"), 60 - 11 - 4);
            fits(name, "caac.transporter.rate", words.get("caac.transporter.rate").replace("%s", "2.5"), 146 - 78 - 4);
            fits(name, "caac.transporter.max", words.get("caac.transporter.max").replace("%s", "2.5"), CaacGui.RIGHT - 164 - 4);
        }
    }

    @Test
    public void statusLinesFitTwoLines() {
        for (var name : LANGS) {
            var words = lang(name);
            String service = longestService(words);
            var tooLong = new ArrayList<String>();
            for (var e : words.entrySet()) {
                if (!e.getKey().startsWith("caac.transfer.status.")) continue;
                var text = e.getValue().replace("%s", service);
                // The importer's and consumer's status: a lamp and up to two lines across the panel.
                if (lines(text, CaacGui.W - 16 - 9) > 2) tooLong.add(e.getKey());
            }
            assertTrue(name + " statuses longer than two lines: " + tooLong, tooLong.isEmpty());
        }
    }

    @Test
    public void namesAndWhatTheyStandForFit() {
        for (var name : LANGS) {
            var words = lang(name);
            fits(name, "caac.target_hint", words.get("caac.target_hint"), CaacGui.IP_W - 8);
            // Under the importer's field (and as a terminal's chat line): what kiln1.local stands for, or why not.
            for (var e : words.entrySet()) {
                if (!e.getKey().startsWith("caac.name.") || e.getKey().startsWith("caac.name.problem.")) continue;
                var text = e.getValue().replaceFirst("%s", "kiln1.local").replace("%s", "192.168.20.254");
                if (e.getKey().equals("caac.name.dns_unavailable") || e.getKey().equals("caac.name.full")) continue;
                fits(name, e.getKey(), text, CaacGui.RIGHT - 11);
            }
            // The DHCP screen's naming well: the heading, the hint or a refusal on the note line, and the buttons.
            fits(name, "caac.dhcp.name_of", words.get("caac.dhcp.name_of").replace("%s", "192.168.200.254"), CaacGui.RIGHT - DhcpScreen.NAME_X);
            fits(name, "caac.dhcp.pick", words.get("caac.dhcp.pick"), CaacGui.RIGHT - DhcpScreen.NAME_X);
            fits(name, "caac.name.hint", words.get("caac.name.hint").replace("%s", "15"), CaacGui.RIGHT - DhcpScreen.NAME_X);
            for (var e : words.entrySet())
                if (e.getKey().startsWith("caac.name.problem.")) fits(name, e.getKey(), e.getValue(), CaacGui.RIGHT - DhcpScreen.NAME_X);
            fits(name, "caac.name.taken", words.get("caac.name.taken").replaceFirst("%s", "kiln2.local").replace("%s", "192.168.20.254"),
                    CaacGui.RIGHT - DhcpScreen.NAME_X);
            fits(name, "caac.set", words.get("caac.set"), DhcpScreen.NAME_BUTTON_W - 6);
            fits(name, "caac.clear", words.get("caac.clear"), DhcpScreen.NAME_BUTTON_W - 6);
            // A row of the DHCP list: a short name stays whole beside the status; a longer one is cut before it.
            for (var status : List.of("caac.dhcp.in_use", "caac.dhcp.self"))
                fits(name, status + " with kiln1.local", "kiln1.local", DHCP_LIST_RIGHT - width(words.get(status)) - 4 - DhcpScopeList.NAME_X);
        }
    }
    /** Where a DHCP row's text ends: before the scroll bar (6 wide) and 4 pixels of space. */
    private static final int DHCP_LIST_RIGHT = CaacGui.W - 16 - 6 - 4;

    @Test
    public void loadBalancerRowsFit() {
        int countRoom = LoadBalancerScreen.RIGHT - LoadBalancerScreen.COUNT_LEFT;
        for (var name : LANGS) {
            var words = lang(name);
            // A button keeps 2 pixels each side; one more is kept for rounding.
            fits(name, "caac.set", words.get("caac.set"), LoadBalancerScreen.SET_W - 6);
            fits(name, "caac.balancer.configure", words.get("caac.balancer.configure"), LoadBalancerScreen.CONFIGURE_W - 6);
            // The column headings over the fields, and the heading with "even, in turn" on its right.
            fits(name, "caac.balancer.address", words.get("caac.balancer.address"), LoadBalancerScreen.PORT_X - LoadBalancerScreen.FIELD_X - 4);
            fits(name, "caac.balancer.port", words.get("caac.balancer.port"), LoadBalancerScreen.SET_X - LoadBalancerScreen.PORT_X);
            fits(name, "caac.balancer.destinations", words.get("caac.balancer.destinations") + "  " + words.get("caac.balancer.even"),
                    LoadBalancerScreen.RIGHT - 11);
            // The right column: "Sent", a count, or why the row is passed over.
            fits(name, "caac.balancer.sent", words.get("caac.balancer.sent"), countRoom);
            fits(name, "count", "2147483647", countRoom);
            for (var reason : LoadBalancerScreen.REASONS)
                fits(name, "caac.balancer.reason." + reason, words.get("caac.balancer.reason." + reason), countRoom);
            // The state under the rows: one line beside its lamp.
            for (var key : List.of("caac.balancer.sending", "caac.balancer.all_refused", "caac.transfer.status.no_target"))
                fits(name, key, words.get(key).replace("%1$s", "8").replace("%2$s", "8"), LoadBalancerScreen.W - 16 - 9);
        }
        // Every status a row can show has a word.
        for (var status : com.asagistudio.caac.network.transfer.TransferStatus.values())
            assertTrue(status.name(), LoadBalancerScreen.REASONS.contains(LoadBalancerScreen.reasonKey(status)));
        // Lamp, fields, Set, Configure and the count stand in a row without touching, inside the well.
        assertTrue(LoadBalancerScreen.LAMP_X + 5 < LoadBalancerScreen.FIELD_X);
        assertTrue(LoadBalancerScreen.FIELD_X + CaacGui.IP_W < LoadBalancerScreen.PORT_X);
        assertTrue(LoadBalancerScreen.PORT_X + CaacGui.PORT_W < LoadBalancerScreen.SET_X);
        assertTrue(LoadBalancerScreen.SET_X + LoadBalancerScreen.SET_W < LoadBalancerScreen.CONFIGURE_X);
        assertTrue(LoadBalancerScreen.CONFIGURE_X + LoadBalancerScreen.CONFIGURE_W < LoadBalancerScreen.COUNT_LEFT);
        assertTrue(LoadBalancerScreen.ROWS_Y + LoadBalancerScreen.ROW_STEP * (com.asagistudio.caac.menu.LoadBalancerMenu.ROWS - 1) + 16
                < LoadBalancerScreen.WELL_BOTTOM);
        assertTrue(LoadBalancerScreen.WELL_BOTTOM < LoadBalancerScreen.STATUS_Y && LoadBalancerScreen.STATUS_Y + 9 < LoadBalancerScreen.HEIGHT - 3);
        assertTrue(LoadBalancerScreen.HEIGHT <= 256);
    }

    @Test
    public void partsOfEachScreenDoNotOverlap() {
        // The DHCP screen: the list above the naming well, the name field, ".local", Set and Clear on one row.
        assertTrue(DhcpScreen.LIST_BOTTOM < DhcpScreen.WELL_TOP && DhcpScreen.WELL_BOTTOM < DhcpScreen.HEIGHT - 3);
        assertTrue(DhcpScreen.NAME_X + CaacGui.IP_W < DhcpScreen.SUFFIX_X);
        assertTrue(DhcpScreen.SUFFIX_X + width(".local") < DhcpScreen.SET_X);
        assertTrue(DhcpScreen.SET_X + DhcpScreen.NAME_BUTTON_W < DhcpScreen.CLEAR_X);
        assertTrue(DhcpScreen.CLEAR_X + DhcpScreen.NAME_BUTTON_W == CaacGui.RIGHT);
        assertTrue(DhcpScreen.NOTE_Y + 9 <= DhcpScreen.WELL_BOTTOM);
        assertTrue(DhcpScopeList.IP_X + width("192.168.20.254") < DhcpScopeList.NAME_X);
        // A host's address row: the field, Set, Auto IP, inside the panel.
        assertTrue(CaacGui.IP_X + CaacGui.IP_W < CaacGui.SET_X);
        assertTrue(CaacGui.SET_X + CaacGui.SET_W < CaacGui.AUTO_X);
        assertTrue(CaacGui.AUTO_X + CaacGui.AUTO_W <= CaacGui.TITLE_RIGHT);
        // "IP : port" rows: the port field ends before the Set button on the right.
        assertTrue(DeviceScreen.TARGET_PORT_X + CaacGui.PORT_W < CaacGui.ROW_SET_X);
        assertTrue(CaacGui.ROW_SET_X + CaacGui.ROW_SET_W == CaacGui.RIGHT);
        assertTrue(ConsumerScreen.ROUTE_X + CaacGui.IP_W + CaacGui.PORT_GAP + ConsumerScreen.ROUTE_PORT_W < ConsumerScreen.ROUTE_SET_X);
        // A router's address, "/", prefix, "−" "+", then Set and Clear on the next row ending at the right edge.
        assertTrue(11 + CaacGui.IP_W < DeviceScreen.SLASH_X && DeviceScreen.SLASH_X + 4 < DeviceScreen.PREFIX_X);
        assertTrue(DeviceScreen.PREFIX_X + 54 + 21 <= CaacGui.RIGHT);
        assertTrue(DeviceScreen.CLEAR_X + 42 == CaacGui.RIGHT);
        // The route table's entry.
        assertTrue(RoutesScreen.DEST_X + CaacGui.IP_W + 8 <= RoutesScreen.PREFIX_X);
        assertTrue(RoutesScreen.PREFIX_X + RoutesScreen.PREFIX_W < RoutesScreen.HINT_X);
        // Cards stand in rows inside their well, above the inventory's label.
        for (int port = 1; port < 3; port++) assertTrue(SlotLayout.cardY(3, port) - SlotLayout.cardY(3, port - 1) >= 18 + 2);
        assertTrue(SlotLayout.cardY(3, 2) + 18 <= 152 && 152 < SlotLayout.inventoryY(3, 0) - 12);
        assertTrue(SlotLayout.cardY(1, 0) + 18 <= 106 && 106 < SlotLayout.inventoryY(1, 0) - 12);
        // The inventory and the exporter's buffer are centred on the panel.
        assertTrue(SlotLayout.INVENTORY_X - 1 == (CaacGui.W - 9 * 18) / 2);
        assertTrue(com.asagistudio.caac.menu.DeviceMenu.BUFFER_X - 1 == (CaacGui.W - TransferSettings.BUFFER_SLOTS * 18) / 2);
        // The transporter's filter stays inside its well.
        assertTrue(12 + (TransferSettings.FILTER_SLOTS - 1) * TransporterMenu.FILTER_STEP + 17 <= CaacGui.RIGHT);
        // The screens with the player's inventory stay within what a 1080p window shows at the largest GUI scale.
        for (int height : new int[] {TransporterMenu.INVENTORY_Y + 80, ConsumerMenu.INVENTORY_Y + 80, 256})
            assertTrue("height " + height, height <= 256);
    }
}
