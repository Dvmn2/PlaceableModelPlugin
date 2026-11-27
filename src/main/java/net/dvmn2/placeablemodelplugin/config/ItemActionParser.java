package net.dvmn2.placeablemodelplugin.config;

import net.dvmn2.placeablemodelplugin.config.ItemActionDefinition.Audience;
import net.dvmn2.placeablemodelplugin.config.ItemActionDefinition.MainHand;
import net.dvmn2.placeablemodelplugin.config.ItemActionDefinition.Music;
import net.dvmn2.placeablemodelplugin.config.ItemActionDefinition.MusicMode;
import net.dvmn2.placeablemodelplugin.config.ItemActionDefinition.Result;
import net.dvmn2.placeablemodelplugin.config.ItemActionDefinition.ToolUse;
import net.dvmn2.placeablemodelplugin.config.PlaceableDefinition.SoundSpec;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.configuration.ConfigurationSection;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * Turns {@code item-groups} and {@code item-actions} of {@code config.yml} into an {@link ItemActionRegistry}.
 * <p>
 * Code defaults below MUST match the comments of the bundled {@code config.yml}. Invalid values never throw:
 * they are logged with their key path and replaced with defaults, or the entry is skipped when it cannot work
 * without the value. One parser instance parses one config.
 */
final class ItemActionParser {

    private static final String GROUPS_SECTION = "item-groups";
    private static final String ACTIONS_SECTION = "item-actions";
    private static final String GROUP_PREFIX = "#";
    private static final String MATERIAL_KEY = "material";
    private static final Pattern GROUP_NAME = Pattern.compile("[a-z0-9_.-]+");

    private static final Set<String> ACTION_KEYS = Set.of(
            "target", "tool", "main-hand", "sneak", "result", "tool-damage", "tool-consume", "sounds", "music");
    private static final Set<String> SELECTOR_KEYS = Set.of(
            "custom-model-data", "item-model", "equipable", "rename", MATERIAL_KEY);
    private static final Set<String> RESULT_KEYS = Set.of(
            MATERIAL_KEY, "custom-model-data", "item-model", "name", "lore");
    private static final Set<String> SOUND_KEYS = Set.of("sound", "volume", "pitch");
    private static final Set<String> MUSIC_KEYS = Set.of(
            "sound", "volume", "pitch", "category", "mode", "audience", "radius-blocks", "duration-seconds",
            "placed");

    private static final boolean DEFAULT_SNEAK = true;
    private static final int DEFAULT_TOOL_DAMAGE = 0;
    private static final int MAX_TOOL_DAMAGE = 1000;
    private static final boolean DEFAULT_TOOL_CONSUME = false;
    private static final Sound.Source DEFAULT_CATEGORY = Sound.Source.RECORD;
    private static final float DEFAULT_RADIUS_BLOCKS = 16.0f;
    private static final float MIN_RADIUS_BLOCKS = 1.0f;
    private static final float MAX_RADIUS_BLOCKS = 128.0f;
    private static final int DEFAULT_DURATION_SECONDS = 0;
    private static final int MAX_DURATION_SECONDS = 86_400;
    private static final boolean DEFAULT_PLACED = true;
    private static final int MAX_LORE_LINES = 32;
    private static final int MAX_TEXT_LENGTH = 512;

    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();

    private final ConfigurationSection config;
    private final Logger log;
    private final Map<String, ItemMatcher> groups = new HashMap<>();

    ItemActionParser(ConfigurationSection config, Logger log) {
        this.config = config;
        this.log = log;
    }

    ItemActionRegistry parse() {
        parseGroups();
        List<ItemActionDefinition> actions = new ArrayList<>();
        List<Map<?, ?>> raw = config.getMapList(ACTIONS_SECTION);
        for (int i = 0; i < raw.size(); i++) {
            String where = ACTIONS_SECTION + "[" + i + "]";
            ItemActionDefinition action = parseAction(copyOf(raw.get(i)), where);
            if (action != null) {
                actions.add(action);
            }
        }
        return new ItemActionRegistry(actions);
    }

    // ------------------------------------------------------------------
    //  Groups and selectors
    // ------------------------------------------------------------------

    private void parseGroups() {
        ConfigurationSection section = config.getConfigurationSection(GROUPS_SECTION);
        if (section == null) {
            return;
        }
        for (String name : section.getKeys(false)) {
            String where = GROUPS_SECTION + "." + name;
            if (!GROUP_NAME.matcher(name).matches()) {
                log.warning(where + " is not a valid group name (allowed: a-z, 0-9, '_', '.', '-'); group skipped");
                continue;
            }
            // Groups cannot reference other groups: this rules out cycles.
            ItemMatcher matcher = parseMatcher(section.get(name), where, false);
            if (matcher != null) {
                groups.put(name, matcher);
            }
        }
    }

    private @Nullable ItemMatcher parseMatcher(@Nullable Object raw, String where, boolean allowGroups) {
        List<Object> items = new ArrayList<>();
        if (raw instanceof List<?> list) {
            items.addAll(list);
        } else if (raw != null) {
            items.add(raw);
        }

        List<ItemMatcher.Selector> selectors = new ArrayList<>();
        for (Object item : items) {
            if (item instanceof String text && text.startsWith(GROUP_PREFIX)) {
                addGroup(text, where, allowGroups, selectors);
                continue;
            }
            Map<String, Object> map = toMap(item);
            ItemMatcher.Selector selector = map == null ? null : parseSelector(map, where);
            if (selector == null) {
                log.warning(where + " has an entry that is not a valid selector: '" + item + "'; entry skipped");
            } else {
                selectors.add(selector);
            }
        }
        if (selectors.isEmpty()) {
            log.warning(where + " is missing or has no valid selectors");
            return null;
        }
        return new ItemMatcher(selectors);
    }

    private void addGroup(String text, String where, boolean allowGroups, List<ItemMatcher.Selector> out) {
        if (!allowGroups) {
            log.warning(where + " cannot reference the group '" + text + "': groups do not nest; value skipped");
            return;
        }
        ItemMatcher group = groups.get(text.substring(GROUP_PREFIX.length()));
        if (group == null) {
            log.warning(where + " references the unknown group '" + text + "'; value skipped");
        } else {
            out.addAll(group.selectors());
        }
    }

    private ItemMatcher.@Nullable Selector parseSelector(Map<String, Object> raw, String where) {
        warnUnknownKeys(raw, SELECTOR_KEYS, where);

        DefinitionType type = null;
        for (DefinitionType candidate : DefinitionType.values()) {
            if (!raw.containsKey(candidate.getConfigKey())) {
                continue;
            }
            if (type != null) {
                log.warning(where + " may use only one of custom-model-data, item-model, equipable, rename");
                return null;
            }
            type = candidate;
        }

        Set<String> values = Set.of();
        if (type != null) {
            values = readValues(type, raw.get(type.getConfigKey()), where + "." + type.getConfigKey());
            if (values.isEmpty()) {
                return null;
            }
        }

        Set<Material> materials = Set.of();
        if (raw.containsKey(MATERIAL_KEY)) {
            materials = readMaterials(raw.get(MATERIAL_KEY), where + "." + MATERIAL_KEY);
            if (materials.isEmpty()) {
                return null;
            }
        }
        if (type == null && materials.isEmpty()) {
            return null;
        }
        return new ItemMatcher.Selector(type, values, materials);
    }

    private Set<String> readValues(DefinitionType type, @Nullable Object raw, String where) {
        Set<String> values = new LinkedHashSet<>();
        for (Object item : asList(raw)) {
            String text = String.valueOf(item);
            String normalized = type.normalizeMatch(text);
            if (normalized == null) {
                log.warning(where + " has an invalid value '" + text + "'; value skipped");
            } else {
                values.add(normalized);
            }
        }
        return values;
    }

    private Set<Material> readMaterials(@Nullable Object raw, String where) {
        Set<Material> materials = EnumSet.noneOf(Material.class);
        for (Object item : asList(raw)) {
            String text = String.valueOf(item).trim();
            if (text.startsWith(GROUP_PREFIX)) {
                addTag(text.substring(GROUP_PREFIX.length()), where, materials);
                continue;
            }
            Material material = Material.matchMaterial(text);
            if (material == null || !material.isItem()) {
                log.warning(where + " has an unknown item material '" + text + "'; value skipped");
            } else {
                materials.add(material);
            }
        }
        return materials;
    }

    private void addTag(String id, String where, Set<Material> out) {
        NamespacedKey key = NamespacedKey.fromString(id);
        Tag<Material> tag = key == null ? null : Bukkit.getTag(Tag.REGISTRY_ITEMS, key, Material.class);
        if (tag == null) {
            log.warning(where + " has an unknown item tag '#" + id + "'; value skipped");
        } else {
            out.addAll(tag.getValues());
        }
    }

    // ------------------------------------------------------------------
    //  Actions
    // ------------------------------------------------------------------

    private @Nullable ItemActionDefinition parseAction(Map<String, Object> map, String where) {
        warnUnknownKeys(map, ACTION_KEYS, where);
        Raw raw = new Raw(map, where);

        ItemMatcher target = parseMatcher(map.get("target"), where + ".target", true);
        if (target == null) {
            log.warning(where + " skipped");
            return null;
        }
        ItemMatcher tool = null;
        if (map.get("tool") != null) {
            // An invalid tool must skip the action: it would silently become a single-item action otherwise.
            tool = parseMatcher(map.get("tool"), where + ".tool", true);
            if (tool == null) {
                log.warning(where + " skipped");
                return null;
            }
        }

        MainHand mainHand = raw.enumValue("main-hand", MainHand.class, MainHand.ANY);
        ToolUse toolUse = new ToolUse(
                raw.integer("tool-damage", DEFAULT_TOOL_DAMAGE, 0, MAX_TOOL_DAMAGE),
                raw.bool("tool-consume", DEFAULT_TOOL_CONSUME));
        if (tool == null) {
            warnIgnoredWithoutTool(map, where);
            mainHand = MainHand.ANY;
            toolUse = new ToolUse(DEFAULT_TOOL_DAMAGE, DEFAULT_TOOL_CONSUME);
        } else if (toolUse.consume() && toolUse.damage() > 0) {
            log.warning(where + ".tool-damage is ignored because tool-consume is true");
        }

        Result result = parseResult(raw.section("result"));
        SoundSpec useSound = parseUseSound(raw.section("sounds"));
        Music music = parseMusic(raw.section("music"));
        if (result == null && useSound == null && music == null) {
            log.warning(where + " has no result, sounds.use or music, so it does nothing; action skipped");
            return null;
        }
        return new ItemActionDefinition(target, tool, mainHand, raw.bool("sneak", DEFAULT_SNEAK),
                result, toolUse, useSound, music);
    }

    private void warnIgnoredWithoutTool(Map<String, Object> map, String where) {
        for (String key : List.of("main-hand", "tool-damage", "tool-consume")) {
            if (map.containsKey(key)) {
                log.warning(where + "." + key + " has no effect without a tool; ignored");
            }
        }
    }

    private @Nullable Result parseResult(@Nullable Raw raw) {
        if (raw == null) {
            return null;
        }
        warnUnknownKeys(raw.values, RESULT_KEYS, raw.where);

        Material material = null;
        Object materialRaw = raw.get(MATERIAL_KEY);
        if (materialRaw != null) {
            material = Material.matchMaterial(String.valueOf(materialRaw).trim());
            if (material == null || !material.isItem()) {
                raw.invalid(MATERIAL_KEY, materialRaw, "an item material", "no change");
                material = null;
            }
        }

        String customModelData = raw.text("custom-model-data");
        NamespacedKey itemModel = null;
        String itemModelText = raw.text("item-model");
        if (itemModelText != null) {
            itemModel = NamespacedKey.fromString(itemModelText);
            if (itemModel == null) {
                raw.invalid("item-model", itemModelText, "a valid id such as mypack:flour_open", "no change");
            }
        }
        String nameText = raw.text("name");
        Component name = nameText == null ? null : styled(nameText);
        List<Component> lore = readLore(raw);

        if (material == null && customModelData == null && itemModel == null && name == null && lore == null) {
            log.warning(raw.where + " changes nothing; result ignored");
            return null;
        }
        return new Result(material, customModelData, itemModel, name, lore);
    }

    private @Nullable List<Component> readLore(Raw raw) {
        if (!raw.has("lore")) {
            return null;
        }
        List<Object> lines = asList(raw.get("lore"));
        if (lines.size() > MAX_LORE_LINES) {
            log.warning(raw.where + ".lore has " + lines.size() + " lines; only the first " + MAX_LORE_LINES
                    + " are used");
        }
        List<Component> lore = new ArrayList<>();
        for (Object line : lines.subList(0, Math.min(lines.size(), MAX_LORE_LINES))) {
            String text = String.valueOf(line);
            if (text.length() > MAX_TEXT_LENGTH) {
                raw.invalid("lore", text.substring(0, MAX_TEXT_LENGTH) + "...",
                        "a line of at most " + MAX_TEXT_LENGTH + " characters", "line skipped");
                continue;
            }
            lore.add(styled(text));
        }
        return lore;
    }

    /** Item texts are not italic unless the config asks for it with {@code <i>}. */
    private static Component styled(String text) {
        return MINI_MESSAGE.deserialize(text).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    private @Nullable SoundSpec parseUseSound(@Nullable Raw sounds) {
        if (sounds == null) {
            return null;
        }
        warnUnknownKeys(sounds.values, Set.of("use"), sounds.where);
        Raw use = sounds.section("use");
        if (use == null) {
            return null;
        }
        warnUnknownKeys(use.values, SOUND_KEYS, use.where);
        return readSound(use);
    }

    private @Nullable Music parseMusic(@Nullable Raw raw) {
        if (raw == null) {
            return null;
        }
        warnUnknownKeys(raw.values, MUSIC_KEYS, raw.where);
        SoundSpec sound = readSound(raw);
        if (sound == null) {
            log.warning(raw.where + " needs a sound id; music skipped");
            return null;
        }
        return new Music(
                sound,
                readCategory(raw),
                raw.enumValue("mode", MusicMode.class, MusicMode.TOGGLE),
                raw.enumValue("audience", Audience.class, Audience.SELF),
                raw.number("radius-blocks", DEFAULT_RADIUS_BLOCKS, MIN_RADIUS_BLOCKS, MAX_RADIUS_BLOCKS),
                raw.integer("duration-seconds", DEFAULT_DURATION_SECONDS, 0, MAX_DURATION_SECONDS),
                raw.bool("placed", DEFAULT_PLACED));
    }

    private Sound.Source readCategory(Raw raw) {
        String text = raw.text("category");
        if (text == null) {
            return DEFAULT_CATEGORY;
        }
        Sound.Source source = Sound.Source.NAMES.value(text.toLowerCase(Locale.ROOT));
        if (source == null) {
            raw.invalid("category", text, "one of master, music, record, weather, block, hostile, neutral, "
                    + "player, ambient, voice", "record");
            return DEFAULT_CATEGORY;
        }
        return source;
    }

    /** Reads {@code sound}, {@code volume} and {@code pitch}; an empty sound id means no sound. */
    private @Nullable SoundSpec readSound(Raw raw) {
        Object idRaw = raw.get("sound");
        if (idRaw == null) {
            log.warning(raw.where + ".sound is required (use an empty string for no sound)");
            return null;
        }
        String id = String.valueOf(idRaw).trim();
        if (id.isEmpty()) {
            return null;
        }
        NamespacedKey key = NamespacedKey.fromString(id);
        if (key == null) {
            raw.invalid("sound", id, "a valid sound id", "no sound");
            return null;
        }
        return new SoundSpec(
                key.toString(),
                raw.number("volume", DefinitionParser.DEFAULT_SOUND_VOLUME, 0f, DefinitionParser.MAX_SOUND_VOLUME),
                raw.number("pitch", DefinitionParser.DEFAULT_SOUND_PITCH,
                        DefinitionParser.MIN_SOUND_PITCH, DefinitionParser.MAX_SOUND_PITCH));
    }

    // ------------------------------------------------------------------
    //  Helpers
    // ------------------------------------------------------------------

    private void warnUnknownKeys(Map<String, Object> map, Set<String> known, String where) {
        for (String key : map.keySet()) {
            if (!known.contains(key)) {
                log.warning(where + "." + key + " is not a known key; ignored");
            }
        }
    }

    private static List<Object> asList(@Nullable Object raw) {
        List<Object> items = new ArrayList<>();
        if (raw instanceof List<?> list) {
            for (Object item : list) {
                if (item != null) {
                    items.add(item);
                }
            }
        } else if (raw != null) {
            items.add(raw);
        }
        return items;
    }

    private static Map<String, Object> copyOf(Map<?, ?> raw) {
        Map<String, Object> out = new LinkedHashMap<>();
        raw.forEach((key, value) -> out.put(String.valueOf(key), value));
        return out;
    }

    private static @Nullable Map<String, Object> toMap(@Nullable Object raw) {
        if (raw instanceof ConfigurationSection section) {
            return section.getValues(false);
        }
        if (raw instanceof Map<?, ?> map) {
            return copyOf(map);
        }
        return null;
    }

    /** Reads values of one section and reports invalid ones with the path of the key. */
    private final class Raw {

        private final Map<String, Object> values;
        private final String where;

        private Raw(Map<String, Object> values, String where) {
            this.values = values;
            this.where = where;
        }

        @Nullable Object get(String key) {
            return values.get(key);
        }

        boolean has(String key) {
            return values.containsKey(key);
        }

        void invalid(String key, @Nullable Object raw, String expected, Object fallback) {
            log.warning(where + "." + key + " must be " + expected + ", got '" + raw + "'; using " + fallback);
        }

        @Nullable Raw section(String key) {
            Object value = values.get(key);
            if (value == null) {
                return null;
            }
            Map<String, Object> map = toMap(value);
            if (map == null) {
                invalid(key, value, "a section", "nothing");
                return null;
            }
            return new Raw(map, where + "." + key);
        }

        /** A scalar value as text; blank values and sections count as missing. */
        @Nullable String text(String key) {
            Object value = values.get(key);
            if (value == null || value instanceof List<?> || value instanceof Map<?, ?>
                    || value instanceof ConfigurationSection) {
                return null;
            }
            String text = String.valueOf(value).trim();
            if (text.isEmpty()) {
                return null;
            }
            if (text.length() > MAX_TEXT_LENGTH) {
                invalid(key, text.substring(0, MAX_TEXT_LENGTH) + "...",
                        "at most " + MAX_TEXT_LENGTH + " characters", "no value");
                return null;
            }
            return text;
        }

        boolean bool(String key, boolean fallback) {
            Object value = values.get(key);
            if (value == null) {
                return fallback;
            }
            if (value instanceof Boolean flag) {
                return flag;
            }
            invalid(key, value, "true or false", fallback);
            return fallback;
        }

        float number(String key, float fallback, float min, float max) {
            Object value = values.get(key);
            if (value == null) {
                return fallback;
            }
            if (value instanceof Number number) {
                float result = number.floatValue();
                if (Float.isFinite(result) && result >= min && result <= max) {
                    return result;
                }
            }
            invalid(key, value, "a number between " + min + " and " + max, fallback);
            return fallback;
        }

        int integer(String key, int fallback, int min, int max) {
            Object value = values.get(key);
            if (value == null) {
                return fallback;
            }
            if (value instanceof Number number) {
                double result = number.doubleValue();
                if (Double.isFinite(result) && result == Math.rint(result) && result >= min && result <= max) {
                    return (int) result;
                }
            }
            invalid(key, value, "a whole number between " + min + " and " + max, fallback);
            return fallback;
        }

        <E extends Enum<E>> E enumValue(String key, Class<E> type, E fallback) {
            Object value = values.get(key);
            if (value == null) {
                return fallback;
            }
            try {
                return Enum.valueOf(type, String.valueOf(value).trim().toUpperCase(Locale.ROOT).replace('-', '_'));
            } catch (IllegalArgumentException ex) {
                invalid(key, value, "one of " + String.join(", ", names(type)), fallback);
                return fallback;
            }
        }

        private <E extends Enum<E>> List<String> names(Class<E> type) {
            List<String> names = new ArrayList<>();
            for (E constant : type.getEnumConstants()) {
                names.add(constant.name().toLowerCase(Locale.ROOT).replace('_', '-'));
            }
            return names;
        }
    }
}
