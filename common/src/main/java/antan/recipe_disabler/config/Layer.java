package antan.recipe_disabler.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class Layer {
    static final String DISABLED_KEY = "disabled_recipes";
    static final String KEPT_KEY = "keep_recipes";
    static final String CUSTOM_KEY = "custom_recipes";
    static final String LEGACY_DISABLED_KEY = "disabled_ids";

    final Set<String> disabled = new LinkedHashSet<>();
    final Set<String> kept = new LinkedHashSet<>();
    final Map<String, JsonObject> recipes = new LinkedHashMap<>();
    boolean dirty;

    boolean hasContent() {
        return !disabled.isEmpty() || !kept.isEmpty() || !recipes.isEmpty();
    }

    void readFrom(JsonObject root) {
        JsonElement disabledElement = root.has(DISABLED_KEY) ? root.get(DISABLED_KEY) : root.get(LEGACY_DISABLED_KEY);
        disabled.addAll(ConfigManager.readStrings(disabledElement));
        kept.addAll(ConfigManager.readStrings(root.get(KEPT_KEY)));
        JsonElement custom = root.get(CUSTOM_KEY);
        if (custom != null && custom.isJsonObject()) {
            for (Map.Entry<String, JsonElement> entry : custom.getAsJsonObject().entrySet()) {
                if (entry.getValue().isJsonObject()) {
                    recipes.put(entry.getKey().toLowerCase(Locale.ROOT), entry.getValue().getAsJsonObject());
                }
            }
        }
    }

    void writeTo(JsonObject root) {
        root.add(KEPT_KEY, ConfigManager.toArray(kept));
        root.add(DISABLED_KEY, ConfigManager.toArray(disabled));
        JsonObject custom = new JsonObject();
        for (Map.Entry<String, JsonObject> entry : recipes.entrySet()) {
            custom.add(entry.getKey(), entry.getValue());
        }
        root.add(CUSTOM_KEY, custom);
    }
}
