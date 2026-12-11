package antan.recipe_disabler.mixin;

import antan.recipe_disabler.RecipeDisabler;
import antan.recipe_disabler.config.ConfigManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.Resource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Predicate;

@Mixin(MultiPackResourceManager.class)
public abstract class MultiPackResourceManagerMixin {

    @Inject(method = "listResources", at = @At("RETURN"), cancellable = true)
    private void recipeDisabler$filterResources(String path, Predicate<ResourceLocation> filter,
                                                CallbackInfoReturnable<Map<ResourceLocation, Resource>> cir) {
        ConfigManager config = ConfigManager.get();
        if (!config.enabled()) return;

        Map<ResourceLocation, Resource> original = cir.getReturnValue();
        Map<ResourceLocation, Resource> filtered = new LinkedHashMap<>();
        boolean removed = false;
        for (Map.Entry<ResourceLocation, Resource> entry : original.entrySet()) {
            ResourceLocation id = entry.getKey();
            if (config.shouldDisableResource(id)) {
                removed = true;
                if (config.spamConsole()) {
                    RecipeDisabler.LOGGER.info("[{}] Recipe {} disabled", RecipeDisabler.MOD_ID, id);
                }
            } else {
                filtered.put(id, entry.getValue());
            }
        }
        if (removed) cir.setReturnValue(filtered);
    }
}
