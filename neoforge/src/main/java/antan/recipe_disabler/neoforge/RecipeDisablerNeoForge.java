package antan.recipe_disabler.neoforge;

import antan.recipe_disabler.RecipeDisabler;
import antan.recipe_disabler.ServerEvents;
import antan.recipe_disabler.client.ClientPackets;
import antan.recipe_disabler.command.DisablerCommand;
import antan.recipe_disabler.network.ActionPayload;
import antan.recipe_disabler.network.EditorPayload;
import antan.recipe_disabler.network.RequestPayload;
import antan.recipe_disabler.network.SaveRecipePayload;
import antan.recipe_disabler.network.ServerActions;
import antan.recipe_disabler.network.SnapshotPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

@Mod(RecipeDisabler.MOD_ID)
@EventBusSubscriber(modid = RecipeDisabler.MOD_ID)
public final class RecipeDisablerNeoForge {

    public RecipeDisablerNeoForge(IEventBus modEventBus) {
        RecipeDisabler.init();
        modEventBus.addListener(RecipeDisablerNeoForge::registerPayloads);
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1").optional();
        registrar.playToServer(RequestPayload.TYPE, RequestPayload.STREAM_CODEC,
                (payload, context) -> ServerActions.onRequest((ServerPlayer) context.player(), payload));
        registrar.playToServer(ActionPayload.TYPE, ActionPayload.STREAM_CODEC,
                (payload, context) -> ServerActions.onAction((ServerPlayer) context.player(), payload));
        registrar.playToServer(SaveRecipePayload.TYPE, SaveRecipePayload.STREAM_CODEC,
                (payload, context) -> ServerActions.onSave((ServerPlayer) context.player(), payload));
        registrar.playToClient(SnapshotPayload.TYPE, SnapshotPayload.STREAM_CODEC,
                (payload, context) -> ClientPackets.onSnapshot(payload));
        registrar.playToClient(EditorPayload.TYPE, EditorPayload.STREAM_CODEC,
                (payload, context) -> ClientPackets.onEditor(payload));
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        DisablerCommand.register(event.getDispatcher());
    }

    @SubscribeEvent
    public static void onServerStarting(ServerStartingEvent event) {
        ServerEvents.onServerStarting(event.getServer());
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        ServerEvents.onServerStarted(event.getServer());
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        ServerEvents.onServerStopping(event.getServer());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        ServerEvents.onServerStopped(event.getServer());
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        ServerEvents.onServerTick(event.getServer());
    }
}
