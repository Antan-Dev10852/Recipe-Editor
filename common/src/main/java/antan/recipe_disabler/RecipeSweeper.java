package antan.recipe_disabler;

import antan.recipe_disabler.config.ConfigManager;
import antan.recipe_disabler.config.ConfigOption;
import net.minecraft.network.protocol.game.ClientboundUpdateRecipesPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;

import java.util.ArrayList;
import java.util.List;

public final class RecipeSweeper {
    private RecipeSweeper() {
    }

    public static int sweep(MinecraftServer server) {
        return sweep(server, false);
    }

    public static int sweep(MinecraftServer server, boolean force) {
        ConfigManager config = ConfigManager.get();
        if (!config.enabled()) return 0;
        if (!force && !config.bool(ConfigOption.SWEEP_AFTER_RELOAD)) return 0;

        RecipeManager manager = server.getRecipeManager();
        List<RecipeHolder<?>> retained = new ArrayList<>();
        List<RecipeHolder<?>> removed = new ArrayList<>();
        for (RecipeHolder<?> entry : manager.getRecipes()) {
            if (config.shouldDisableRecipe(entry, server.registryAccess())) {
                removed.add(entry);
                if (config.spamConsole()) {
                    RecipeDisabler.LOGGER.info("[{}] Recipe {} disabled", RecipeDisabler.MOD_ID, entry.id());
                }
            } else {
                retained.add(entry);
            }
        }
        if (removed.isEmpty()) return 0;

        manager.replaceRecipes(retained);
        if (config.bool(ConfigOption.SYNC_CLIENTS_AFTER_SWEEP)) {
            ClientboundUpdateRecipesPacket packet = new ClientboundUpdateRecipesPacket(manager.getRecipes());
            boolean hide = config.bool(ConfigOption.HIDE_FROM_RECIPE_BOOK);
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                player.connection.send(packet);
                if (hide) player.getRecipeBook().removeRecipes(removed, player);
            }
        }
        return removed.size();
    }
}
