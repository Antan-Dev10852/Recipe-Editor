package antan.recipe_disabler;

import antan.recipe_disabler.config.ConfigManager;
import antan.recipe_disabler.config.ConfigOption;
import antan.recipe_disabler.config.Rule;
import antan.recipe_disabler.config.RuleMatcher;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

public final class Operations {
    public record Result(boolean ok, String message) {
    }

    private static final Pattern NAME = Pattern.compile("[a-z0-9_./-]{1,64}");
    private static final Pattern FILE_NAME = Pattern.compile("[A-Za-z0-9_-]{1,40}");

    private Operations() {
    }

    private static Result ok(String message) {
        return new Result(true, message);
    }

    private static Result fail(String message) {
        return new Result(false, message);
    }

    private static String invalid(String target) {
        return "Invalid template " + target + ", expected namespace:path, output:namespace:item or "
                + "type:namespace:type (regex allowed)";
    }

    public static void reloadData(MinecraftServer server) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "reload");
    }

    private static String restoreHint(MinecraftServer server) {
        if (ConfigManager.get().bool(ConfigOption.RELOAD_ON_ENABLE)) {
            reloadData(server);
            return ", reloading data packs";
        }
        return ", reload data packs to apply it";
    }

    public static Result disable(MinecraftServer server, String actor, String target) {
        if (!ConfigManager.isValidTemplate(target)) return fail(invalid(target));
        if (!ConfigManager.get().disable(target)) return fail("Already disabled: " + target);
        History.record(actor, "DISABLE", target, true);
        int removed = RecipeSweeper.sweep(server, true);
        return ok(String.format("Disabled %s, removed %d recipe(s)", target, removed));
    }

    public static Result enable(MinecraftServer server, String actor, String target) {
        if (!ConfigManager.get().enable(target)) return fail("Not disabled: " + target);
        History.record(actor, "ENABLE", target, true);
        return ok("Enabled " + target + restoreHint(server));
    }

    public static Result keep(MinecraftServer server, String actor, String target) {
        if (!ConfigManager.isValidTemplate(target)) return fail(invalid(target));
        if (!ConfigManager.get().keep(target)) return fail("Already kept: " + target);
        History.record(actor, "KEEP", target, true);
        return ok("Kept " + target + restoreHint(server));
    }

    public static Result unkeep(MinecraftServer server, String actor, String target) {
        if (!ConfigManager.get().unkeep(target)) return fail("Not kept: " + target);
        History.record(actor, "UNKEEP", target, true);
        RecipeSweeper.sweep(server, true);
        return ok("Unkept " + target);
    }

    public static Result apply(MinecraftServer server) {
        return ok(String.format("Removed %d recipe(s)", RecipeSweeper.sweep(server, true)));
    }

    public static Result save() {
        ConfigManager config = ConfigManager.get();
        if (!config.dirty()) return ok("Nothing to save");
        Success success = config.save();
        if (success == Success.SUCCESS) return ok("Saved config/" + ConfigManager.CONFIG_FILE);
        if (success == Success.HALT) return fail("The config is read-only");
        return fail("Saving failed");
    }

    public static Result reloadAll(MinecraftServer server) {
        ConfigManager.reloadFromDisk();
        reloadData(server);
        return ok("Reloaded config/" + ConfigManager.CONFIG_FILE + " and data packs");
    }

    public static Result setScope(String scope) {
        ConfigManager config = ConfigManager.get();
        String value = scope.toLowerCase(Locale.ROOT);
        if (!value.equals(ConfigManager.SCOPE_GLOBAL) && !value.equals(ConfigManager.SCOPE_WORLD)) {
            return fail("Scope must be global or world");
        }
        if (value.equals(ConfigManager.SCOPE_WORLD) && !config.worldAttached()) {
            return fail("No world layer is available");
        }
        config.set(ConfigOption.EDIT_SCOPE, value);
        return ok("Edits now go to the " + value + " layer");
    }

    public static Result undo(MinecraftServer server) {
        Optional<History.Entry> entry = History.popUndo();
        if (entry.isEmpty()) return fail("Nothing to undo");
        ConfigManager config = ConfigManager.get();
        String target = entry.get().target();
        switch (entry.get().action()) {
            case "DISABLE":
                config.enable(target);
                return ok("Undid disable of " + target + restoreHint(server));
            case "ENABLE":
                config.disable(target);
                RecipeSweeper.sweep(server, true);
                return ok("Undid enable of " + target);
            case "KEEP":
                config.unkeep(target);
                RecipeSweeper.sweep(server, true);
                return ok("Undid keep of " + target);
            case "UNKEEP":
                config.keep(target);
                return ok("Undid unkeep of " + target + restoreHint(server));
            case "CUSTOM_ADD":
                config.removeCustom(target);
                reloadData(server);
                return ok("Removed custom recipe " + target + ", reloading data packs");
            default:
                return fail("Cannot undo " + entry.get().action());
        }
    }

    public static Result addCustom(MinecraftServer server, String actor, String rawName, String jsonText,
                                   String replaceId) {
        ConfigManager config = ConfigManager.get();
        if (!config.enabled() || !config.bool(ConfigOption.CUSTOM_RECIPES_ENABLED)) {
            return fail("Custom recipes are disabled in the config");
        }
        String name = rawName.trim().toLowerCase(Locale.ROOT);
        if (!NAME.matcher(name).matches()) return fail("Invalid recipe name, use a-z 0-9 _ . / -");
        ResourceLocation id = config.customId(name);
        if (id == null) return fail("Invalid recipe name");

        JsonObject json;
        try {
            JsonElement parsed = JsonParser.parseString(jsonText);
            if (!parsed.isJsonObject()) return fail("The recipe must be a JSON object");
            json = parsed.getAsJsonObject();
        } catch (RuntimeException e) {
            return fail("The recipe is not valid JSON");
        }

        DataResult<Recipe<?>> parsed = Recipe.CODEC.parse(
                RegistryOps.create(JsonOps.INSTANCE, server.registryAccess()), json);
        Optional<String> error = parsed.error().map(DataResult.Error::message);
        if (error.isPresent()) return fail("Invalid recipe: " + error.get());

        config.addCustom(name, json);
        History.record(actor, "CUSTOM_ADD", name, true);

        String replace = replaceId == null ? "" : replaceId.trim().toLowerCase(Locale.ROOT);
        String extra = "";
        if (!replace.isEmpty() && !replace.equals(id.toString()) && !replace.startsWith(id.getNamespace() + ":")
                && ConfigManager.isValidTemplate(replace) && config.disable(replace)) {
            History.record(actor, "DISABLE", replace, false);
            extra = ", replacing " + replace;
        }
        reloadData(server);
        return ok("Saved custom recipe " + id + extra + ", reloading data packs");
    }

    public static Result removeCustom(MinecraftServer server, String actor, String rawName) {
        String name = rawName.contains(":") ? rawName.substring(rawName.indexOf(':') + 1) : rawName;
        if (!ConfigManager.get().removeCustom(name.toLowerCase(Locale.ROOT))) {
            return fail("No custom recipe named " + name);
        }
        History.record(actor, "CUSTOM_REMOVE", name, false);
        reloadData(server);
        return ok("Removed custom recipe " + name + ", reloading data packs");
    }

    public static Result preview(MinecraftServer server, String target) {
        Optional<Rule> rule = Rule.parse(target);
        if (rule.isEmpty()) return fail(invalid(target));
        ConfigManager config = ConfigManager.get();
        List<String> matches = new ArrayList<>();
        for (RecipeHolder<?> entry : server.getRecipeManager().getRecipes()) {
            if (RuleMatcher.matches(rule.get(), entry.id(), entry, server.registryAccess(), true,
                    config.trackedFolders())) {
                matches.add(entry.id().toString());
            }
        }
        matches.sort(String::compareTo);
        StringBuilder out = new StringBuilder(String.format("%s matches %d recipe(s)", target, matches.size()));
        for (String id : matches.subList(0, Math.min(10, matches.size()))) {
            out.append("\n  - ").append(id);
        }
        if (matches.size() > 10) out.append("\n  ... and ").append(matches.size() - 10).append(" more");
        return ok(out.toString());
    }

    public static String exportString() {
        String json = ConfigManager.get().exportJson().toString();
        return Base64.getUrlEncoder().withoutPadding().encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }

    public static Result exportFile(String name) {
        if (!FILE_NAME.matcher(name).matches()) return fail("Invalid file name");
        Path file = Services.PLATFORM.configDir().resolve("recipeDisable_" + name + ".json");
        try {
            Files.writeString(file, ConfigManager.get().exportJson().toString(), StandardCharsets.UTF_8);
            return ok("Exported to config/" + file.getFileName());
        } catch (IOException e) {
            return fail("Unable to write " + file.getFileName());
        }
    }

    public static Result importString(MinecraftServer server, String actor, String data) {
        try {
            String json = new String(Base64.getUrlDecoder().decode(data.trim()), StandardCharsets.UTF_8);
            return importJson(server, actor, JsonParser.parseString(json));
        } catch (RuntimeException e) {
            return fail("The import string is not valid");
        }
    }

    public static Result importFile(MinecraftServer server, String actor, String name) {
        if (!FILE_NAME.matcher(name).matches()) return fail("Invalid file name");
        Path file = Services.PLATFORM.configDir().resolve("recipeDisable_" + name + ".json");
        try {
            return importJson(server, actor, JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)));
        } catch (IOException | RuntimeException e) {
            return fail("Unable to read " + file.getFileName());
        }
    }

    private static Result importJson(MinecraftServer server, String actor, JsonElement element) {
        if (!element.isJsonObject()) return fail("The import data must be a JSON object");
        int changed = ConfigManager.get().importJson(element.getAsJsonObject());
        if (changed == 0) return ok("Nothing new to import");
        History.record(actor, "IMPORT", changed + " entries", false);
        reloadData(server);
        return ok("Imported " + changed + " entries, reloading data packs");
    }
}
