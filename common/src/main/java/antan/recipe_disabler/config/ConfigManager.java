package antan.recipe_disabler.config;

import antan.recipe_disabler.RecipeDisabler;
import antan.recipe_disabler.Success;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import antan.recipe_disabler.Services;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class ConfigManager {
    public static final int CONFIG_VERSION = 5;
    public static final String CONFIG_FILE = "recipeDisable.json5";
    public static final String WORLD_FILE = "recipe_disabler.json";
    public static final String SCOPE_GLOBAL = "global";
    public static final String SCOPE_WORLD = "world";

    private static final String VERSION_KEY = "config_version";
    private static final String FOLDERS_KEY = "tracked_folders";
    private static final List<String> DEFAULT_FOLDERS = RuleMatcher.DEFAULT_FOLDERS;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private static volatile ConfigManager instance;

    private final Path path;
    private final Object lock = new Object();
    private final Map<ConfigOption, Object> options = new EnumMap<>(ConfigOption.class);
    private final Layer global = new Layer();
    private final Set<String> matchedDisabled = ConcurrentHashMap.newKeySet();
    private final Set<String> matchedKept = ConcurrentHashMap.newKeySet();
    private volatile Layer world;
    private volatile Path worldPath;
    private volatile List<Rule> disabledRules = List.of();
    private volatile List<Rule> keptRules = List.of();
    private volatile List<String> trackedFolders = DEFAULT_FOLDERS;
    private boolean settingsDirty;
    private boolean readOnly;
    private long diskStamp;
    private long warnedStamp = -1;

    private ConfigManager(Path path) {
        this.path = path;
        for (ConfigOption option : ConfigOption.values()) {
            options.put(option, option.defaultValue());
        }
    }

    public static Path configDir() {
        return Services.PLATFORM.configDir();
    }

    public static Path configPath() {
        return configDir().resolve(CONFIG_FILE);
    }

    public static ConfigManager get() {
        ConfigManager current = instance;
        if (current == null) {
            synchronized (ConfigManager.class) {
                if (instance == null) {
                    instance = load(configPath());
                }
                current = instance;
            }
        }
        return current;
    }

    public static void init() {
        get();
    }

    public static synchronized ConfigManager reloadFromDisk() {
        ConfigManager previous = instance;
        ConfigManager fresh = load(configPath());
        if (previous != null) fresh.adoptWorld(previous);
        instance = fresh;
        return fresh;
    }

    private void adoptWorld(ConfigManager other) {
        this.world = other.world;
        this.worldPath = other.worldPath;
        rebuildRules();
    }

    private static ConfigManager load(Path path) {
        ConfigManager config = new ConfigManager(path);
        JsonObject root = null;
        boolean rewrite = false;

        if (Files.isRegularFile(path)) {
            try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                JsonElement parsed = JsonParser.parseReader(reader);
                if (parsed != null && parsed.isJsonObject()) root = parsed.getAsJsonObject();
            } catch (Exception e) {
                RecipeDisabler.LOGGER.error("Unable to parse {}", path, e);
            }
            if (root == null) backup(path);
        }

        if (root == null) {
            root = new JsonObject();
            rewrite = true;
        }

        int version = readVersion(root);
        if (version > CONFIG_VERSION) {
            RecipeDisabler.LOGGER.warn(
                    "RecipeDisabler config version higher than the mod supports ({} > {}). "
                            + "The file will not be overwritten", version, CONFIG_VERSION);
            config.readOnly = true;
        } else if (version < CONFIG_VERSION) {
            rewrite = true;
        }

        for (ConfigOption option : ConfigOption.values()) {
            Optional<Object> parsed = option.fromJson(root.get(option.key()));
            if (parsed.isPresent()) {
                config.options.put(option, parsed.get());
            } else {
                rewrite = true;
            }
        }

        if (!root.has(Layer.DISABLED_KEY) || !root.has(Layer.KEPT_KEY) || !root.has(Layer.CUSTOM_KEY)) rewrite = true;
        config.global.readFrom(root);

        JsonElement folders = root.get(FOLDERS_KEY);
        if (folders == null) rewrite = true;
        List<String> folderList = readStrings(folders);
        config.trackedFolders = folderList.isEmpty() ? DEFAULT_FOLDERS : List.copyOf(folderList);

        config.rebuildRules();
        if (rewrite && !config.readOnly) {
            config.global.dirty = true;
            config.save(path);
        }
        config.diskStamp = stampOf(path);
        return config;
    }

    private static long stampOf(Path file) {
        try {
            return Files.getLastModifiedTime(file).toMillis();
        } catch (IOException e) {
            return 0L;
        }
    }

    private static void backup(Path path) {
        try {
            Path target = path.resolveSibling(path.getFileName() + ".broken");
            Files.copy(path, target, StandardCopyOption.REPLACE_EXISTING);
            RecipeDisabler.LOGGER.warn("Copied the unreadable config to {}", target);
        } catch (IOException e) {
            RecipeDisabler.LOGGER.warn("Unable to back up the unreadable config", e);
        }
    }

    private static int readVersion(JsonObject root) {
        JsonElement element = root.get(VERSION_KEY);
        if (element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()) {
            return element.getAsInt();
        }
        return 0;
    }

    static List<String> readStrings(JsonElement element) {
        List<String> out = new ArrayList<>();
        if (element == null || !element.isJsonArray()) return out;
        for (JsonElement entry : element.getAsJsonArray()) {
            if (entry.isJsonPrimitive() && entry.getAsJsonPrimitive().isString()) {
                String value = entry.getAsString().trim().toLowerCase(Locale.ROOT);
                if (!value.isEmpty()) out.add(value);
            }
        }
        return out;
    }

    static JsonArray toArray(Iterable<String> values) {
        JsonArray array = new JsonArray();
        for (String value : values) {
            array.add(value);
        }
        return array;
    }

    public void attachWorld(Path root) {
        Path file = root.resolve(WORLD_FILE);
        Layer layer = new Layer();
        if (Files.isRegularFile(file)) {
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                JsonElement parsed = JsonParser.parseReader(reader);
                if (parsed != null && parsed.isJsonObject()) layer.readFrom(parsed.getAsJsonObject());
            } catch (Exception e) {
                RecipeDisabler.LOGGER.error("Unable to parse {}", file, e);
            }
        }
        synchronized (lock) {
            world = layer;
            worldPath = file;
            rebuildRules();
        }
    }

    public void detachWorld() {
        synchronized (lock) {
            saveWorld();
            world = null;
            worldPath = null;
            rebuildRules();
        }
    }

    public boolean worldHasContent() {
        Layer layer = world;
        return layer != null && layer.hasContent();
    }

    public boolean worldAttached() {
        return world != null;
    }

    public String effectiveScope() {
        return activeLayer() == world && world != null ? SCOPE_WORLD : SCOPE_GLOBAL;
    }

    private Layer activeLayer() {
        Layer current = world;
        if (current != null && SCOPE_WORLD.equalsIgnoreCase(string(ConfigOption.EDIT_SCOPE))) return current;
        return global;
    }

    private void rebuildRules() {
        Set<String> disabledAll = new LinkedHashSet<>(global.disabled);
        Set<String> keptAll = new LinkedHashSet<>(global.kept);
        Layer layer = world;
        if (layer != null) {
            disabledAll.addAll(layer.disabled);
            keptAll.addAll(layer.kept);
        }
        disabledRules = compile(disabledAll);
        keptRules = compile(keptAll);
    }

    private static List<Rule> compile(Set<String> raws) {
        List<Rule> rules = new ArrayList<>();
        for (String raw : raws) {
            Optional<Rule> rule = Rule.parse(raw);
            if (rule.isPresent()) {
                rules.add(rule.get());
            } else {
                RecipeDisabler.LOGGER.warn("Ignoring invalid template {}", raw);
            }
        }
        return List.copyOf(rules);
    }

    public Object value(ConfigOption option) {
        synchronized (lock) {
            return options.get(option);
        }
    }

    public boolean bool(ConfigOption option) {
        return (Boolean) value(option);
    }

    public int integer(ConfigOption option) {
        return (Integer) value(option);
    }

    public String string(ConfigOption option) {
        return (String) value(option);
    }

    public boolean set(ConfigOption option, Object value) {
        synchronized (lock) {
            Object previous = options.put(option, value);
            if (previous == null || !previous.equals(value)) {
                settingsDirty = true;
                return true;
            }
            return false;
        }
    }

    public boolean enabled() {
        return bool(ConfigOption.ENABLED);
    }

    public boolean autoReload() {
        return bool(ConfigOption.AUTO_RELOAD) && !bool(ConfigOption.SAVE_ON_RELOAD);
    }

    public boolean reloadSave() {
        return bool(ConfigOption.SAVE_ON_RELOAD);
    }

    public boolean spamConsole() {
        return bool(ConfigOption.LOG_RECIPES_DISABLING);
    }

    public int pageSize() {
        return Math.max(1, integer(ConfigOption.LIST_PAGE_SIZE));
    }

    public List<String> trackedFolders() {
        return trackedFolders;
    }

    public static boolean isValidTemplate(String target) {
        return Rule.parse(target).isPresent();
    }

    public boolean disable(String target) {
        synchronized (lock) {
            if (union(false).contains(target)) return false;
            activeLayer().disabled.add(target);
            activeLayer().dirty = true;
            rebuildRules();
            return true;
        }
    }

    public boolean enable(String target) {
        return removeFromBoth(target, false);
    }

    public boolean keep(String target) {
        synchronized (lock) {
            if (union(true).contains(target)) return false;
            activeLayer().kept.add(target);
            activeLayer().dirty = true;
            rebuildRules();
            return true;
        }
    }

    public boolean unkeep(String target) {
        return removeFromBoth(target, true);
    }

    private boolean removeFromBoth(String target, boolean kept) {
        synchronized (lock) {
            boolean changed = false;
            for (Layer layer : layers()) {
                Set<String> set = kept ? layer.kept : layer.disabled;
                if (set.remove(target)) {
                    layer.dirty = true;
                    changed = true;
                }
            }
            if (changed) rebuildRules();
            return changed;
        }
    }

    private List<Layer> layers() {
        List<Layer> out = new ArrayList<>();
        out.add(global);
        Layer layer = world;
        if (layer != null) out.add(layer);
        return out;
    }

    private Set<String> union(boolean kept) {
        Set<String> out = new LinkedHashSet<>();
        for (Layer layer : layers()) {
            out.addAll(kept ? layer.kept : layer.disabled);
        }
        return out;
    }

    public List<String> disabled() {
        synchronized (lock) {
            return new ArrayList<>(union(false));
        }
    }

    public List<String> kept() {
        synchronized (lock) {
            return new ArrayList<>(union(true));
        }
    }

    public Map<String, JsonObject> customRecipes() {
        synchronized (lock) {
            Map<String, JsonObject> out = new LinkedHashMap<>();
            for (Layer layer : layers()) {
                out.putAll(layer.recipes);
            }
            return out;
        }
    }

    public ResourceLocation customId(String name) {
        return ResourceLocation.tryParse(string(ConfigOption.CUSTOM_RECIPE_NAMESPACE) + ":" + name);
    }

    public List<String> customIds() {
        List<String> ids = new ArrayList<>();
        for (String name : customRecipes().keySet()) {
            ids.add(string(ConfigOption.CUSTOM_RECIPE_NAMESPACE) + ":" + name);
        }
        return ids;
    }

    public boolean isCustom(ResourceLocation id) {
        if (!id.getNamespace().equals(string(ConfigOption.CUSTOM_RECIPE_NAMESPACE))) return false;
        synchronized (lock) {
            for (Layer layer : layers()) {
                if (layer.recipes.containsKey(id.getPath())) return true;
            }
            return false;
        }
    }

    public void addCustom(String name, JsonObject json) {
        synchronized (lock) {
            for (Layer layer : layers()) {
                if (layer.recipes.remove(name) != null) layer.dirty = true;
            }
            activeLayer().recipes.put(name, json);
            activeLayer().dirty = true;
        }
    }

    public boolean removeCustom(String name) {
        synchronized (lock) {
            boolean changed = false;
            for (Layer layer : layers()) {
                if (layer.recipes.remove(name) != null) {
                    layer.dirty = true;
                    changed = true;
                }
            }
            return changed;
        }
    }

    public void injectCustom(Map<ResourceLocation, JsonElement> map) {
        if (!enabled() || !bool(ConfigOption.CUSTOM_RECIPES_ENABLED)) return;
        for (Map.Entry<String, JsonObject> entry : customRecipes().entrySet()) {
            ResourceLocation id = customId(entry.getKey());
            if (id == null) {
                RecipeDisabler.LOGGER.warn("Skipping custom recipe with invalid name {}", entry.getKey());
                continue;
            }
            map.put(id, entry.getValue().deepCopy());
        }
    }

    public JsonObject exportJson() {
        synchronized (lock) {
            Layer merged = new Layer();
            for (Layer layer : layers()) {
                merged.disabled.addAll(layer.disabled);
                merged.kept.addAll(layer.kept);
                merged.recipes.putAll(layer.recipes);
            }
            JsonObject out = new JsonObject();
            merged.writeTo(out);
            return out;
        }
    }

    public int importJson(JsonObject data) {
        synchronized (lock) {
            Layer incoming = new Layer();
            incoming.readFrom(data);
            int changed = 0;
            Layer target = activeLayer();
            for (String rule : incoming.disabled) {
                if (Rule.parse(rule).isPresent() && !union(false).contains(rule)) {
                    target.disabled.add(rule);
                    changed++;
                }
            }
            for (String rule : incoming.kept) {
                if (Rule.parse(rule).isPresent() && !union(true).contains(rule)) {
                    target.kept.add(rule);
                    changed++;
                }
            }
            for (Map.Entry<String, JsonObject> entry : incoming.recipes.entrySet()) {
                target.recipes.put(entry.getKey(), entry.getValue());
                changed++;
            }
            if (changed > 0) {
                target.dirty = true;
                rebuildRules();
            }
            return changed;
        }
    }

    public int contentHash() {
        synchronized (lock) {
            return Objects.hash(union(false), union(true), customRecipes().toString());
        }
    }

    public List<String> disabledResources() {
        return new ArrayList<>(matchedDisabled);
    }

    public List<String> keptResources() {
        return new ArrayList<>(matchedKept);
    }

    public void clearMatches() {
        matchedDisabled.clear();
        matchedKept.clear();
    }

    public boolean shouldDisableResource(ResourceLocation id) {
        if (!enabled()) return false;
        String idPath = id.getPath();
        if (!idPath.endsWith(".json")) return false;
        if (bool(ConfigOption.ONLY_TRACK_RECIPES_FOLDER) && !inTrackedFolder(idPath)) return false;
        return evaluate(id, null, null, false, true);
    }

    public boolean shouldDisableRecipe(RecipeHolder<?> entry, RegistryAccess registries) {
        if (!enabled()) return false;
        if (isCustom(entry.id())) return false;
        return evaluate(entry.id(), entry, registries, true, true);
    }

    public boolean wouldDisableRecipe(RecipeHolder<?> entry, RegistryAccess registries) {
        return evaluate(entry.id(), entry, registries, true, false);
    }

    private boolean inTrackedFolder(String idPath) {
        for (String folder : trackedFolders) {
            if (idPath.startsWith(folder + "/")) return true;
        }
        return false;
    }

    private static String key(ResourceLocation id, List<String> folders) {
        return id.getNamespace() + ":" + RuleMatcher.strip(RuleMatcher.trimJson(id.getPath()), folders);
    }

    private boolean evaluate(ResourceLocation id, RecipeHolder<?> entry, RegistryAccess registries,
                             boolean recipeManagerId, boolean record) {
        List<String> folders = trackedFolders;
        List<Rule> disabledNow = disabledRules;
        if (disabledNow.isEmpty()) return false;
        for (Rule rule : keptRules) {
            if (RuleMatcher.matches(rule, id, entry, registries, recipeManagerId, folders)) {
                if (record) matchedKept.add(key(id, folders));
                return false;
            }
        }
        for (Rule rule : disabledNow) {
            if (RuleMatcher.matches(rule, id, entry, registries, recipeManagerId, folders)) {
                if (record) matchedDisabled.add(key(id, folders));
                return true;
            }
        }
        return false;
    }

    public boolean dirty() {
        synchronized (lock) {
            if (settingsDirty || global.dirty) return true;
            Layer layer = world;
            return layer != null && layer.dirty;
        }
    }

    public boolean changedOnDisk() {
        long stamp = stampOf(path);
        return stamp != 0L && stamp != diskStamp;
    }

    public boolean shouldWarnConflict() {
        long stamp = stampOf(path);
        if (stamp == warnedStamp) return false;
        warnedStamp = stamp;
        return true;
    }

    public Success save() {
        synchronized (lock) {
            Success main = saveMain();
            Success side = saveWorld();
            if (main == Success.FAIL || side == Success.FAIL) return Success.FAIL;
            if (main == Success.HALT && side == Success.HALT) return Success.HALT;
            return Success.SUCCESS;
        }
    }

    public Success saveIfDirty() {
        if (!dirty()) return Success.HALT;
        return save();
    }

    private Success save(Path target) {
        synchronized (lock) {
            return writeMain(target);
        }
    }

    private Success saveMain() {
        if (!settingsDirty && !global.dirty) return Success.HALT;
        return writeMain(path);
    }

    private Success writeMain(Path target) {
        if (readOnly) return Success.HALT;
        try {
            Path parent = target.getParent();
            if (parent != null) Files.createDirectories(parent);
            Files.writeString(target, GSON.toJson(toJson()), StandardCharsets.UTF_8);
            settingsDirty = false;
            global.dirty = false;
            diskStamp = stampOf(target);
            return Success.SUCCESS;
        } catch (Exception e) {
            RecipeDisabler.LOGGER.error("Unable to write {}", target, e);
            return Success.FAIL;
        }
    }

    private Success saveWorld() {
        Layer layer = world;
        Path file = worldPath;
        if (layer == null || file == null || !layer.dirty) return Success.HALT;
        try {
            JsonObject root = new JsonObject();
            layer.writeTo(root);
            Files.writeString(file, GSON.toJson(root), StandardCharsets.UTF_8);
            layer.dirty = false;
            return Success.SUCCESS;
        } catch (Exception e) {
            RecipeDisabler.LOGGER.error("Unable to write {}", file, e);
            return Success.FAIL;
        }
    }

    private JsonObject toJson() {
        JsonObject root = new JsonObject();
        root.add(VERSION_KEY, new JsonPrimitive(CONFIG_VERSION));
        for (ConfigOption option : ConfigOption.values()) {
            root.add(option.key(), option.toJson(options.get(option)));
        }
        root.add(FOLDERS_KEY, toArray(trackedFolders));
        global.writeTo(root);
        return root;
    }
}
