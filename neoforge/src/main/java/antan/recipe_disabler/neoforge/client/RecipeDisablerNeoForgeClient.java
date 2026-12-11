package antan.recipe_disabler.neoforge.client;

import antan.recipe_disabler.RecipeDisabler;
import antan.recipe_disabler.client.ClientKeys;
import antan.recipe_disabler.client.ClientNet;
import antan.recipe_disabler.client.ClientPackets;
import antan.recipe_disabler.client.RecipeDisablerClient;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

@Mod(value = RecipeDisabler.MOD_ID, dist = Dist.CLIENT)
public final class RecipeDisablerNeoForgeClient {

    public RecipeDisablerNeoForgeClient(IEventBus modEventBus) {
        RecipeDisablerClient.init();
        modEventBus.addListener(RegisterKeyMappingsEvent.class, event -> event.register(ClientKeys.OPEN));
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> ClientPackets.onTick(Minecraft.getInstance()));
        ClientNet.setSender(payload -> {
            try {
                PacketDistributor.sendToServer(payload);
            } catch (RuntimeException e) {
                RecipeDisabler.LOGGER.debug("Unable to send payload to the server", e);
            }
        });
    }
}
