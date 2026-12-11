package antan.recipe_disabler.fabric.client;

import antan.recipe_disabler.client.ClientKeys;
import antan.recipe_disabler.client.ClientNet;
import antan.recipe_disabler.client.ClientPackets;
import antan.recipe_disabler.client.RecipeDisablerClient;
import antan.recipe_disabler.network.EditorPayload;
import antan.recipe_disabler.network.RequestPayload;
import antan.recipe_disabler.network.SnapshotPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

public final class RecipeDisablerFabricClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        RecipeDisablerClient.init();
        KeyBindingHelper.registerKeyBinding(ClientKeys.OPEN);
        ClientNet.setSender(ClientPlayNetworking::send);
        ClientNet.setAvailability(() -> ClientPlayNetworking.canSend(RequestPayload.TYPE));
        ClientTickEvents.END_CLIENT_TICK.register(ClientPackets::onTick);
        ClientPlayNetworking.registerGlobalReceiver(SnapshotPayload.TYPE,
                (payload, context) -> ClientPackets.onSnapshot(payload));
        ClientPlayNetworking.registerGlobalReceiver(EditorPayload.TYPE,
                (payload, context) -> ClientPackets.onEditor(payload));
    }
}
