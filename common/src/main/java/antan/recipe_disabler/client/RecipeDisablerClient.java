package antan.recipe_disabler.client;

import antan.recipe_disabler.RecipeDisabler;
import antan.recipe_disabler.ServerEvents;

public final class RecipeDisablerClient {
    private static boolean initialized;

    private RecipeDisablerClient() {
    }

    public static synchronized void init() {
        if (initialized) return;
        initialized = true;
        RecipeDisabler.LOGGER.debug("Initializing recipe disabler client");
        Runtime.getRuntime().addShutdownHook(new Thread(ServerEvents::saveOnStop, "recipedisabler-save"));
    }
}
