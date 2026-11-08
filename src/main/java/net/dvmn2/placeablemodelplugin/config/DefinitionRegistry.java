package net.dvmn2.placeablemodelplugin.config;

import net.dvmn2.placeablemodelplugin.config.PlaceableDefinition.SoundSpec;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

/**
 * Immutable index of all config entries, built from {@code config.yml} by {@link #parse}.
 * A reload builds a new instance and swaps the reference, so readers never see a half-built state.
 */
public final class DefinitionRegistry {

    private final Map<DefinitionType, Map<String, List<PlaceableDefinition>>> index;
    private final StackPickup defaultStackPickup;
    private final @Nullable SoundSpec defaultPickupSound;
    private final int size;

    DefinitionRegistry(
            Map<DefinitionType, Map<String, List<PlaceableDefinition>>> index,
            StackPickup defaultStackPickup,
            @Nullable SoundSpec defaultPickupSound,
            int size) {
        this.index = index;
        this.defaultStackPickup = defaultStackPickup;
        this.defaultPickupSound = defaultPickupSound;
        this.size = size;
    }

    /**
     * Parses the config entries and the command-managed entries; invalid entries are logged and skipped.
     * Entries of {@code config} come first, so they win when both sources match the same item.
     *
     * @param config       the plugin config, source of {@code defaults} and of the hand-written entries
     * @param modelEntries command-managed entries per type, in the same format as the config lists
     * @param modelsLabel  name of the file the managed entries come from, used in log messages
     * @param log          receives one warning per invalid value
     */
    public static DefinitionRegistry parse(ConfigurationSection config,
                                           Map<DefinitionType, List<Map<String, Object>>> modelEntries,
                                           String modelsLabel, Logger log) {
        return new DefinitionParser(config, log).parse(modelEntries, modelsLabel);
    }

    /**
     * Checks one raw entry with the same rules as {@link #parse}, without logging.
     *
     * @param config the plugin config, source of {@code defaults}
     * @param type   list the entry belongs to
     * @param entry  raw entry as it would be stored
     * @return problems found, each a log-style English sentence; empty when the entry is valid
     */
    public static List<String> validate(ConfigurationSection config, DefinitionType type,
                                        Map<String, Object> entry) {
        ProblemCollector collector = new ProblemCollector();
        Logger log = Logger.getAnonymousLogger();
        log.setUseParentHandlers(false);
        log.setLevel(Level.WARNING);
        log.addHandler(collector);
        new DefinitionParser(config, log).parseEntry(type, entry, "entry");
        return List.copyOf(collector.problems);
    }

    /**
     * Reads the value the item would be matched by for the given type.
     *
     * @return the match value, or null when the item has no such component
     */
    public static @Nullable String extractMatch(DefinitionType type, @Nullable ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return null;
        }
        return extract(type, item.getItemMeta());
    }

    /** Finds the entry matching the item, or null when the item is not a placeable model. */
    public @Nullable PlaceableDefinition find(@Nullable ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return null;
        }
        ItemMeta meta = item.getItemMeta();
        for (DefinitionType type : DefinitionType.values()) {
            String actual = extract(type, meta);
            if (actual == null) {
                continue;
            }
            List<PlaceableDefinition> candidates = index.get(type).get(actual);
            if (candidates == null) {
                continue;
            }
            for (PlaceableDefinition def : candidates) {
                if (def.baseItem() == null || def.baseItem() == item.getType()) {
                    return def;
                }
            }
        }
        return null;
    }

    /** Returns the first entry of the type with exactly this normalized match value, or null. */
    public @Nullable PlaceableDefinition get(DefinitionType type, String value) {
        List<PlaceableDefinition> candidates = index.get(type).get(value);
        return candidates == null || candidates.isEmpty() ? null : candidates.get(0);
    }

    /** All normalized match values of the type, sorted; the returned set is a read-only copy. */
    public Set<String> matches(DefinitionType type) {
        return Collections.unmodifiableSet(new TreeSet<>(index.get(type).keySet()));
    }

    /** Number of loaded entries. */
    public int size() {
        return size;
    }

    /** Stack pickup mode used when a stored item no longer matches any entry. */
    public StackPickup getDefaultStackPickup() {
        return defaultStackPickup;
    }

    /** Pickup sound used when a stored item no longer matches any entry, null for none. */
    public @Nullable SoundSpec getDefaultPickupSound() {
        return defaultPickupSound;
    }

    private static @Nullable String extract(DefinitionType type, ItemMeta meta) {
        return switch (type) {
            case CUSTOM_MODEL_DATA -> {
                if (!meta.hasCustomModelDataComponent()) {
                    yield null;
                }
                List<String> strings = meta.getCustomModelDataComponent().getStrings();
                yield strings.isEmpty() ? null : strings.get(0);
            }
            case ITEM_MODEL -> meta.hasItemModel() ? meta.getItemModel().toString() : null;
            case EQUIPABLE -> {
                if (!meta.hasEquippable()) {
                    yield null;
                }
                NamespacedKey model = meta.getEquippable().getModel();
                yield model == null ? null : model.toString();
            }
            case RENAME -> meta.hasDisplayName() && meta.displayName() != null
                    ? PlainTextComponentSerializer.plainText().serialize(meta.displayName())
                    : null;
        };
    }

    /** Collects the messages of a throwaway logger. */
    private static final class ProblemCollector extends Handler {

        private final List<String> problems = new ArrayList<>();

        @Override
        public void publish(LogRecord record) {
            problems.add(record.getMessage());
        }

        @Override
        public void flush() {
            // Nothing is buffered.
        }

        @Override
        public void close() {
            // Nothing to release.
        }
    }
}
