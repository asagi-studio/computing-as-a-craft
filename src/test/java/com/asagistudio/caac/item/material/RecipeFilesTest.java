package com.asagistudio.caac.item.material;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.Test;

/** CaaC's recipe files: no two take the same materials in the same layout, and the plates and wire are shared tags. */
public class RecipeFilesTest {
    private static Path resource(String path) {
        try {
            return Path.of(RecipeFilesTest.class.getClassLoader().getResource(path).toURI());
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

    /** The grid a shaped recipe asks for, each cell the ingredient's name; a shapeless one, its sorted ingredients; a furnace one, its kind and ingredient. */
    private static List<String> layout(JsonObject recipe) {
        var cells = new ArrayList<String>();
        // A furnace recipe: its kind and the one thing it takes.
        if (recipe.has("ingredient")) return List.of(recipe.get("type").getAsString(), recipe.get("ingredient").getAsString());
        if (recipe.get("type").getAsString().equals("minecraft:crafting_shapeless")) {
            recipe.getAsJsonArray("ingredients").forEach(i -> cells.add(i.getAsString()));
            cells.sort(null);
            cells.addFirst("shapeless");
            return cells;
        }
        var key = recipe.getAsJsonObject("key");
        for (var row : recipe.getAsJsonArray("pattern")) {
            var line = new StringBuilder();
            for (char c : row.getAsString().toCharArray()) line.append(c == ' ' ? "_" : key.get(String.valueOf(c)).getAsString()).append(',');
            cells.add(line.toString());
        }
        return cells;
    }

    /** The shaped layout seen in a mirror: the game matches a shaped recipe both ways. */
    private static List<String> mirrored(JsonObject recipe) {
        var mirror = recipe.deepCopy();
        var rows = new com.google.gson.JsonArray();
        for (var row : recipe.getAsJsonArray("pattern")) rows.add(new StringBuilder(row.getAsString()).reverse().toString());
        mirror.add("pattern", rows);
        return layout(mirror);
    }

    @Test
    public void noTwoRecipesTakeTheSameMaterials() throws IOException {
        Map<List<String>, String> seen = new HashMap<>();
        int count = 0;
        try (Stream<Path> files = Files.list(resource("data/caac/recipe"))) {
            for (Path file : files.sorted().toList()) {
                var recipe = read(file);
                String name = file.getFileName().toString();
                var layout = layout(recipe);
                assertNull(name + " takes the same materials as " + seen.get(layout), seen.get(layout));
                if (recipe.has("pattern")) {
                    var mirror = mirrored(recipe);
                    if (!mirror.equals(layout)) assertNull(name + " mirrored is " + seen.get(mirror), seen.get(mirror));
                    seen.put(mirror, name);
                }
                seen.put(layout, name);
                count++;
            }
        }
        assertTrue("All the recipes are read: " + count, count >= 30);
    }

    @Test
    public void cardsAreABlankCardAndWhatMakesThem() throws IOException {
        var makers = Map.of("simple_storage_card", List.of("minecraft:chest"),
                "simple_craftmq_card", List.of("minecraft:barrel", "minecraft:redstone"),
                "simple_consumer_card", List.of("minecraft:dropper"),
                "simple_data_transporter_card", List.of("minecraft:hopper"),
                "simple_load_balancer_card", List.of("minecraft:comparator"),
                "dhcp_server_card", List.of("minecraft:book"),
                "simple_liquid_storage_card", List.of("minecraft:bucket"));
        for (var card : makers.entrySet()) {
            var recipe = read(resource("data/caac/recipe/" + card.getKey() + ".json"));
            assertEquals("minecraft:crafting_shapeless", recipe.get("type").getAsString());
            var ingredients = new ArrayList<String>();
            recipe.getAsJsonArray("ingredients").forEach(i -> ingredients.add(i.getAsString()));
            var expected = new ArrayList<>(card.getValue());
            expected.addFirst("caac:blank_card");
            assertEquals(card.getKey(), expected, ingredients);
        }
    }

    @Test
    public void platesAndWireAreSharedTags() {
        assertEquals("caac:iron_plate", read(resource("data/c/tags/item/plates/iron.json")).getAsJsonArray("values").get(0).getAsString());
        assertEquals("caac:copper_plate", read(resource("data/c/tags/item/plates/copper.json")).getAsJsonArray("values").get(0).getAsString());
        assertEquals("caac:copper_wire", read(resource("data/c/tags/item/wires/copper.json")).getAsJsonArray("values").get(0).getAsString());
        // The recipes take the tags, so another mod's plates and wire do too.
        var pc = read(resource("data/caac/recipe/pc.json"));
        assertEquals("#c:plates/iron", pc.getAsJsonObject("key").get("P").getAsString());
        var cable = read(resource("data/caac/recipe/lan_cable.json"));
        assertEquals("#c:wires/copper", cable.getAsJsonObject("key").get("W").getAsString());
    }
}
