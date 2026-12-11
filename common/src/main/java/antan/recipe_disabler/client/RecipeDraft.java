package antan.recipe_disabler.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class RecipeDraft {
    public static final List<String> TYPES = List.of("crafting_shaped", "crafting_shapeless", "smelting",
            "blasting", "smoking", "campfire_cooking", "stonecutting");
    public static final int OUTPUT_SLOT = 9;

    public String type = TYPES.get(0);
    public final String[] grid = new String[9];
    public String output;
    public int count = 1;
    public float experience = 0.1f;
    public int cookingTime = 200;

    public static boolean isSingle(String type) {
        return TYPES.indexOf(type) >= 2;
    }

    public static boolean isCooking(String type) {
        int index = TYPES.indexOf(type);
        return index >= 2 && index <= 5;
    }

    public static int defaultTime(String type) {
        switch (type) {
            case "blasting":
            case "smoking":
                return 100;
            case "campfire_cooking":
                return 600;
            default:
                return 200;
        }
    }

    public Optional<String> validate() {
        if (output == null) return Optional.of("output");
        if (isSingle(type)) {
            if (grid[4] == null) return Optional.of("ingredients");
            return Optional.empty();
        }
        for (String slot : grid) {
            if (slot != null) return Optional.empty();
        }
        return Optional.of("ingredients");
    }

    private static JsonObject ingredient(String value) {
        JsonObject json = new JsonObject();
        if (value.startsWith("#")) {
            json.addProperty("tag", value.substring(1));
        } else {
            json.addProperty("item", value);
        }
        return json;
    }

    public JsonObject toJson() {
        JsonObject json = new JsonObject();
        json.addProperty("type", "minecraft:" + type);
        JsonObject result = new JsonObject();
        result.addProperty("id", output);
        if (!isCooking(type)) result.addProperty("count", Math.max(1, Math.min(64, count)));

        if (isSingle(type)) {
            json.addProperty("category", "misc");
            json.add("ingredient", ingredient(grid[4]));
            if (isCooking(type)) {
                json.addProperty("experience", experience);
                json.addProperty("cookingtime", Math.max(1, cookingTime));
            }
        } else if (type.equals("crafting_shapeless")) {
            json.addProperty("category", "misc");
            JsonArray ingredients = new JsonArray();
            for (String slot : grid) {
                if (slot != null) ingredients.add(ingredient(slot));
            }
            json.add("ingredients", ingredients);
        } else {
            json.addProperty("category", "misc");
            int minRow = 3;
            int maxRow = -1;
            int minCol = 3;
            int maxCol = -1;
            for (int i = 0; i < 9; i++) {
                if (grid[i] == null) continue;
                minRow = Math.min(minRow, i / 3);
                maxRow = Math.max(maxRow, i / 3);
                minCol = Math.min(minCol, i % 3);
                maxCol = Math.max(maxCol, i % 3);
            }
            Map<String, Character> keys = new LinkedHashMap<>();
            JsonArray pattern = new JsonArray();
            for (int row = minRow; row <= maxRow; row++) {
                StringBuilder line = new StringBuilder();
                for (int col = minCol; col <= maxCol; col++) {
                    String slot = grid[row * 3 + col];
                    if (slot == null) {
                        line.append(' ');
                    } else {
                        char key = keys.computeIfAbsent(slot, k -> (char) ('A' + keys.size()));
                        line.append(key);
                    }
                }
                pattern.add(line.toString());
            }
            JsonObject keyJson = new JsonObject();
            for (Map.Entry<String, Character> entry : keys.entrySet()) {
                keyJson.add(String.valueOf(entry.getValue()), ingredient(entry.getKey()));
            }
            json.add("pattern", pattern);
            json.add("key", keyJson);
        }
        json.add("result", result);
        return json;
    }

    private static String stripNamespace(String type) {
        return type.startsWith("minecraft:") ? type.substring(10) : type;
    }

    private static String readIngredient(JsonElement element) {
        if (element == null) return null;
        if (element.isJsonArray()) {
            JsonArray array = element.getAsJsonArray();
            return array.isEmpty() ? null : readIngredient(array.get(0));
        }
        if (element.isJsonPrimitive()) return element.getAsString();
        if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            if (object.has("item")) return object.get("item").getAsString();
            if (object.has("tag")) return "#" + object.get("tag").getAsString();
        }
        return null;
    }

    public static RecipeDraft fromJson(JsonObject json) {
        RecipeDraft draft = new RecipeDraft();
        String type = json.has("type") ? stripNamespace(json.get("type").getAsString()) : "";
        if (!TYPES.contains(type)) throw new IllegalArgumentException(type.isEmpty() ? "unknown" : type);
        draft.type = type;

        JsonElement result = json.get("result");
        if (result != null && result.isJsonObject()) {
            JsonObject object = result.getAsJsonObject();
            if (object.has("id")) draft.output = object.get("id").getAsString();
            else if (object.has("item")) draft.output = object.get("item").getAsString();
            if (object.has("count")) draft.count = object.get("count").getAsInt();
        } else if (result != null && result.isJsonPrimitive()) {
            draft.output = result.getAsString();
        }

        if (isSingle(type)) {
            draft.grid[4] = readIngredient(json.get("ingredient"));
            if (json.has("experience")) draft.experience = json.get("experience").getAsFloat();
            draft.cookingTime = json.has("cookingtime") ? json.get("cookingtime").getAsInt() : defaultTime(type);
        } else if (type.equals("crafting_shapeless")) {
            JsonArray ingredients = json.getAsJsonArray("ingredients");
            for (int i = 0; ingredients != null && i < ingredients.size() && i < 9; i++) {
                draft.grid[i] = readIngredient(ingredients.get(i));
            }
        } else {
            JsonArray pattern = json.getAsJsonArray("pattern");
            JsonObject keys = json.getAsJsonObject("key");
            if (pattern == null || keys == null || pattern.size() > 3) {
                throw new IllegalArgumentException(type);
            }
            for (int row = 0; row < pattern.size(); row++) {
                String line = pattern.get(row).getAsString();
                if (line.length() > 3) throw new IllegalArgumentException(type);
                for (int col = 0; col < line.length(); col++) {
                    char key = line.charAt(col);
                    if (key != ' ' && keys.has(String.valueOf(key))) {
                        draft.grid[row * 3 + col] = readIngredient(keys.get(String.valueOf(key)));
                    }
                }
            }
        }
        return draft;
    }
}
