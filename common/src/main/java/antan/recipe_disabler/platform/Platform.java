package antan.recipe_disabler.platform;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

import java.nio.file.Path;

public interface Platform {
    String loaderName();

    Path configDir();

    boolean isDevelopmentEnvironment();

    void sendToPlayer(ServerPlayer player, CustomPacketPayload payload);
}
