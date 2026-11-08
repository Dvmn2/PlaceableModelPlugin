package net.dvmn2.placeablemodelplugin.storage;

import net.dvmn2.placeablemodelplugin.config.DefinitionRegistry;
import net.dvmn2.placeablemodelplugin.config.DefinitionType;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Entries managed by commands, kept in {@code models.yml} next to {@code config.yml}.
 * <p>
 * The file has the same four lists as {@code config.yml}, plus a {@code version} key:
 * <pre>
 * version: 1
 * custom-model-data:
 *   - match: chair_wood
 *     placement:
 *       stackable: true
 * </pre>
 * Entries are held as raw nested maps and are validated with {@link DefinitionRegistry#validate} before
 * every change. Each successful change is written to disk immediately and atomically; if the write fails,
 * the change is rolled back. When the file cannot be read, all edits are refused so that the unreadable
 * file is never overwritten.
 * <p>
 * Main thread only. Match values passed to the methods MUST already be normalized with
 * {@link DefinitionType#normalizeMatch}.
 */
public final class ModelEntryStore {

    /** Name of the data file inside the plugin's data folder. */
    public static final String FILE_NAME = "models.yml";

    private static final int FORMAT_VERSION = 1;
    private static final String KEY_VERSION = "version";
    private static final String KEY_MATCH = "match";
    private static final String PATH_SEPARATOR_REGEX = "\\.";

    private final Path file;
    private final Logger log;
    private final Map<DefinitionType, List<Map<String, Object>>> entries = new EnumMap<>(DefinitionType.class);
    private boolean loadFailed;

    public ModelEntryStore(Path dataFolder, Logger log) {
        this.file = dataFolder.resolve(FILE_NAME);
        this.log = log;
        for (DefinitionType type : DefinitionType.values()) {
            entries.put(type, new ArrayList<>());
        }
    }

    // ---------- Loading ----------

    /**
     * Reads {@code models.yml}, replacing the in-memory state. A missing file means no entries.
     * An unreadable file is reported and puts the store into the refusing state until the next successful load.
     */
    public void load() {
        loadFailed = false;
        for (DefinitionType type : DefinitionType.values()) {
            entries.put(type, new ArrayList<>());
        }
        if (!Files.exists(file)) {
            return;
        }
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file.toFile());
        } catch (IOException | InvalidConfigurationException ex) {
            loadFailed = true;
            log.log(Level.SEVERE, "Cannot read " + FILE_NAME + "; command edits are disabled until it is fixed "
                    + "and the plugin is reloaded", ex);
            return;
        }
        int version = yaml.getInt(KEY_VERSION, FORMAT_VERSION);
        if (version > FORMAT_VERSION) {
            log.warning(FILE_NAME + " has format version " + version + ", this plugin understands "
                    + FORMAT_VERSION + "; unknown data may be dropped on the next edit");
        }
        for (DefinitionType type : DefinitionType.values()) {
            List<Map<String, Object>> list = entries.get(type);
            for (Map<?, ?> raw : yaml.getMapList(type.getConfigKey())) {
                list.add(copyMap(raw));
            }
        }
    }

    // ---------- Reading ----------

    /** Returns a deep copy of all entries, safe to hand to the parser. */
    public Map<DefinitionType, List<Map<String, Object>>> snapshot() {
        Map<DefinitionType, List<Map<String, Object>>> copy = new EnumMap<>(DefinitionType.class);
        for (DefinitionType type : DefinitionType.values()) {
            List<Map<String, Object>> list = new ArrayList<>();
            for (Map<String, Object> entry : entries.get(type)) {
                list.add(copyMap(entry));
            }
            copy.put(type, list);
        }
        return copy;
    }

    /** Returns true when a managed entry of the type has this match value. */
    public boolean has(DefinitionType type, String match) {
        return indexOf(type, match) >= 0;
    }

    /** All match values of managed entries of the type, sorted; the returned set is a read-only copy. */
    public Set<String> matches(DefinitionType type) {
        Set<String> result = new TreeSet<>();
        for (Map<String, Object> entry : entries.get(type)) {
            for (Object value : matchValues(entry)) {
                @Nullable String normalized = value == null ? null : type.normalizeMatch(String.valueOf(value));
                if (normalized != null) {
                    result.add(normalized);
                }
            }
        }
        return Collections.unmodifiableSet(result);
    }

    // ---------- Editing ----------

    /**
     * Adds an empty entry (every value comes from {@code defaults}).
     *
     * @param config the plugin config, used for validation
     */
    public EditOutcome add(DefinitionType type, String match, ConfigurationSection config) {
        if (loadFailed) {
            return EditOutcome.of(EditResult.STORE_UNAVAILABLE);
        }
        if (has(type, match)) {
            return EditOutcome.of(EditResult.ALREADY_EXISTS);
        }
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put(KEY_MATCH, match);
        List<String> problems = DefinitionRegistry.validate(config, type, entry);
        if (!problems.isEmpty()) {
            return EditOutcome.invalid(problems);
        }
        List<Map<String, Object>> updated = new ArrayList<>(entries.get(type));
        updated.add(entry);
        return EditOutcome.of(commit(type, updated));
    }

    /** Removes the whole entry that has this match value. */
    public EditOutcome remove(DefinitionType type, String match) {
        if (loadFailed) {
            return EditOutcome.of(EditResult.STORE_UNAVAILABLE);
        }
        int index = indexOf(type, match);
        if (index < 0) {
            return EditOutcome.of(EditResult.NOT_FOUND);
        }
        List<Map<String, Object>> updated = new ArrayList<>(entries.get(type));
        updated.remove(index);
        return EditOutcome.of(commit(type, updated));
    }

    /**
     * Sets one parameter of an entry. The result is validated first; an invalid result changes nothing.
     *
     * @param path   dotted config path relative to the entry, e.g. {@code display.scale}
     * @param value  YAML-serializable value: Boolean, Number, String, or lists and maps of those
     * @param config the plugin config, used for validation
     */
    public EditOutcome set(DefinitionType type, String match, String path, Object value,
                           ConfigurationSection config) {
        if (loadFailed) {
            return EditOutcome.of(EditResult.STORE_UNAVAILABLE);
        }
        int index = indexOf(type, match);
        if (index < 0) {
            return EditOutcome.of(EditResult.NOT_FOUND);
        }
        Map<String, Object> candidate = copyMap(entries.get(type).get(index));
        putPath(candidate, path.split(PATH_SEPARATOR_REGEX), 0, value);
        List<String> problems = DefinitionRegistry.validate(config, type, candidate);
        if (!problems.isEmpty()) {
            return EditOutcome.invalid(problems);
        }
        List<Map<String, Object>> updated = new ArrayList<>(entries.get(type));
        updated.set(index, candidate);
        return EditOutcome.of(commit(type, updated));
    }

    /** Removes one parameter from an entry, so its value comes from {@code defaults} again. */
    public EditOutcome unset(DefinitionType type, String match, String path) {
        if (loadFailed) {
            return EditOutcome.of(EditResult.STORE_UNAVAILABLE);
        }
        int index = indexOf(type, match);
        if (index < 0) {
            return EditOutcome.of(EditResult.NOT_FOUND);
        }
        Map<String, Object> candidate = copyMap(entries.get(type).get(index));
        if (!removePath(candidate, path.split(PATH_SEPARATOR_REGEX), 0)) {
            return EditOutcome.of(EditResult.PARAMETER_NOT_SET);
        }
        List<Map<String, Object>> updated = new ArrayList<>(entries.get(type));
        updated.set(index, candidate);
        return EditOutcome.of(commit(type, updated));
    }

    // ---------- Internals ----------

    private EditResult commit(DefinitionType type, List<Map<String, Object>> updated) {
        List<Map<String, Object>> previous = entries.put(type, updated);
        try {
            save();
        } catch (IOException ex) {
            entries.put(type, previous);
            log.log(Level.SEVERE, "Cannot write " + FILE_NAME + "; the change was rolled back", ex);
            return EditResult.SAVE_FAILED;
        }
        return EditResult.SUCCESS;
    }

    private void save() throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().setHeader(List.of(
                "Entries managed by /placeablemodel commands. Same format as the lists in config.yml.",
                "Comments are not preserved: edit with commands, or run /placeablemodel reload after editing."));
        yaml.set(KEY_VERSION, FORMAT_VERSION);
        for (DefinitionType type : DefinitionType.values()) {
            List<Map<String, Object>> list = entries.get(type);
            if (!list.isEmpty()) {
                yaml.set(type.getConfigKey(), list);
            }
        }
        writeAtomically(file, yaml.saveToString().getBytes(StandardCharsets.UTF_8));
    }

    private int indexOf(DefinitionType type, String match) {
        List<Map<String, Object>> list = entries.get(type);
        for (int i = 0; i < list.size(); i++) {
            if (hasMatch(type, list.get(i), match)) {
                return i;
            }
        }
        return -1;
    }

    private static boolean hasMatch(DefinitionType type, Map<String, Object> entry, String match) {
        for (Object value : matchValues(entry)) {
            if (value != null && match.equals(type.normalizeMatch(String.valueOf(value)))) {
                return true;
            }
        }
        return false;
    }

    private static List<?> matchValues(Map<String, Object> entry) {
        Object raw = entry.get(KEY_MATCH);
        return raw instanceof List<?> list ? list : Collections.singletonList(raw);
    }

    private static void putPath(Map<String, Object> map, String[] parts, int index, Object value) {
        String part = parts[index];
        if (index == parts.length - 1) {
            map.put(part, value);
            return;
        }
        Map<String, Object> child = map.get(part) instanceof Map<?, ?> nested
                ? copyMap(nested)
                : new LinkedHashMap<>();
        putPath(child, parts, index + 1, value);
        map.put(part, child);
    }

    /** Removes the value at the path and prunes sections left empty; returns false when nothing was there. */
    private static boolean removePath(Map<String, Object> map, String[] parts, int index) {
        String part = parts[index];
        if (index == parts.length - 1) {
            boolean present = map.containsKey(part);
            map.remove(part);
            return present;
        }
        if (!(map.get(part) instanceof Map<?, ?> nested)) {
            return false;
        }
        Map<String, Object> child = copyMap(nested);
        if (!removePath(child, parts, index + 1)) {
            return false;
        }
        if (child.isEmpty()) {
            map.remove(part);
        } else {
            map.put(part, child);
        }
        return true;
    }

    private static Map<String, Object> copyMap(Map<?, ?> source) {
        Map<String, Object> copy = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : source.entrySet()) {
            copy.put(String.valueOf(entry.getKey()), copyValue(entry.getValue()));
        }
        return copy;
    }

    private static @Nullable Object copyValue(@Nullable Object value) {
        if (value instanceof Map<?, ?> map) {
            return copyMap(map);
        }
        if (value instanceof List<?> list) {
            List<Object> copy = new ArrayList<>();
            for (Object item : list) {
                copy.add(copyValue(item));
            }
            return copy;
        }
        return value;
    }

    private static void writeAtomically(Path target, byte[] bytes) throws IOException {
        Files.createDirectories(target.getParent());
        Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
        Files.write(tmp, bytes);
        try {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
