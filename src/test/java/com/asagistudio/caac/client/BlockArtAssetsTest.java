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
    @Test
    public void handCrusherIsAStoneMillstone() {
        var variants = read(ASSETS.resolve("blockstates/hand_crusher.json")).getAsJsonObject("variants");
        assertEquals("one model for each quarter of the crank", 4, variants.size());
        for (int quarter = 0; quarter < 4; quarter++) {
            var variant = variants.getAsJsonObject("turn=" + quarter);
            assertEquals("caac:block/hand_crusher", variant.get("model").getAsString());
            assertEquals(quarter * 90, variant.has("y") ? variant.get("y").getAsInt() : 0);
        }
        var model = read(ASSETS.resolve("models/block/hand_crusher.json"));
        assertFalse("not a case with a front", model.get("parent").getAsString().endsWith("orientable"));
        var textures = model.getAsJsonObject("textures");
        var elements = model.getAsJsonArray("elements");
        assertEquals("base, two stones, spindle, arm, handle", 6, elements.size());
        for (int i = 0; i < elements.size(); i++) {
            var faces = elements.get(i).getAsJsonObject().getAsJsonObject("faces");
            for (var face : faces.entrySet()) {
                String ref = face.getValue().getAsJsonObject().get("texture").getAsString().substring(1);
                String texture = textures.get(ref).getAsString();
                assertFalse("no planks: element " + i + " " + face.getKey(), texture.contains("planks"));
                boolean wood = texture.contains("log");
                assertEquals("wood only in the spindle and the crank: element " + i + " " + face.getKey() + " " + texture, i >= 3, wood);
                assertFalse("no CaaC case: " + texture, texture.startsWith("caac:block/case"));
            }
        }
        // The base is the full block, the stones sit on it, the crank on top.
        var base = elements.get(0).getAsJsonObject();
        assertEquals("[0,0,0]", base.get("from").toString().replace(" ", "").replace(".0", ""));
        assertEquals("[16,4,16]", base.get("to").toString().replace(" ", "").replace(".0", ""));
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
