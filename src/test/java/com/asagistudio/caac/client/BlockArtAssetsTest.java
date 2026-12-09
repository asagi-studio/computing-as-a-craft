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
     * The Hand Crusher is a box as the machines are: a stone case, the front facing the way it faces, and one front
     * for each quarter its crank is turned. No wood and no parts sticking out.
     */
    @Test
    public void handCrusherIsABoxWhoseCrankTurns() {
        var turn = Map.of("north", 0, "east", 90, "south", 180, "west", 270);
        var variants = read(ASSETS.resolve("blockstates/hand_crusher.json")).getAsJsonObject("variants");
        assertEquals("four ways, four quarters", 16, variants.size());
        for (var facing : turn.entrySet()) {
            for (int quarter = 0; quarter < 4; quarter++) {
                var variant = variants.getAsJsonObject("facing=" + facing.getKey() + ",turn=" + quarter);
                int y = variant.has("y") ? variant.get("y").getAsInt() : 0;
                assertEquals("facing " + facing.getKey(), (int) facing.getValue(), y);
                var model = read(file(variant.get("model").getAsString(), "models", ".json"));
                assertEquals("the front on one face", "minecraft:block/orientable", model.get("parent").getAsString());
                assertFalse("no parts sticking out", model.has("elements"));
                var textures = model.getAsJsonObject("textures");
                assertEquals("caac:block/hand_crusher_front_" + quarter, textures.get("front").getAsString());
                assertEquals("caac:block/hand_crusher_side", textures.get("side").getAsString());
                assertEquals("caac:block/hand_crusher_top", textures.get("top").getAsString());
            }
        }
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
