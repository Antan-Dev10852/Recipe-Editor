package antan.recipe_disabler.fabric;

import antan.recipe_disabler.RecipeDisabler;
import antan.recipe_disabler.ServerEvents;
import antan.recipe_disabler.command.DisablerCommand;
import antan.recipe_disabler.network.ActionPayload;
import antan.recipe_disabler.network.EditorPayload;
import antan.recipe_disabler.network.RequestPayload;
import antan.recipe_disabler.network.SaveRecipePayload;
import antan.recipe_disabler.network.ServerActions;
import antan.recipe_disabler.network.SnapshotPayload;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

public final class RecipeDisablerFabric implements ModInitializer {

    @Override
    public void onInitialize() {
        RecipeDisabler.init();

        PayloadTypeRegistry.playC2S().register(RequestPayload.TYPE, RequestPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(ActionPayload.TYPE, ActionPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(SaveRecipePayload.TYPE, SaveRecipePayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(SnapshotPayload.TYPE, SnapshotPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(EditorPayload.TYPE, EditorPayload.STREAM_CODEC);

        ServerPlayNetworking.registerGlobalReceiver(RequestPayload.TYPE,
                (payload, context) -> ServerActions.onRequest(context.player(), payload));
        ServerPlayNetworking.registerGlobalReceiver(ActionPayload.TYPE,
                (payload, context) -> ServerActions.onAction(context.player(), payload));
        ServerPlayNetworking.registerGlobalReceiver(SaveRecipePayload.TYPE,
                (payload, context) -> ServerActions.onSave(context.player(), payload));

        CommandRegistrationCallback.EVENT.register(
                (dispatcher, registryAccess, environment) -> DisablerCommand.register(dispatcher));

        ServerLifecycleEvents.SERVER_STARTING.register(ServerEvents::onServerStarting);
        ServerLifecycleEvents.SERVER_STARTED.register(ServerEvents::onServerStarted);
        ServerLifecycleEvents.SERVER_STOPPING.register(ServerEvents::onServerStopping);
        ServerLifecycleEvents.SERVER_STOPPED.register(ServerEvents::onServerStopped);
        ServerTickEvents.END_SERVER_TICK.register(ServerEvents::onServerTick);
    }
}
