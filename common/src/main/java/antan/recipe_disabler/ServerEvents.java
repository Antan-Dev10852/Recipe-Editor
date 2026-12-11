package antan.recipe_disabler;

import antan.recipe_disabler.config.ConfigManager;
import antan.recipe_disabler.config.ConfigOption;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

public final class ServerEvents {
    private static int watchTicks;

    private ServerEvents() {
    }

    public static void onServerStarting(MinecraftServer server) {
        ConfigManager config = ConfigManager.get();
        if (config.bool(ConfigOption.WORLD_LAYER_ENABLED)) {
            config.attachWorld(server.getWorldPath(LevelResource.ROOT));
        }
    }

    public static void onServerStarted(MinecraftServer server) {
        RecipeSweeper.sweep(server);
        if (ConfigManager.get().worldHasContent()) Operations.reloadData(server);
    }

    public static void onReloadStart(MinecraftServer server) {
        ConfigManager config = ConfigManager.get();
        if (config.reloadSave()) {
            config.saveIfDirty();
        } else if (config.autoReload()) {
            ConfigManager.reloadFromDisk();
        }
        ConfigManager.get().clearMatches();
    }

    public static void onReloadEnd(MinecraftServer server) {
        RecipeSweeper.sweep(server);
    }

    public static void onServerStopping(MinecraftServer server) {
        saveOnStop();
    }

    public static void onServerStopped(MinecraftServer server) {
        ConfigManager.get().detachWorld();
    }

    public static void onServerTick(MinecraftServer server) {
        ConfigManager config = ConfigManager.get();
        int interval = config.integer(ConfigOption.WATCH_INTERVAL_SECONDS) * 20;
        if (interval <= 0 || ++watchTicks < interval) return;
        watchTicks = 0;
        if (!config.changedOnDisk()) return;
        if (config.dirty()) {
            if (config.shouldWarnConflict()) {
                RecipeDisabler.LOGGER.warn("config/{} changed on disk but has unsaved in-game edits. "
                        + "Run /recipes save or /recipes reload to resolve it", ConfigManager.CONFIG_FILE);
            }
            return;
        }
        int before = config.contentHash();
        ConfigManager fresh = ConfigManager.reloadFromDisk();
        RecipeDisabler.LOGGER.info("config/{} changed on disk, reloaded", ConfigManager.CONFIG_FILE);
        if (fresh.contentHash() != before) Operations.reloadData(server);
    }

    public static void saveOnStop() {
        ConfigManager config = ConfigManager.get();
        if (!config.bool(ConfigOption.SAVE_ON_STOP)) return;
        Success success = config.saveIfDirty();
        if (success == Success.SUCCESS) {
            RecipeDisabler.LOGGER.info("Successfully saved config/{}", ConfigManager.CONFIG_FILE);
        } else if (success == Success.FAIL) {
            RecipeDisabler.LOGGER.error("An error occurred while trying to save config/{}", ConfigManager.CONFIG_FILE);
        }
    }
}
