package com.asagistudio.caac.client;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.Test;

/**
 * Every block state, item and model points at models and textures that exist, the boxes show their front by the way
 * they face, and the thin blocks are drawn flat in the hand.
 */
public class BlockArtAssetsTest {
    private static final Path ASSETS = assets();
    private static final List<String> BOXES = List.of("pc", "high_spec_pc", "simple_router", "basic_router", "simple_generator",
            "simple_press", "simple_crusher", "simple_crystallizer", "simple_exposure_machine");
    private static final List<String> THIN = List.of("lan_cable", "fiber_cable", "terminal_interface", "simple_item_importer",
            "simple_item_exporter", "simple_liquid_importer", "simple_liquid_exporter");

    private static Path assets() {
        try {
            var url = BlockArtAssetsTest.class.getClassLoader().getResource("assets/caac/blockstates/pc.json");
            return Path.of(url.toURI()).getParent().getParent();
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    private static JsonObject read(Path file) {
        try {
            return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static List<Path> json(String dir) throws IOException {
        try (Stream<Path> files = Files.walk(ASSETS.resolve(dir))) {
            return files.filter(f -> f.toString().endsWith(".json")).toList();
        }
    }

    /** caac:block/pc → assets/caac/<kind>/block/pc<suffix>; null for another namespace. */
    private static Path file(String id, String kind, String suffix) {
        String namespace = id.contains(":") ? id.substring(0, id.indexOf(':')) : "minecraft";
        if (!namespace.equals("caac")) return null;
        return ASSETS.resolve(kind).resolve(id.substring(id.indexOf(':') + 1) + suffix);
    }

    /** Every "model" string anywhere under the element. */
    private static void models(JsonElement element, List<String> found) {
        if (element.isJsonArray()) element.getAsJsonArray().forEach(e -> models(e, found));
        if (!element.isJsonObject()) return;
        for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
            var value = entry.getValue();
            if (entry.getKey().equals("model") && value.isJsonPrimitive()) found.add(value.getAsString());
            else models(value, found);
        }
    }

    private static void assertModel(String id, String from) {
        var path = file(id, "models", ".json");
        if (path != null) assertTrue(from + " points at a missing model " + id, Files.exists(path));
    }

    @Test
    public void blockStatesAndItemsPointAtModelsThatExist() throws IOException {
        for (String dir : List.of("blockstates", "items")) {
            for (Path state : json(dir)) {
                var found = new ArrayList<String>();
                models(read(state), found);
                assertFalse(state + " names a model", found.isEmpty());
                for (String id : found) assertModel(id, state.toString());
            }
        }
    }

    @Test
    public void modelsPointAtParentsAndTexturesThatExist() throws IOException {
        for (Path model : json("models")) {
            var json = read(model);
            if (json.has("parent")) assertModel(json.get("parent").getAsString(), model.toString());
            if (!json.has("textures")) continue;
            for (var texture : json.getAsJsonObject("textures").entrySet()) {
                String id = texture.getValue().getAsString();
                if (id.startsWith("#")) continue;
                var png = file(id, "textures", ".png");
                if (png != null) assertTrue(model + " points at a missing texture " + id, Files.exists(png));
            }
        }
    }

    @Test
    public void boxesShowTheirFrontByTheWayTheyFace() {
        var turn = Map.of("north", 0, "east", 90, "south", 180, "west", 270);
        for (String box : BOXES) {
            var variants = read(ASSETS.resolve("blockstates/" + box + ".json")).getAsJsonObject("variants");
            assertEquals(box + ": four ways, on and off", 8, variants.size());
            for (var facing : turn.entrySet()) {
                for (String lit : List.of("false", "true")) {
                    var variant = variants.getAsJsonObject("facing=" + facing.getKey() + ",lit=" + lit);
                    int y = variant.has("y") ? variant.get("y").getAsInt() : 0;
                    assertEquals(box + " facing " + facing.getKey(), (int) facing.getValue(), y);
                    var model = read(file(variant.get("model").getAsString(), "models", ".json"));
                    assertEquals(box + ": the front on one face", "minecraft:block/orientable", model.get("parent").getAsString());
                    var textures = model.getAsJsonObject("textures");
                    assertEquals("caac:block/case", textures.get("side").getAsString());
                    assertEquals("caac:block/case_top", textures.get("top").getAsString());
                }
            }
        }
    }

    /**
     * The Hand Crusher is a workstation, not a CaaC case: a low millstone of stone with wood only in its spindle and
     * crank, as its recipe has a stick and no planks. Each turn of the crank turns the model a quarter.
     */
    /**
     * The hand machines are low stone workstations, not CaaC cases: a cobblestone base, stone on it, and wood only in the
     * parts the renderer moves (the crank, a press's screw, a wire drawer's drum). Placed, they face the player.
     */
    @Test
    public void handMachinesAreStoneWorkstations() {
        Map<String, List<String>> moving = Map.of("hand_crusher", List.of("hand_crusher_crank"),
                "hand_press", List.of("hand_press_crank", "hand_press_head"), "hand_wire_drawer", List.of("hand_wire_drawer_drum"));
        for (var machine : moving.entrySet()) {
            var name = machine.getKey();
            var variants = read(ASSETS.resolve("blockstates/" + name + ".json")).getAsJsonObject("variants");
            assertEquals(name + ": one variant for each way it faces", 4, variants.size());
            var turns = Map.of("north", 0, "east", 90, "south", 180, "west", 270);
            for (var facing : turns.entrySet()) {
                var variant = variants.getAsJsonObject("facing=" + facing.getKey());
                assertEquals("caac:block/" + name, variant.get("model").getAsString());
                assertEquals(name + " " + facing.getKey(), (int) facing.getValue(), variant.has("y") ? variant.get("y").getAsInt() : 0);
            }
            var still = read(ASSETS.resolve("models/block/" + name + ".json"));
            assertFalse("not a case with a front", still.get("parent").getAsString().endsWith("orientable"));
            assertEquals(name + ": the still parts have no wood", List.of(), textures(still, "log"));
            var base = still.getAsJsonArray("elements").get(0).getAsJsonObject();
            assertEquals("[0,0,0]", base.get("from").toString().replace(" ", "").replace(".0", ""));
            assertEquals("[16,4,16]", base.get("to").toString().replace(" ", "").replace(".0", ""));
            assertEquals("minecraft:block/cobblestone", still.getAsJsonObject("textures").get("base").getAsString());
            int elements = still.getAsJsonArray("elements").size();
            for (var part : machine.getValue()) {
                var model = read(ASSETS.resolve("models/block/" + part + ".json"));
                assertFalse(part + " has wood", textures(model, "log").isEmpty());
                elements += model.getAsJsonArray("elements").size();
            }
            // In the hand, the item shows the whole machine: the still parts and the moving ones.
            var item = read(ASSETS.resolve("items/" + name + ".json"));
            assertEquals("caac:item/" + name, item.getAsJsonObject("model").get("model").getAsString());
            assertEquals(name + " item: all its parts", elements, read(ASSETS.resolve("models/item/" + name + ".json")).getAsJsonArray("elements").size());
            for (var model : List.of(still, read(ASSETS.resolve("models/item/" + name + ".json"))))
                for (var texture : model.getAsJsonObject("textures").entrySet()) {
                    assertFalse("no planks: " + texture, texture.getValue().getAsString().contains("planks"));
                    assertFalse("no CaaC case: " + texture, texture.getValue().getAsString().startsWith("caac:block/case"));
                }
        }
        for (int stage = 1; stage <= 3; stage++) assertTrue(Files.exists(ASSETS.resolve("models/block/hand_wire_drawer_coil_" + stage + ".json")));
        // Every part stays inside its block: the cursor reaches a block only through its own space.
        for (var part : List.of("hand_crusher", "hand_crusher_crank", "hand_press", "hand_press_crank", "hand_press_head", "hand_wire_drawer",
                "hand_wire_drawer_drum", "hand_wire_drawer_strand"))
            for (var element : read(ASSETS.resolve("models/block/" + part + ".json")).getAsJsonArray("elements"))
                for (var corner : List.of("from", "to"))
                    for (var value : element.getAsJsonObject().getAsJsonArray(corner))
                        assertTrue(part + " " + element.getAsJsonObject().get(corner) + " inside the block", value.getAsDouble() >= 0 && value.getAsDouble() <= 16);
    }
    /**
     * A wire drawer's drum, its coil and its crank turn about the drum's axis (x 11.5, y 7.5): every corner stays above
     * the cobblestone base (y 4) all the way round, so a thick coil does not cut into it.
     */
    @Test
    public void theTurningDrumClearsTheBase() {
        for (var part : List.of("hand_wire_drawer_drum", "hand_wire_drawer_coil_1", "hand_wire_drawer_coil_2", "hand_wire_drawer_coil_3"))
            for (var element : read(ASSETS.resolve("models/block/" + part + ".json")).getAsJsonArray("elements")) {
                var from = element.getAsJsonObject().getAsJsonArray("from");
                var to = element.getAsJsonObject().getAsJsonArray("to");
                double far = 0;
                for (double x : new double[] {from.get(0).getAsDouble(), to.get(0).getAsDouble()})
                    for (double y : new double[] {from.get(1).getAsDouble(), to.get(1).getAsDouble()})
                        far = Math.max(far, Math.hypot(x - 11.5, y - 7.5));
                // The crank's handle sits outside the base (z below 1), the rest above it.
                boolean overBase = to.get(2).getAsDouble() > 1;
                assertTrue(part + " " + element + " reaches " + far, !overBase || 7.5 - far >= 4);
            }
    }
    /** The textures a model's faces use whose name holds {@code word}. */
    private static List<String> textures(JsonObject model, String word) {
        var found = new ArrayList<String>();
        var textures = model.getAsJsonObject("textures");
        for (var element : model.getAsJsonArray("elements"))
            for (var face : element.getAsJsonObject().getAsJsonObject("faces").entrySet()) {
                String texture = textures.get(face.getValue().getAsJsonObject().get("texture").getAsString().substring(1)).getAsString();
                if (texture.contains(word)) found.add(texture);
            }
        return found;
    }

    /**
     * The Simple Liquid Tank is a block with glass sides: the middle of a side is see-through (the renderer draws the
     * liquid behind it), the frame round it is solid, the top and bottom are the case's. In the hand it is the block.
     */
    @Test
    public void theLiquidTankHasGlassSides() throws IOException {
        var variants = read(ASSETS.resolve("blockstates/simple_liquid_tank.json")).getAsJsonObject("variants");
        assertEquals("caac:block/simple_liquid_tank", variants.getAsJsonObject("").get("model").getAsString());
        var model = read(ASSETS.resolve("models/block/simple_liquid_tank.json"));
        var textures = model.getAsJsonObject("textures");
        assertEquals("caac:block/simple_liquid_tank_side", textures.get("side").getAsString());
        assertEquals("caac:block/case_top", textures.get("end").getAsString());
        // Seen through the glass, the far walls show from inside too: four inner sides, a ceiling and a floor.
        assertEquals(7, model.getAsJsonArray("elements").size());
        var side = javax.imageio.ImageIO.read(ASSETS.resolve("textures/block/simple_liquid_tank_side.png").toFile());
        assertEquals(16, side.getWidth());
        int clear = 0;
        for (int y = 0; y < 16; y++)
            for (int x = 0; x < 16; x++) {
                int alpha = side.getRGB(x, y) >>> 24;
                assertTrue("only clear or solid pixels (a cutout): " + x + "," + y, alpha == 0 || alpha == 255);
                boolean frame = x < 4 || y < 4 || x > 11 || y > 11;
                if (frame) assertEquals("the frame is solid at " + x + "," + y, 255, alpha);
                else if (alpha == 0) clear++;
            }
        assertTrue("most of the glass is clear: " + clear, clear >= 48);
        var item = read(ASSETS.resolve("items/simple_liquid_tank.json"));
        assertEquals("caac:block/simple_liquid_tank", item.getAsJsonObject("model").get("model").getAsString());
        assertFalse("no flat item model is left over", Files.exists(ASSETS.resolve("models/item/simple_liquid_tank.json")));
        // Broken, it keeps its liquid in the item.
        var loot = read(ASSETS.getParent().getParent().resolve("data/caac/loot_table/blocks/simple_liquid_tank.json"));
        var function = loot.getAsJsonArray("pools").get(0).getAsJsonObject().getAsJsonArray("entries").get(0).getAsJsonObject()
                .getAsJsonArray("functions").get(0).getAsJsonObject();
        assertEquals("minecraft:copy_components", function.get("function").getAsString());
        assertEquals("caac:liquid", function.getAsJsonArray("include").get(0).getAsString());
    }

    @Test
    public void thinBlocksAreFlatInTheHand() {
        for (String thin : THIN) {
            var item = read(ASSETS.resolve("items/" + thin + ".json"));
            assertEquals("caac:item/" + thin, item.getAsJsonObject("model").get("model").getAsString());
            var model = read(ASSETS.resolve("models/item/" + thin + ".json"));
            assertEquals("minecraft:item/generated", model.get("parent").getAsString());
            assertEquals("caac:item/" + thin, model.getAsJsonObject("textures").get("layer0").getAsString());
        }
    }
}
