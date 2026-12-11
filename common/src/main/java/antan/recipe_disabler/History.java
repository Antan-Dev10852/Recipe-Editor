package antan.recipe_disabler;

import antan.recipe_disabler.config.ConfigManager;
import antan.recipe_disabler.config.ConfigOption;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Optional;

public final class History {
    public record Entry(long time, String actor, String action, String target) {
        public String line() {
            return Instant.ofEpochMilli(time) + " " + actor + " " + action + " " + target;
        }
    }

    private static final String LOG_FILE = "recipeDisable_history.log";
    private static final int LOG_LIMIT = 1000;
    private static final Deque<Entry> UNDO = new ArrayDeque<>();
    private static final List<Entry> LOG = new ArrayList<>();

    private History() {
    }

    public static synchronized void record(String actor, String action, String target, boolean undoable) {
        ConfigManager config = ConfigManager.get();
        Entry entry = new Entry(System.currentTimeMillis(), actor, action, target);
        LOG.add(entry);
        while (LOG.size() > LOG_LIMIT) LOG.remove(0);
        if (undoable) {
            UNDO.push(entry);
            int limit = Math.max(1, config.integer(ConfigOption.UNDO_LIMIT));
            while (UNDO.size() > limit) UNDO.removeLast();
        }
        if (config.bool(ConfigOption.AUDIT_LOG)) {
            Path file = Services.PLATFORM.configDir().resolve(LOG_FILE);
            try {
                Files.writeString(file, entry.line() + System.lineSeparator(), StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException e) {
                RecipeDisabler.LOGGER.warn("Unable to append to {}", file, e);
            }
        }
    }

    public static synchronized Optional<Entry> popUndo() {
        return UNDO.isEmpty() ? Optional.empty() : Optional.of(UNDO.pop());
    }

    public static synchronized List<String> lines() {
        List<String> out = new ArrayList<>();
        for (Entry entry : LOG) {
            out.add(entry.line());
        }
        Collections.reverse(out);
        return out;
    }
}
