package antan.recipe_disabler.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import java.util.Locale;
import java.util.Optional;

public enum ConfigOption {
    ENABLED("enabled", true),
    AUTO_RELOAD("auto_reload", true),
    SAVE_ON_RELOAD("save_on_reload", true),
    SAVE_ON_STOP("save_on_stop", true),
    ONLY_TRACK_RECIPES_FOLDER("only_track_recipes_folder", true),
    LOG_RECIPES_DISABLING("log_recipes_disabling", false),
    SWEEP_AFTER_RELOAD("sweep_after_reload", true),
    SYNC_CLIENTS_AFTER_SWEEP("sync_clients_after_sweep", true),
    BROADCAST_COMMAND_FEEDBACK("broadcast_command_feedback", true),
    COMMAND_PERMISSION_LEVEL("command_permission_level", -1),
    LIST_PAGE_SIZE("list_page_size", 9),
    RELOAD_ON_ENABLE("reload_on_enable", true),
    HIDE_FROM_RECIPE_BOOK("hide_from_recipe_book", true),
    WATCH_INTERVAL_SECONDS("watch_interval_seconds", 5),
    AUDIT_LOG("audit_log", true),
    UNDO_LIMIT("undo_limit", 50),
    WORLD_LAYER_ENABLED("world_layer_enabled", true),
    EDIT_SCOPE("edit_scope", "global"),
    CUSTOM_RECIPES_ENABLED("custom_recipes_enabled", true),
    CUSTOM_RECIPE_NAMESPACE("custom_recipe_namespace", "recipe_disabler"),
    GUI_CONFIRM_THRESHOLD("gui_confirm_threshold", 50),
    GUI_ENABLED("gui_enabled", true),
    GUI_PERMISSION_LEVEL("gui_permission_level", -1),
    COMMAND_NAME("command_name", "recipes");

    private final String key;
    private final Object defaultValue;

    ConfigOption(String key, Object defaultValue) {
        this.key = key;
        this.defaultValue = defaultValue;
    }

    public String key() {
        return key;
    }

    public Object defaultValue() {
        return defaultValue;
    }

    public boolean isBoolean() {
        return defaultValue instanceof Boolean;
    }

    public boolean isInteger() {
        return defaultValue instanceof Integer;
    }

    public String typeName() {
        if (isBoolean()) return "boolean";
        if (isInteger()) return "integer";
        return "string";
    }

    public Optional<Object> parse(String raw) {
        String value = raw.trim();
        if (isBoolean()) {
            if (value.equalsIgnoreCase("true")) return Optional.of(Boolean.TRUE);
            if (value.equalsIgnoreCase("false")) return Optional.of(Boolean.FALSE);
            return Optional.empty();
        }
        if (isInteger()) {
            try {
                return Optional.of(Integer.valueOf(value));
            } catch (NumberFormatException e) {
                return Optional.empty();
            }
        }
        if (value.isEmpty()) return Optional.empty();
        return Optional.of(value);
    }

    public Optional<Object> fromJson(JsonElement element) {
        if (element == null || !element.isJsonPrimitive()) return Optional.empty();
        JsonPrimitive primitive = element.getAsJsonPrimitive();
        if (isBoolean()) {
            if (primitive.isBoolean()) return Optional.of(primitive.getAsBoolean());
            return Optional.empty();
        }
        if (isInteger()) {
            if (primitive.isNumber()) return Optional.of(primitive.getAsInt());
            return Optional.empty();
        }
        if (primitive.isString()) return Optional.of(primitive.getAsString());
        return Optional.empty();
    }

    public JsonElement toJson(Object value) {
        if (value instanceof Boolean b) return new JsonPrimitive(b);
        if (value instanceof Number n) return new JsonPrimitive(n);
        return new JsonPrimitive(String.valueOf(value));
    }

    public static Optional<ConfigOption> byKey(String key) {
        String lowered = key.toLowerCase(Locale.ROOT);
        for (ConfigOption option : values()) {
            if (option.key.equals(lowered)) return Optional.of(option);
        }
        return Optional.empty();
    }
}
