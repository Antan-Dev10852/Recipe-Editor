package antan.recipe_disabler.config;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

public final class RuleMatcher {
    public static final List<String> DEFAULT_FOLDERS = List.of("recipe", "recipes");

    private RuleMatcher() {
    }

    public static String trimJson(String path) {
        return path.endsWith(".json") ? path.substring(0, path.length() - 5) : path;
    }

    public static String strip(String path, List<String> folders) {
        for (String folder : folders) {
            String prefix = folder + "/";
            if (path.startsWith(prefix)) return path.substring(prefix.length());
        }
        return path;
    }

    public static boolean matches(Rule rule, ResourceLocation id, RecipeHolder<?> entry, RegistryAccess registries,
                                  boolean recipeManagerId, List<String> folders) {
        switch (rule.kind()) {
            case OUTPUT: {
                if (entry == null || registries == null) return false;
                ItemStack result = entry.value().getResultItem(registries);
                ResourceLocation out = BuiltInRegistries.ITEM.getKey(result.getItem());
                return rule.matchesNamespace(out.getNamespace()) && rule.matchesPath(out.getPath());
            }
            case TYPE: {
                if (entry == null) return false;
                ResourceLocation type = BuiltInRegistries.RECIPE_TYPE.getKey(entry.value().getType());
                if (type == null) return false;
                return rule.matchesNamespace(type.getNamespace()) && rule.matchesPath(type.getPath());
            }
            default:
                return matchesId(rule, id, recipeManagerId, folders);
        }
    }

    public static boolean matchesId(Rule rule, ResourceLocation id, boolean recipeManagerId, List<String> folders) {
        if (!rule.matchesNamespace(id.getNamespace())) return false;
        String path = trimJson(id.getPath());
        if (rule.matchesPath(path)) return true;
        String stripped = strip(path, folders);
        if (stripped != path && rule.matchesPath(stripped)) return true;
        if (recipeManagerId) {
            for (String folder : folders) {
                if (rule.matchesPath(folder + "/" + path)) return true;
            }
        }
        return false;
    }
}
