package antan.recipe_disabler.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

public final class ClientKeys {
    public static final KeyMapping OPEN = new KeyMapping(
            "key.recipe_disabler.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J,
            "key.categories.recipe_disabler");

    private ClientKeys() {
    }
}
