package antan.recipe_disabler.mixin;

import antan.recipe_disabler.ServerEvents;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Collection;
import java.util.concurrent.CompletableFuture;

@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {

    @Inject(method = "reloadResources", at = @At("HEAD"))
    private void recipeDisabler$reloadStart(Collection<String> selectedIds,
                                            CallbackInfoReturnable<CompletableFuture<Void>> cir) {
        ServerEvents.onReloadStart((MinecraftServer) (Object) this);
    }

    @Inject(method = "reloadResources", at = @At("RETURN"), cancellable = true)
    private void recipeDisabler$reloadEnd(Collection<String> selectedIds,
                                          CallbackInfoReturnable<CompletableFuture<Void>> cir) {
        MinecraftServer server = (MinecraftServer) (Object) this;
        cir.setReturnValue(cir.getReturnValue().thenApplyAsync(value -> {
            ServerEvents.onReloadEnd(server);
            return value;
        }, server));
    }
}
