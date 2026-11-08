package net.dvmn2.placeablemodelplugin.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import net.dvmn2.placeablemodelplugin.Lang;
import net.dvmn2.placeablemodelplugin.Permissions;
import net.dvmn2.placeablemodelplugin.PlaceableModelPlugin;
import net.dvmn2.placeablemodelplugin.command.EntryInfo.Line;
import net.dvmn2.placeablemodelplugin.config.DefinitionRegistry;
import net.dvmn2.placeablemodelplugin.config.DefinitionType;
import net.dvmn2.placeablemodelplugin.config.PlaceableDefinition;
import net.dvmn2.placeablemodelplugin.storage.EditOutcome;
import net.dvmn2.placeablemodelplugin.storage.EditResult;
import net.dvmn2.placeablemodelplugin.storage.ModelEntryStore;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Brigadier command {@code /placeablemodel} (alias {@code /pmodel}).
 * <pre>
 * /placeablemodel reload                                      placeablemodel.reload
 * /placeablemodel list [&lt;type&gt;]                               placeablemodel.config
 * /placeablemodel info hand|&lt;type&gt; &lt;match&gt;                    placeablemodel.config
 * /placeablemodel add hand [&lt;type&gt;]                           placeablemodel.config
 * /placeablemodel add &lt;type&gt; &lt;match&gt;                          placeablemodel.config
 * /placeablemodel remove hand|&lt;type&gt; &lt;match&gt;                  placeablemodel.config
 * /placeablemodel set hand|&lt;type&gt; &lt;match&gt; &lt;param&gt; &lt;value&gt;     placeablemodel.config
 * /placeablemodel unset hand|&lt;type&gt; &lt;match&gt; &lt;param&gt;          placeablemodel.config
 * </pre>
 * {@code <type>} is one of the four config lists; {@code hand} takes the match value from the item in the
 * executor's main hand ({@code add hand} uses {@code custom-model-data}, that is the first string of
 * {@code custom_model_data}, unless a type is given). {@code <param>} is a literal from {@link EntryParameter}.
 * Edits touch only the entries stored in {@code models.yml}; entries of {@code config.yml} are read-only here.
 * Main thread only.
 */
public final class PlaceableModelCommand {

    public static final String LABEL = "placeablemodel";

    private static final String ARG_MATCH = "match";
    private static final String ARG_VALUE = "value";
    private static final String LITERAL_HAND = "hand";
    private static final String CONFIG_FILE_NAME = "config.yml";
    private static final DefinitionType DEFAULT_HAND_TYPE = DefinitionType.CUSTOM_MODEL_DATA;
    /** Maximum number of entries printed by one {@code list} command. */
    private static final int MAX_LIST_LINES = 50;
    /** Maximum number of validation problems printed after a rejected value. */
    private static final int MAX_PROBLEMS_SHOWN = 5;

    /** Adds the leaf nodes of one subcommand under a {@code hand} or {@code <match>} node. */
    @FunctionalInterface
    private interface Attach {

        /** @param type the list the node belongs to, null under {@code hand} */
        void to(ArgumentBuilder<CommandSourceStack, ?> parent, @Nullable DefinitionType type);
    }

    /** Entry addressed by a command: the list and the normalized match value. */
    private record Target(DefinitionType type, String match) {
    }

    private final PlaceableModelPlugin plugin;
    private final Supplier<DefinitionRegistry> registry;
    private final ModelEntryStore store;

    public PlaceableModelCommand(PlaceableModelPlugin plugin, Supplier<DefinitionRegistry> registry,
                                 ModelEntryStore store) {
        this.plugin = plugin;
        this.registry = registry;
        this.store = store;
    }

    /** Builds the command tree. */
    public LiteralCommandNode<CommandSourceStack> build() {
        return Commands.literal(LABEL)
                .requires(source -> source.getSender().hasPermission(Permissions.RELOAD)
                        || source.getSender().hasPermission(Permissions.CONFIG))
                .executes(this::usage)
                .then(Commands.literal("reload")
                        .requires(source -> source.getSender().hasPermission(Permissions.RELOAD))
                        .executes(this::reload))
                .then(buildList())
                .then(buildInfo())
                .then(buildAdd())
                .then(buildRemove())
                .then(buildSet())
                .then(buildUnset())
                .build();
    }

    // ---------- Tree ----------

    private LiteralArgumentBuilder<CommandSourceStack> buildList() {
        LiteralArgumentBuilder<CommandSourceStack> list = configLiteral("list").executes(ctx -> list(ctx, null));
        for (DefinitionType type : DefinitionType.values()) {
            list.then(Commands.literal(type.getConfigKey()).executes(ctx -> list(ctx, type)));
        }
        return list;
    }

    private LiteralArgumentBuilder<CommandSourceStack> buildInfo() {
        return targeted("info", (parent, type) -> parent.executes(ctx -> info(ctx, type)), this::registryMatches);
    }

    private LiteralArgumentBuilder<CommandSourceStack> buildAdd() {
        LiteralArgumentBuilder<CommandSourceStack> hand = Commands.literal(LITERAL_HAND)
                .executes(ctx -> addFromHand(ctx, DEFAULT_HAND_TYPE));
        LiteralArgumentBuilder<CommandSourceStack> add = configLiteral("add");
        for (DefinitionType type : DefinitionType.values()) {
            hand.then(Commands.literal(type.getConfigKey()).executes(ctx -> addFromHand(ctx, type)));
            add.then(Commands.literal(type.getConfigKey())
                    .then(matchArgument(type, this::registryMatches).executes(ctx -> addByMatch(ctx, type))));
        }
        return add.then(hand);
    }

    private LiteralArgumentBuilder<CommandSourceStack> buildRemove() {
        return targeted("remove", (parent, type) -> parent.executes(ctx -> remove(ctx, type)), this::storeMatches);
    }

    private LiteralArgumentBuilder<CommandSourceStack> buildSet() {
        return targeted("set", (parent, type) -> {
            for (EntryParameter parameter : EntryParameter.values()) {
                parent.then(Commands.literal(parameter.getPath())
                        .then(Commands.argument(ARG_VALUE, StringArgumentType.greedyString())
                                .suggests((ctx, builder) -> suggest(builder, parameter.suggestions(), false))
                                .executes(ctx -> set(ctx, type, parameter))));
            }
        }, this::storeMatches);
    }

    private LiteralArgumentBuilder<CommandSourceStack> buildUnset() {
        return targeted("unset", (parent, type) -> {
            for (EntryParameter parameter : EntryParameter.values()) {
                parent.then(Commands.literal(parameter.getPath()).executes(ctx -> unset(ctx, type, parameter)));
            }
        }, this::storeMatches);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> configLiteral(String name) {
        return Commands.literal(name)
                .requires(source -> source.getSender().hasPermission(Permissions.CONFIG));
    }

    /** Builds {@code <name> hand ...} and {@code <name> <type> <match> ...} with the leaves from {@code attach}. */
    private LiteralArgumentBuilder<CommandSourceStack> targeted(
            String name, Attach attach, Function<DefinitionType, Collection<String>> matches) {
        LiteralArgumentBuilder<CommandSourceStack> root = configLiteral(name);
        LiteralArgumentBuilder<CommandSourceStack> hand = Commands.literal(LITERAL_HAND);
        attach.to(hand, null);
        root.then(hand);
        for (DefinitionType type : DefinitionType.values()) {
            RequiredArgumentBuilder<CommandSourceStack, ?> match = matchArgument(type, matches);
            attach.to(match, type);
            root.then(Commands.literal(type.getConfigKey()).then(match));
        }
        return root;
    }

    private static RequiredArgumentBuilder<CommandSourceStack, ?> matchArgument(
            DefinitionType type, Function<DefinitionType, Collection<String>> matches) {
        // Identifiers contain ':', which an unquoted string argument cannot hold, so they get a key argument.
        ArgumentType<?> argumentType = switch (type) {
            case ITEM_MODEL, EQUIPABLE -> ArgumentTypes.key();
            case CUSTOM_MODEL_DATA, RENAME -> StringArgumentType.string();
        };
        boolean quote = type == DefinitionType.CUSTOM_MODEL_DATA || type == DefinitionType.RENAME;
        return Commands.argument(ARG_MATCH, argumentType)
                .suggests((ctx, builder) -> suggest(builder, matches.apply(type), quote));
    }

    private static String readMatch(CommandContext<CommandSourceStack> ctx, DefinitionType type) {
        return switch (type) {
            case ITEM_MODEL, EQUIPABLE -> ctx.getArgument(ARG_MATCH, Key.class).asString();
            case CUSTOM_MODEL_DATA, RENAME -> StringArgumentType.getString(ctx, ARG_MATCH);
        };
    }

    // ---------- Suggestions ----------

    private Collection<String> storeMatches(DefinitionType type) {
        return store.matches(type);
    }

    private Collection<String> registryMatches(DefinitionType type) {
        return registry.get().matches(type);
    }

    private static CompletableFuture<Suggestions> suggest(SuggestionsBuilder builder, Collection<String> candidates,
                                                          boolean quoteIfNeeded) {
        String remaining = builder.getRemaining().toLowerCase(Locale.ROOT);
        for (String candidate : candidates) {
            String text = quoteIfNeeded ? quoteIfNeeded(candidate) : candidate;
            if (text.toLowerCase(Locale.ROOT).startsWith(remaining)
                    || candidate.toLowerCase(Locale.ROOT).startsWith(remaining)) {
                builder.suggest(text);
            }
        }
        return builder.buildFuture();
    }

    private static String quoteIfNeeded(String value) {
        if (value.matches("[A-Za-z0-9_.+-]+")) {
            return value;
        }
        return '"' + value.replace("\\", "\\\\").replace("\"", "\\\"") + '"';
    }

    // ---------- Executors ----------

    private int usage(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        sender.sendMessage(Lang.get(Lang.Key.USAGE, sender));
        return Command.SINGLE_SUCCESS;
    }

    private int reload(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        plugin.reloadAll();
        sender.sendMessage(Lang.get(Lang.Key.RELOADED, sender,
                Placeholder.unparsed("count", String.valueOf(registry.get().size()))));
        return Command.SINGLE_SUCCESS;
    }

    private int list(CommandContext<CommandSourceStack> ctx, @Nullable DefinitionType only) {
        CommandSender sender = ctx.getSource().getSender();
        DefinitionRegistry current = registry.get();
        int printed = 0;
        int hidden = 0;
        boolean any = false;
        for (DefinitionType type : DefinitionType.values()) {
            Set<String> all = current.matches(type);
            if ((only != null && only != type) || all.isEmpty()) {
                continue;
            }
            any = true;
            sender.sendMessage(Lang.get(Lang.Key.LIST_HEADER, sender,
                    Placeholder.unparsed("type", type.getConfigKey()),
                    Placeholder.unparsed("count", String.valueOf(all.size()))));
            Set<String> managed = store.matches(type);
            for (String match : all) {
                if (printed >= MAX_LIST_LINES) {
                    hidden++;
                    continue;
                }
                sender.sendMessage(Lang.get(Lang.Key.LIST_LINE, sender,
                        Placeholder.unparsed("match", match),
                        Placeholder.unparsed("source",
                                managed.contains(match) ? ModelEntryStore.FILE_NAME : CONFIG_FILE_NAME)));
                printed++;
            }
        }
        if (!any) {
            sender.sendMessage(Lang.get(Lang.Key.LIST_EMPTY, sender));
        } else if (hidden > 0) {
            sender.sendMessage(Lang.get(Lang.Key.LIST_MORE, sender,
                    Placeholder.unparsed("count", String.valueOf(hidden))));
        }
        return Command.SINGLE_SUCCESS;
    }

    private int info(CommandContext<CommandSourceStack> ctx, @Nullable DefinitionType type) {
        CommandSender sender = ctx.getSource().getSender();
        PlaceableDefinition def;
        if (type == null) {
            ItemStack held = heldItem(ctx);
            if (held == null) {
                return 0;
            }
            def = registry.get().find(held);
        } else {
            String match = type.normalizeMatch(readMatch(ctx, type));
            def = match == null ? null : registry.get().get(type, match);
        }
        if (def == null) {
            sender.sendMessage(Lang.get(Lang.Key.INFO_NOT_FOUND, sender));
            return 0;
        }
        boolean managed = def.values().stream().anyMatch(value -> store.has(def.type(), value));
        sender.sendMessage(Lang.get(Lang.Key.INFO_HEADER, sender,
                Placeholder.unparsed("type", def.type().getConfigKey()),
                Placeholder.unparsed("match", String.join(", ", new TreeSet<>(def.values()))),
                Placeholder.unparsed("source", managed ? ModelEntryStore.FILE_NAME : CONFIG_FILE_NAME)));
        for (Line line : EntryInfo.describe(def)) {
            sender.sendMessage(Lang.get(Lang.Key.INFO_LINE, sender,
                    Placeholder.unparsed("name", line.name()),
                    Placeholder.unparsed("value", line.value())));
        }
        return Command.SINGLE_SUCCESS;
    }

    private int addFromHand(CommandContext<CommandSourceStack> ctx, DefinitionType type) {
        CommandSender sender = ctx.getSource().getSender();
        ItemStack held = heldItem(ctx);
        if (held == null) {
            return 0;
        }
        String match = DefinitionRegistry.extractMatch(type, held);
        if (match == null) {
            sender.sendMessage(Lang.get(Lang.Key.HAND_NO_VALUE, sender,
                    Placeholder.unparsed("type", type.getConfigKey())));
            return 0;
        }
        return addEntry(sender, new Target(type, match));
    }

    private int addByMatch(CommandContext<CommandSourceStack> ctx, DefinitionType type) {
        Target target = resolveExplicit(ctx, type);
        return target == null ? 0 : addEntry(ctx.getSource().getSender(), target);
    }

    private int addEntry(CommandSender sender, Target target) {
        if (!store.has(target.type(), target.match())
                && registry.get().get(target.type(), target.match()) != null) {
            sender.sendMessage(Lang.get(Lang.Key.ENTRY_IN_CONFIG, sender, resolvers(target)));
            return 0;
        }
        EditOutcome outcome = store.add(target.type(), target.match(), plugin.getConfig());
        return finish(sender, outcome, target, Lang.Key.ENTRY_ADDED);
    }

    private int remove(CommandContext<CommandSourceStack> ctx, @Nullable DefinitionType type) {
        Target target = resolveManaged(ctx, type);
        if (target == null) {
            return 0;
        }
        EditOutcome outcome = store.remove(target.type(), target.match());
        return finish(ctx.getSource().getSender(), outcome, target, Lang.Key.ENTRY_REMOVED);
    }

    private int set(CommandContext<CommandSourceStack> ctx, @Nullable DefinitionType type,
                    EntryParameter parameter) {
        CommandSender sender = ctx.getSource().getSender();
        Target target = resolveManaged(ctx, type);
        if (target == null) {
            return 0;
        }
        String text = StringArgumentType.getString(ctx, ARG_VALUE).trim();
        Object value = parameter.parse(text);
        if (value == null) {
            sender.sendMessage(Lang.get(Lang.Key.VALUE_UNPARSEABLE, sender,
                    Placeholder.unparsed("param", parameter.getPath()),
                    Placeholder.unparsed("expected", parameter.getKind().getSyntax())));
            return 0;
        }
        EditOutcome outcome = store.set(target.type(), target.match(), parameter.getPath(), value,
                plugin.getConfig());
        return finish(sender, outcome, target, Lang.Key.PARAMETER_SET,
                Placeholder.unparsed("param", parameter.getPath()),
                Placeholder.unparsed("value", text));
    }

    private int unset(CommandContext<CommandSourceStack> ctx, @Nullable DefinitionType type,
                      EntryParameter parameter) {
        Target target = resolveManaged(ctx, type);
        if (target == null) {
            return 0;
        }
        EditOutcome outcome = store.unset(target.type(), target.match(), parameter.getPath());
        return finish(ctx.getSource().getSender(), outcome, target, Lang.Key.PARAMETER_UNSET,
                Placeholder.unparsed("param", parameter.getPath()));
    }

    // ---------- Helpers ----------

    /** Applies a successful edit to the live registry and reports every outcome to the sender. */
    private int finish(CommandSender sender, EditOutcome outcome, Target target, Lang.Key success,
                       TagResolver... extra) {
        TagResolver[] resolvers = resolvers(target, extra);
        if (outcome.result() == EditResult.SUCCESS) {
            plugin.rebuildRegistry();
            sender.sendMessage(Lang.get(success, sender, resolvers));
            return Command.SINGLE_SUCCESS;
        }
        switch (outcome.result()) {
            case ALREADY_EXISTS -> sender.sendMessage(Lang.get(Lang.Key.ENTRY_EXISTS, sender, resolvers));
            case NOT_FOUND -> sender.sendMessage(Lang.get(Lang.Key.ENTRY_NOT_FOUND, sender, resolvers));
            case PARAMETER_NOT_SET -> sender.sendMessage(Lang.get(Lang.Key.PARAMETER_NOT_SET, sender, resolvers));
            case INVALID_VALUE -> sendProblems(sender, outcome.problems());
            case STORE_UNAVAILABLE -> sender.sendMessage(Lang.get(Lang.Key.STORE_UNAVAILABLE, sender, resolvers));
            case SAVE_FAILED -> sender.sendMessage(Lang.get(Lang.Key.SAVE_FAILED, sender, resolvers));
            case SUCCESS -> {
                // Handled above.
            }
        }
        return 0;
    }

    private static void sendProblems(CommandSender sender, List<String> problems) {
        sender.sendMessage(Lang.get(Lang.Key.ENTRY_INVALID, sender));
        for (int i = 0; i < problems.size() && i < MAX_PROBLEMS_SHOWN; i++) {
            sender.sendMessage(Lang.get(Lang.Key.PROBLEM_LINE, sender,
                    Placeholder.unparsed("problem", problems.get(i))));
        }
    }

    private static TagResolver[] resolvers(Target target, TagResolver... extra) {
        List<TagResolver> all = new ArrayList<>();
        all.add(Placeholder.unparsed("type", target.type().getConfigKey()));
        all.add(Placeholder.unparsed("match", target.match()));
        all.add(Placeholder.unparsed("file", ModelEntryStore.FILE_NAME));
        all.addAll(List.of(extra));
        return all.toArray(TagResolver[]::new);
    }

    /** Resolves the target of an edit; sends the reason and returns null when there is none. */
    private @Nullable Target resolveManaged(CommandContext<CommandSourceStack> ctx, @Nullable DefinitionType type) {
        if (type != null) {
            return resolveExplicit(ctx, type);
        }
        CommandSender sender = ctx.getSource().getSender();
        ItemStack held = heldItem(ctx);
        if (held == null) {
            return null;
        }
        for (DefinitionType candidate : DefinitionType.values()) {
            String match = DefinitionRegistry.extractMatch(candidate, held);
            if (match != null && store.has(candidate, match)) {
                return new Target(candidate, match);
            }
        }
        // Not in models.yml: either defined in config.yml (read-only here) or not configured at all.
        sender.sendMessage(Lang.get(registry.get().find(held) != null
                ? Lang.Key.HAND_READ_ONLY
                : Lang.Key.HAND_NOT_CONFIGURED, sender));
        return null;
    }

    private @Nullable Target resolveExplicit(CommandContext<CommandSourceStack> ctx, DefinitionType type) {
        CommandSender sender = ctx.getSource().getSender();
        String raw = readMatch(ctx, type);
        String match = type.normalizeMatch(raw);
        if (match == null) {
            sender.sendMessage(Lang.get(Lang.Key.INVALID_MATCH, sender,
                    Placeholder.unparsed("type", type.getConfigKey()),
                    Placeholder.unparsed("match", raw)));
            return null;
        }
        return new Target(type, match);
    }

    /** Returns the item in the executor's main hand; sends the reason and returns null when there is none. */
    private static @Nullable ItemStack heldItem(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        if (!(ctx.getSource().getExecutor() instanceof Player player)) {
            sender.sendMessage(Lang.get(Lang.Key.ONLY_PLAYERS, sender));
            return null;
        }
        ItemStack held = player.getInventory().getItemInMainHand();
        if (held.getType().isAir()) {
            sender.sendMessage(Lang.get(Lang.Key.EMPTY_HAND, sender));
            return null;
        }
        return held;
    }
}
