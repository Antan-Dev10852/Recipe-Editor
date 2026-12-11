package antan.recipe_disabler.command;

import antan.recipe_disabler.History;
import antan.recipe_disabler.Operations;
import antan.recipe_disabler.config.ConfigManager;
import antan.recipe_disabler.config.ConfigOption;
import antan.recipe_disabler.network.ServerActions;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Supplier;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

public final class DisablerCommand {
    private static final String TARGET_ARGUMENT = "target";
    private static final String PAGE_ARGUMENT = "page";
    private static final String KEY_ARGUMENT = "key";
    private static final String VALUE_ARGUMENT = "value";
    private static final String NAME_ARGUMENT = "name";

    @FunctionalInterface
    private interface TargetOperation {
        Operations.Result run(MinecraftServer server, String actor, String target);
    }

    private static final SuggestionProvider<CommandSourceStack> RECIPE_IDS = (context, builder) ->
            SharedSuggestionProvider.suggest(
                    context.getSource().getServer().getRecipeManager().getRecipeIds().map(ResourceLocation::toString), builder);
    private static final SuggestionProvider<CommandSourceStack> DISABLED_TEMPLATES = (context, builder) ->
            SharedSuggestionProvider.suggest(ConfigManager.get().disabled(), builder);
    private static final SuggestionProvider<CommandSourceStack> KEPT_TEMPLATES = (context, builder) ->
            SharedSuggestionProvider.suggest(ConfigManager.get().kept(), builder);
    private static final SuggestionProvider<CommandSourceStack> CUSTOM_NAMES = (context, builder) ->
            SharedSuggestionProvider.suggest(ConfigManager.get().customRecipes().keySet(), builder);
    private static final SuggestionProvider<CommandSourceStack> OPTION_KEYS = (context, builder) ->
            SharedSuggestionProvider.suggest(Arrays.stream(ConfigOption.values()).map(ConfigOption::key), builder);
    private static final SuggestionProvider<CommandSourceStack> SCOPES = (context, builder) ->
            SharedSuggestionProvider.suggest(List.of(ConfigManager.SCOPE_GLOBAL, ConfigManager.SCOPE_WORLD), builder);

    private DisablerCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        ConfigManager config = ConfigManager.get();
        String root = config.string(ConfigOption.COMMAND_NAME).trim();
        if (root.isEmpty() || root.contains(" ")) root = "recipes";

        LiteralArgumentBuilder<CommandSourceStack> list = literal("list")
                .then(listNode("disabled", () -> ConfigManager.get().disabled(),
                        "Disabled templates", "There are currently no disabled templates"))
                .then(listNode("kept", () -> ConfigManager.get().kept(),
                        "Kept templates", "There are currently no kept templates"))
                .then(listNode("custom", () -> ConfigManager.get().customIds(),
                        "Custom recipes", "There are currently no custom recipes"))
                .then(literal("resources")
                        .then(listNode("disabled", () -> ConfigManager.get().disabledResources(),
                                "Disabled resources", "There are currently no disabled resources"))
                        .then(listNode("kept", () -> ConfigManager.get().keptResources(),
                                "Kept resources", "There are currently no kept resources")));

        LiteralArgumentBuilder<CommandSourceStack> configNode = literal("config")
                .then(literal("list").executes(DisablerCommand::configList))
                .then(literal("get").then(argument(KEY_ARGUMENT, StringArgumentType.word())
                        .suggests(OPTION_KEYS).executes(DisablerCommand::configGet)))
                .then(literal("set").then(argument(KEY_ARGUMENT, StringArgumentType.word())
                        .suggests(OPTION_KEYS)
                        .then(argument(VALUE_ARGUMENT, StringArgumentType.greedyString())
                                .executes(DisablerCommand::configSet))));

        LiteralArgumentBuilder<CommandSourceStack> custom = literal("custom")
                .then(literal("list").executes(context -> showList(context,
                        ConfigManager.get().customIds(), "Custom recipes",
                        "There are currently no custom recipes", 1)))
                .then(literal("remove").then(argument(NAME_ARGUMENT, StringArgumentType.greedyString())
                        .suggests(CUSTOM_NAMES).executes(context -> report(context, Operations.removeCustom(
                                context.getSource().getServer(), actor(context),
                                StringArgumentType.getString(context, NAME_ARGUMENT))))));

        LiteralArgumentBuilder<CommandSourceStack> export = literal("export")
                .executes(DisablerCommand::exportString)
                .then(literal("file").then(argument(NAME_ARGUMENT, StringArgumentType.word())
                        .executes(context -> report(context,
                                Operations.exportFile(StringArgumentType.getString(context, NAME_ARGUMENT))))));

        LiteralArgumentBuilder<CommandSourceStack> importNode = literal("import")
                .then(literal("string").then(argument(VALUE_ARGUMENT, StringArgumentType.greedyString())
                        .executes(context -> report(context, Operations.importString(
                                context.getSource().getServer(), actor(context),
                                StringArgumentType.getString(context, VALUE_ARGUMENT))))))
                .then(literal("file").then(argument(NAME_ARGUMENT, StringArgumentType.word())
                        .executes(context -> report(context, Operations.importFile(
                                context.getSource().getServer(), actor(context),
                                StringArgumentType.getString(context, NAME_ARGUMENT))))));

        dispatcher.register(literal(root)
                .requires(DisablerCommand::hasPermission)
                .then(targetNode("disable", RECIPE_IDS, Operations::disable))
                .then(targetNode("enable", DISABLED_TEMPLATES, Operations::enable))
                .then(targetNode("keep", RECIPE_IDS, Operations::keep))
                .then(targetNode("unkeep", KEPT_TEMPLATES, Operations::unkeep))
                .then(targetNode("preview", RECIPE_IDS, (server, actor, target) -> Operations.preview(server, target)))
                .then(list)
                .then(configNode)
                .then(custom)
                .then(export)
                .then(importNode)
                .then(literal("scope").then(argument(VALUE_ARGUMENT, StringArgumentType.word())
                        .suggests(SCOPES).executes(context -> report(context,
                                Operations.setScope(StringArgumentType.getString(context, VALUE_ARGUMENT))))))
                .then(literal("undo").executes(context -> report(context,
                        Operations.undo(context.getSource().getServer()))))
                .then(literal("history")
                        .executes(context -> showList(context, History.lines(), "History",
                                "There is no history yet", 1, false))
                        .then(argument(PAGE_ARGUMENT, IntegerArgumentType.integer(1))
                                .executes(context -> showList(context, History.lines(), "History",
                                        "There is no history yet",
                                        IntegerArgumentType.getInteger(context, PAGE_ARGUMENT), false))))
                .then(literal("gui").executes(context -> {
                    ServerActions.open(context.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(literal("apply").executes(context -> report(context,
                        Operations.apply(context.getSource().getServer()))))
                .then(literal("reload").executes(context -> report(context,
                        Operations.reloadAll(context.getSource().getServer()))))
                .then(literal("save").executes(context -> report(context, Operations.save()))));
    }

    private static boolean hasPermission(CommandSourceStack source) {
        int level = ConfigManager.get().integer(ConfigOption.COMMAND_PERMISSION_LEVEL);
        if (level < 0) level = source.getServer().getOperatorUserPermissionLevel();
        return source.hasPermission(level);
    }

    private static String actor(CommandContext<CommandSourceStack> context) {
        return context.getSource().getTextName();
    }

    private static LiteralArgumentBuilder<CommandSourceStack> targetNode(
            String name, SuggestionProvider<CommandSourceStack> suggestions, TargetOperation operation) {
        return literal(name).then(argument(TARGET_ARGUMENT, StringArgumentType.greedyString())
                .suggests(suggestions)
                .executes(context -> report(context, operation.run(
                        context.getSource().getServer(), actor(context),
                        StringArgumentType.getString(context, TARGET_ARGUMENT).trim().toLowerCase(Locale.ROOT)))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> listNode(
            String name, Supplier<List<String>> source, String title, String empty) {
        return literal(name)
                .executes(context -> showList(context, source.get(), title, empty, 1))
                .then(argument(PAGE_ARGUMENT, IntegerArgumentType.integer(1))
                        .executes(context -> showList(context, source.get(), title, empty,
                                IntegerArgumentType.getInteger(context, PAGE_ARGUMENT))));
    }

    private static void feedback(CommandContext<CommandSourceStack> context, String message, boolean broadcast) {
        boolean allowed = broadcast && ConfigManager.get().bool(ConfigOption.BROADCAST_COMMAND_FEEDBACK);
        context.getSource().sendSuccess(() -> Component.literal(message), allowed);
    }

    private static void error(CommandContext<CommandSourceStack> context, String message) {
        context.getSource().sendFailure(Component.literal(message));
    }

    private static int report(CommandContext<CommandSourceStack> context, Operations.Result result) {
        if (result.ok()) {
            feedback(context, result.message(), true);
            return 1;
        }
        error(context, result.message());
        return 0;
    }

    private static int exportString(CommandContext<CommandSourceStack> context) {
        String data = Operations.exportString();
        context.getSource().sendSuccess(() -> Component.literal("Export string (" + data.length() + " chars): ")
                .append(Component.literal("[click to copy]").withStyle(style -> style.withClickEvent(
                        new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, data)))), false);
        return 1;
    }

    private static int configList(CommandContext<CommandSourceStack> context) {
        ConfigManager config = ConfigManager.get();
        StringBuilder out = new StringBuilder("Options:");
        for (ConfigOption option : ConfigOption.values()) {
            out.append("\n  - ").append(option.key()).append(" = ").append(config.value(option))
                    .append(" (").append(option.typeName()).append(")");
        }
        feedback(context, out.toString(), false);
        return 1;
    }

    private static Optional<ConfigOption> option(CommandContext<CommandSourceStack> context) {
        String key = StringArgumentType.getString(context, KEY_ARGUMENT);
        Optional<ConfigOption> option = ConfigOption.byKey(key);
        if (option.isEmpty()) error(context, String.format("Unknown option %s", key));
        return option;
    }

    private static int configGet(CommandContext<CommandSourceStack> context) {
        Optional<ConfigOption> option = option(context);
        if (option.isEmpty()) return 0;
        feedback(context, String.format("%s = %s (%s)", option.get().key(),
                ConfigManager.get().value(option.get()), option.get().typeName()), false);
        return 1;
    }

    private static int minimum(ConfigOption option) {
        switch (option) {
            case COMMAND_PERMISSION_LEVEL:
            case GUI_PERMISSION_LEVEL:
                return -1;
            case LIST_PAGE_SIZE:
            case UNDO_LIMIT:
            case GUI_CONFIRM_THRESHOLD:
                return 1;
            default:
                return 0;
        }
    }

    private static int configSet(CommandContext<CommandSourceStack> context) {
        Optional<ConfigOption> option = option(context);
        if (option.isEmpty()) return 0;
        String raw = StringArgumentType.getString(context, VALUE_ARGUMENT);
        if (option.get() == ConfigOption.EDIT_SCOPE) {
            return report(context, Operations.setScope(raw));
        }
        Optional<Object> value = option.get().parse(raw);
        if (value.isEmpty()) {
            error(context, String.format("Invalid %s value %s for %s",
                    option.get().typeName(), raw, option.get().key()));
            return 0;
        }
        if (option.get().isInteger()) {
            int number = (Integer) value.get();
            boolean permission = option.get() == ConfigOption.COMMAND_PERMISSION_LEVEL
                    || option.get() == ConfigOption.GUI_PERMISSION_LEVEL;
            if (number < minimum(option.get()) || (permission && number > 4)) {
                error(context, String.format("%s is out of range", option.get().key()));
                return 0;
            }
        }
        boolean changed = ConfigManager.get().set(option.get(), value.get());
        String suffix = option.get() == ConfigOption.COMMAND_NAME ? ", effective after a restart" : "";
        feedback(context, String.format("%s %s = %s%s", changed ? "Set" : "Unchanged",
                option.get().key(), value.get(), suffix), true);
        return 1;
    }

    private static int showList(CommandContext<CommandSourceStack> context, List<String> entries,
                                String title, String empty, int page) {
        return showList(context, entries, title, empty, page, true);
    }

    private static int showList(CommandContext<CommandSourceStack> context, List<String> entries,
                                String title, String empty, int page, boolean sort) {
        if (entries.isEmpty()) {
            feedback(context, empty, false);
            return 0;
        }
        feedback(context, listView(entries, title, page, sort), false);
        return entries.size();
    }

    private static String listView(List<String> source, String title, int requested, boolean sort) {
        int pageSize = ConfigManager.get().pageSize();
        List<String> sorted = new ArrayList<>(source);
        if (sort) sorted.sort(String::compareTo);
        int max = Math.max(1, (int) Math.ceil(sorted.size() / (double) pageSize));
        int page = requested;
        StringBuilder out = new StringBuilder();
        if (page > max) {
            out.append(String.format("Page %d over maximum page %d, falling back to page 1%n", page, max));
            page = 1;
        }
        out.append(String.format("%s, page %d out of %d", title, page, max));
        int from = (page - 1) * pageSize;
        int to = Math.min(page * pageSize, sorted.size());
        for (String entry : sorted.subList(from, to)) {
            out.append("\n  - ").append(entry);
        }
        return out.toString();
    }
}
