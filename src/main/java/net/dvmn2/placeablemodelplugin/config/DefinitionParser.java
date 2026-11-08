package net.dvmn2.placeablemodelplugin.config;

import net.dvmn2.placeablemodelplugin.config.PlaceableDefinition.Appearance;
import net.dvmn2.placeablemodelplugin.config.PlaceableDefinition.Hitbox;
import net.dvmn2.placeablemodelplugin.config.PlaceableDefinition.Placement;
import net.dvmn2.placeablemodelplugin.config.PlaceableDefinition.SoundSet;
import net.dvmn2.placeablemodelplugin.config.PlaceableDefinition.SoundSpec;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;

/**
 * Turns the entry lists of {@code config.yml} into a {@link DefinitionRegistry}.
 * <p>
 * Code defaults below MUST match the {@code defaults} section of the bundled {@code config.yml}.
 * Invalid values never throw: they are logged with their key path and replaced with defaults.
 */
final class DefinitionParser {

    private static final String DEFAULTS_SECTION = "defaults";

    private static final boolean DEFAULT_STACKABLE = false;
    private static final int DEFAULT_MAX_STACK = 8;
    private static final int MAX_STACK_LIMIT = 1000;

    private static final float DEFAULT_SCALE = 1.0f;
    private static final float DEFAULT_OFFSET_Y_BLOCKS = 0.5f;
    private static final float DEFAULT_VIEW_RANGE = 1.0f;
    private static final boolean DEFAULT_ALIGN_TO_SURFACE = true;
    private static final float MAX_SCALE = 100.0f;
    private static final float MAX_OFFSET_BLOCKS = 64.0f;
    private static final float MAX_ANGLE_DEGREES = 3600.0f;
    private static final float MAX_VIEW_RANGE = 64.0f;
    private static final int MAX_LIGHT_LEVEL = 15;

    private static final float DEFAULT_HITBOX_BLOCKS = 1.0f;
    private static final float MIN_HITBOX_BLOCKS = 0.01f;
    private static final float MAX_HITBOX_BLOCKS = 64.0f;
    private static final boolean DEFAULT_RESPONSIVE = false;

    private static final String DEFAULT_PLACE_SOUND = "minecraft:block.wood.place";
    private static final String DEFAULT_PICKUP_SOUND = "minecraft:block.wood.break";
    private static final float DEFAULT_SOUND_VOLUME = 1.0f;
    private static final float DEFAULT_SOUND_PITCH = 1.0f;
    private static final float MAX_SOUND_VOLUME = 10.0f;
    private static final float MIN_SOUND_PITCH = 0.5f;
    private static final float MAX_SOUND_PITCH = 2.0f;

    private final ConfigurationSection config;
    private final ConfigurationSection defaults;
    private final Logger log;

    DefinitionParser(ConfigurationSection config, Logger log) {
        this.config = config;
        this.log = log;
        ConfigurationSection section = config.getConfigurationSection(DEFAULTS_SECTION);
        this.defaults = section != null ? section : new MemoryConfiguration();
    }

    /**
     * Builds the registry from {@code config.yml} entries followed by the command-managed entries,
     * so entries of the config file win ties (the first match wins).
     */
    DefinitionRegistry parse(Map<DefinitionType, List<Map<String, Object>>> modelEntries, String modelsLabel) {
        Params root = new Params(new MemoryConfiguration(), DEFAULTS_SECTION);
        StackPickup defaultStackPickup = readStackPickup(root);
        SoundSpec defaultPickupSound = readSound(root, "pickup", DEFAULT_PICKUP_SOUND);

        Map<DefinitionType, Map<String, List<PlaceableDefinition>>> index = new EnumMap<>(DefinitionType.class);
        int total = 0;
        for (DefinitionType type : DefinitionType.values()) {
            Map<String, List<PlaceableDefinition>> byValue = new HashMap<>();
            total += parseList(type, config.getMapList(type.getConfigKey()), type.getConfigKey(), byValue);
            total += parseList(type, modelEntries.getOrDefault(type, List.of()),
                    modelsLabel + ":" + type.getConfigKey(), byValue);
            index.put(type, freeze(byValue));
        }
        return new DefinitionRegistry(index, defaultStackPickup, defaultPickupSound, total);
    }

    private int parseList(DefinitionType type, List<? extends Map<?, ?>> raw, String label,
                          Map<String, List<PlaceableDefinition>> byValue) {
        int count = 0;
        for (int i = 0; i < raw.size(); i++) {
            PlaceableDefinition def = parseEntry(type, raw.get(i), label + "[" + i + "]");
            if (def == null) {
                continue;
            }
            for (String value : def.values()) {
                byValue.computeIfAbsent(value, key -> new ArrayList<>()).add(def);
            }
            count++;
        }
        return count;
    }

    private static Map<String, List<PlaceableDefinition>> freeze(Map<String, List<PlaceableDefinition>> byValue) {
        Map<String, List<PlaceableDefinition>> frozen = new HashMap<>();
        byValue.forEach((value, list) -> frozen.put(value, List.copyOf(list)));
        return Map.copyOf(frozen);
    }

    // ------------------------------------------------------------------
    //  Entries
    // ------------------------------------------------------------------

    @Nullable PlaceableDefinition parseEntry(DefinitionType type, Map<?, ?> raw, String where) {
        Map<String, Object> copy = new HashMap<>();
        for (Map.Entry<?, ?> entry : raw.entrySet()) {
            copy.put(String.valueOf(entry.getKey()), entry.getValue());
        }
        ConfigurationSection entry = new MemoryConfiguration().createSection("entry", copy);

        Set<String> values = readMatch(type, entry.get("match"), where);
        if (values.isEmpty()) {
            log.warning(where + ".match is missing or has no valid values; entry skipped");
            return null;
        }

        Material baseItem = null;
        String baseItemName = entry.getString("base-item");
        if (baseItemName != null && !baseItemName.isBlank()) {
            baseItem = Material.matchMaterial(baseItemName.trim());
            if (baseItem == null) {
                log.warning(where + ".base-item is not a known material: '" + baseItemName + "'; entry skipped");
                return null;
            }
        }

        Params params = new Params(entry, where);
        return new PlaceableDefinition(
                type,
                Set.copyOf(values),
                baseItem,
                readPlacement(params),
                readAppearance(params),
                readHitbox(params),
                new SoundSet(
                        readSound(params, "place", DEFAULT_PLACE_SOUND),
                        readSound(params, "pickup", DEFAULT_PICKUP_SOUND)));
    }

    private Set<String> readMatch(DefinitionType type, @Nullable Object raw, String where) {
        Set<String> values = new LinkedHashSet<>();
        if (raw instanceof List<?> list) {
            for (Object item : list) {
                addMatchValue(type, item, values, where);
            }
        } else {
            addMatchValue(type, raw, values, where);
        }
        return values;
    }

    private void addMatchValue(DefinitionType type, @Nullable Object raw, Set<String> out, String where) {
        if (raw == null) {
            return;
        }
        String value = String.valueOf(raw);
        if (value.isBlank()) {
            return;
        }
        String normalized = type.normalizeMatch(value);
        if (normalized == null) {
            log.warning(where + ".match has an invalid identifier '" + value + "'; value skipped");
        } else {
            out.add(normalized);
        }
    }

    // ------------------------------------------------------------------
    //  Sections
    // ------------------------------------------------------------------

    private Placement readPlacement(Params p) {
        return new Placement(
                readSurfaces(p),
                p.bool("placement.stackable", DEFAULT_STACKABLE),
                p.integer("placement.max-stack", DEFAULT_MAX_STACK, 0, MAX_STACK_LIMIT),
                readStackPickup(p));
    }

    private Set<Surface> readSurfaces(Params p) {
        Object raw = p.get("placement.surfaces");
        if (raw == null) {
            return EnumSet.allOf(Surface.class);
        }
        Set<Surface> surfaces = EnumSet.noneOf(Surface.class);
        List<?> items = raw instanceof List<?> list ? list : List.of(raw);
        for (Object item : items) {
            Surface surface = Surface.parse(String.valueOf(item));
            if (surface == null) {
                p.invalid("placement.surfaces", item, "one of floor, wall, ceiling", "no surface for this value");
            } else {
                surfaces.add(surface);
            }
        }
        if (surfaces.isEmpty()) {
            p.invalid("placement.surfaces", raw, "a non-empty list of surfaces", "all surfaces");
            return EnumSet.allOf(Surface.class);
        }
        return surfaces;
    }

    private StackPickup readStackPickup(Params p) {
        Object raw = p.get("placement.stack-pickup");
        if (raw == null) {
            return StackPickup.ALL;
        }
        StackPickup mode = StackPickup.parse(String.valueOf(raw));
        if (mode == null) {
            p.invalid("placement.stack-pickup", raw, "all or top-only", StackPickup.ALL);
            return StackPickup.ALL;
        }
        return mode;
    }

    private Appearance readAppearance(Params p) {
        return new Appearance(
                p.vector("display.scale", new Vector3f(DEFAULT_SCALE), MAX_SCALE, true),
                p.vector("display.offset-blocks", new Vector3f(0f, DEFAULT_OFFSET_Y_BLOCKS, 0f),
                        MAX_OFFSET_BLOCKS, false),
                p.number("display.rotation-offset-degrees", 0f, -MAX_ANGLE_DEGREES, MAX_ANGLE_DEGREES),
                p.number("display.pitch-degrees", 0f, -MAX_ANGLE_DEGREES, MAX_ANGLE_DEGREES),
                p.bool("display.align-to-surface", DEFAULT_ALIGN_TO_SURFACE),
                readItemTransform(p),
                p.number("display.view-range", DEFAULT_VIEW_RANGE, 0f, MAX_VIEW_RANGE),
                readBrightness(p));
    }

    private ItemDisplay.ItemDisplayTransform readItemTransform(Params p) {
        Object raw = p.get("display.item-transform");
        if (raw == null) {
            return ItemDisplay.ItemDisplayTransform.NONE;
        }
        try {
            return ItemDisplay.ItemDisplayTransform.valueOf(
                    String.valueOf(raw).trim().toUpperCase(Locale.ROOT).replace('-', '_'));
        } catch (IllegalArgumentException ex) {
            p.invalid("display.item-transform", raw, "an item display transform such as NONE or FIXED",
                    ItemDisplay.ItemDisplayTransform.NONE);
            return ItemDisplay.ItemDisplayTransform.NONE;
        }
    }

    private Display.@Nullable Brightness readBrightness(Params p) {
        Object block = p.get("display.brightness.block");
        Object sky = p.get("display.brightness.sky");
        if (block == null && sky == null) {
            return null;
        }
        if (block == null || sky == null) {
            log.warning(p.sourceOf("display.brightness") + ".display.brightness needs both block and sky; "
                    + "using world light");
            return null;
        }
        return new Display.Brightness(
                p.integer("display.brightness.block", MAX_LIGHT_LEVEL, 0, MAX_LIGHT_LEVEL),
                p.integer("display.brightness.sky", MAX_LIGHT_LEVEL, 0, MAX_LIGHT_LEVEL));
    }

    private Hitbox readHitbox(Params p) {
        return new Hitbox(
                p.number("interaction.width-blocks", DEFAULT_HITBOX_BLOCKS, MIN_HITBOX_BLOCKS, MAX_HITBOX_BLOCKS),
                p.number("interaction.height-blocks", DEFAULT_HITBOX_BLOCKS, MIN_HITBOX_BLOCKS, MAX_HITBOX_BLOCKS),
                p.number("interaction.y-offset-blocks", 0f, -MAX_OFFSET_BLOCKS, MAX_OFFSET_BLOCKS),
                p.bool("interaction.responsive", DEFAULT_RESPONSIVE));
    }

    private @Nullable SoundSpec readSound(Params p, String name, String defaultKey) {
        String base = "sounds." + name;
        Object raw = p.get(base + ".sound");
        String id = defaultKey;
        if (raw instanceof String text) {
            id = text.trim();
        } else if (raw != null) {
            p.invalid(base + ".sound", raw, "a sound id or an empty string", defaultKey);
        }
        if (id.isEmpty()) {
            return null;
        }
        NamespacedKey key = NamespacedKey.fromString(id);
        if (key == null) {
            p.invalid(base + ".sound", id, "a valid sound id", "no sound");
            return null;
        }
        return new SoundSpec(
                key.toString(),
                p.number(base + ".volume", DEFAULT_SOUND_VOLUME, 0f, MAX_SOUND_VOLUME),
                p.number(base + ".pitch", DEFAULT_SOUND_PITCH, MIN_SOUND_PITCH, MAX_SOUND_PITCH));
    }

    // ------------------------------------------------------------------
    //  Value access
    // ------------------------------------------------------------------

    /**
     * Reads values from one entry, falling back to the {@code defaults} section, and reports
     * invalid values with the path of the section they came from.
     */
    private final class Params {

        private final ConfigurationSection entry;
        private final String where;

        private Params(ConfigurationSection entry, String where) {
            this.entry = entry;
            this.where = where;
        }

        @Nullable Object get(String path) {
            return entry.contains(path) ? entry.get(path) : defaults.get(path);
        }

        String sourceOf(String path) {
            return entry.contains(path) ? where : DEFAULTS_SECTION;
        }

        void invalid(String path, @Nullable Object raw, String expected, Object fallback) {
            log.warning(sourceOf(path) + "." + path + " must be " + expected + ", got '" + raw
                    + "'; using " + fallback);
        }

        boolean bool(String path, boolean fallback) {
            Object raw = get(path);
            if (raw == null) {
                return fallback;
            }
            if (raw instanceof Boolean value) {
                return value;
            }
            invalid(path, raw, "true or false", fallback);
            return fallback;
        }

        float number(String path, float fallback, float min, float max) {
            Object raw = get(path);
            if (raw == null) {
                return fallback;
            }
            if (raw instanceof Number number) {
                float value = number.floatValue();
                if (Float.isFinite(value) && value >= min && value <= max) {
                    return value;
                }
            }
            invalid(path, raw, "a number between " + min + " and " + max, fallback);
            return fallback;
        }

        int integer(String path, int fallback, int min, int max) {
            Object raw = get(path);
            if (raw == null) {
                return fallback;
            }
            if (raw instanceof Number number) {
                double value = number.doubleValue();
                if (Double.isFinite(value) && value == Math.rint(value) && value >= min && value <= max) {
                    return (int) value;
                }
            }
            invalid(path, raw, "a whole number between " + min + " and " + max, fallback);
            return fallback;
        }

        Vector3f vector(String path, Vector3f fallback, float bound, boolean allowScalar) {
            Object raw = get(path);
            if (raw == null) {
                return fallback;
            }
            if (allowScalar && raw instanceof Number number && isWithin(number, bound)) {
                return new Vector3f(number.floatValue());
            }
            if (raw instanceof List<?> list && list.size() == 3
                    && list.stream().allMatch(item -> item instanceof Number n && isWithin(n, bound))) {
                return new Vector3f(
                        ((Number) list.get(0)).floatValue(),
                        ((Number) list.get(1)).floatValue(),
                        ((Number) list.get(2)).floatValue());
            }
            invalid(path, raw, (allowScalar ? "a number or " : "") + "a list of 3 numbers within +-" + bound,
                    fallback);
            return fallback;
        }

        private boolean isWithin(Number number, float bound) {
            float value = number.floatValue();
            return Float.isFinite(value) && Math.abs(value) <= bound;
        }
    }
}
