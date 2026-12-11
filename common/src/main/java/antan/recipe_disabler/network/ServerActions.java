package antan.recipe_disabler.network;

import antan.recipe_disabler.Operations;
import antan.recipe_disabler.RecipeDisabler;
import antan.recipe_disabler.Services;
import antan.recipe_disabler.config.ConfigManager;
import antan.recipe_disabler.config.ConfigOption;
import com.google.gson.JsonElement;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.util.Locale;
import java.util.Optional;

public final class ServerActions {
    private ServerActions() {
    }

    public static boolean allowed(ServerPlayer player) {
        ConfigManager config = ConfigManager.get();
        if (!config.bool(ConfigOption.GUI_ENABLED)) return false;
        MinecraftServer server = player.getServer();
        if (server == null) return false;
        int level = config.integer(ConfigOption.GUI_PERMISSION_LEVEL);
        if (level < 0) level = server.getOperatorUserPermissionLevel();
        return player.hasPermissions(level);
    }

    public static void open(ServerPlayer player) {
        send(player, true, "");
    }

    public static void onRequest(ServerPlayer player, RequestPayload payload) {
        open(player);
    }

    private static void send(ServerPlayer player, boolean open, String message) {
        ConfigManager config = ConfigManager.get();
        if (!allowed(player)) {
            String denied = config.bool(ConfigOption.GUI_ENABLED)
                    ? "You do not have permission to manage recipes"
                    : "The recipe manager UI is disabled in the config";
            Services.PLATFORM.sendToPlayer(player,
                    new SnapshotPayload(open, false, ConfigManager.SCOPE_GLOBAL, denied, ListsData.empty()));
            return;
        }
        ListsData lists = new ListsData(config.disabled(), config.kept(), config.customIds(),
                Math.max(1, config.integer(ConfigOption.GUI_CONFIRM_THRESHOLD)));
        Services.PLATFORM.sendToPlayer(player,
                new SnapshotPayload(open, true, config.effectiveScope(), message, lists));
    }

    public static void onAction(ServerPlayer player, ActionPayload payload) {
        if (!allowed(player)) {
            send(player, false, "");
            return;
        }
        MinecraftServer server = player.getServer();
        String actor = player.getGameProfile().getName();
        String action = payload.action().toUpperCase(Locale.ROOT);
        String target = payload.target().trim().toLowerCase(Locale.ROOT);
        String message;
        switch (action) {
            case "DISABLE":
                message = Operations.disable(server, actor, target).message();
                break;
            case "ENABLE":
                message = Operations.enable(server, actor, target).message();
                break;
            case "KEEP":
                message = Operations.keep(server, actor, target).message();
                break;
            case "UNKEEP":
                message = Operations.unkeep(server, actor, target).message();
                break;
            case "APPLY":
                message = Operations.apply(server).message();
                break;
            case "SAVE":
                message = Operations.save().message();
                break;
            case "RELOAD":
                message = Operations.reloadAll(server).message();
                break;
            case "UNDO":
                message = Operations.undo(server).message();
                break;
            case "SCOPE":
                message = Operations.setScope(target).message();
                break;
            case "DELETE_CUSTOM":
                message = Operations.removeCustom(server, actor, target).message();
                break;
            case "CLONE":
                message = clone(player, server, target);
                if (message == null) return;
                break;
            case "REFRESH":
                message = "Refreshed";
                break;
            default:
                message = "Unknown action " + action;
                break;
        }
        RecipeDisabler.LOGGER.info("{} used the recipe manager: {} {}", actor, action, target);
        send(player, false, message);
    }

    private static String clone(ServerPlayer player, MinecraftServer server, String target) {
        ResourceLocation id = ResourceLocation.tryParse(target);
        if (id == null) return "Invalid recipe id " + target;
        Optional<RecipeHolder<?>> entry = server.getRecipeManager().byKey(id);
        if (entry.isEmpty()) return "Recipe not found: " + target;
        DataResult<JsonElement> encoded = Recipe.CODEC.encodeStart(
                RegistryOps.create(JsonOps.INSTANCE, server.registryAccess()), entry.get().value());
        Optional<JsonElement> json = encoded.result();
        if (json.isEmpty()) return "Unable to read recipe " + target;
        Services.PLATFORM.sendToPlayer(player, new EditorPayload(id.toString(), json.get().toString()));
        return null;
    }

    public static void onSave(ServerPlayer player, SaveRecipePayload payload) {
        if (!allowed(player)) {
            send(player, false, "");
            return;
        }
        Operations.Result result = Operations.addCustom(player.getServer(), player.getGameProfile().getName(),
                payload.name(), payload.json(), payload.replaceId());
        send(player, false, result.message());
    }
}
