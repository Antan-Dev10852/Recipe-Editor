package antan.recipe_disabler.client;

import antan.recipe_disabler.client.screen.RecipeEditorScreen;
import antan.recipe_disabler.client.screen.RecipeManagerScreen;
import antan.recipe_disabler.network.EditorPayload;
import antan.recipe_disabler.network.RequestPayload;
import antan.recipe_disabler.network.SnapshotPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

public final class ClientPackets {
    private ClientPackets() {
    }

    public static void onTick(Minecraft client) {
        while (ClientKeys.OPEN.consumeClick()) {
            if (client.player != null && client.screen == null && ClientNet.canSend()) {
                ClientNet.send(new RequestPayload());
            }
        }
    }

    public static void onSnapshot(SnapshotPayload payload) {
        Minecraft client = Minecraft.getInstance();
        if (!payload.allowed()) {
            if (client.screen instanceof RecipeManagerScreen || client.screen instanceof RecipeEditorScreen) {
                client.setScreen(null);
            }
            if (client.player != null) client.player.displayClientMessage(Component.literal(payload.message()), true);
            return;
        }
        if (client.screen instanceof RecipeManagerScreen screen) {
            screen.applySnapshot(payload);
        } else if (payload.open()) {
            client.setScreen(new RecipeManagerScreen(payload));
        }
    }

    public static void onEditor(EditorPayload payload) {
        Minecraft client = Minecraft.getInstance();
        if (client.screen instanceof RecipeManagerScreen screen) {
            client.setScreen(new RecipeEditorScreen(screen, payload.sourceId(), payload.json()));
        }
    }
}
