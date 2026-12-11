package antan.recipe_disabler;

import antan.recipe_disabler.config.ConfigManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class RecipeDisabler {
    public static final String MOD_ID = "recipe_disabler";
    public static final Logger LOGGER = LoggerFactory.getLogger("recipedisabler");

    private static boolean initialized;

    private RecipeDisabler() {
    }

    public static synchronized void init() {
        if (initialized) return;
        initialized = true;
        LOGGER.info("Initializing recipe disabler mod on {}", Services.PLATFORM.loaderName());
        ConfigManager.init();
    }
}
