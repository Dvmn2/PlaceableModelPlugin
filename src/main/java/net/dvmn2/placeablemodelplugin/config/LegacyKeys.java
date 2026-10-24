package net.dvmn2.placeablemodelplugin.config;

import org.bukkit.configuration.ConfigurationSection;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;

/**
 * Detects 1.x config keys. They are no longer read, so every occurrence is reported with its replacement.
 */
public final class LegacyKeys {

    private static final String DEFAULTS_SECTION = "defaults";

    /** Legacy key to replacement, relative to the config root. */
    private static final Map<String, String> CONFIG_LEVEL = Map.of(
            "settings.place_through_models", "settings.place-through-models",
            "custom_model_data", "custom-model-data",
            "item_model", "item-model",
            "Rename", "rename");

    /** Legacy key to replacement, relative to an entry or to the {@code defaults} section. */
    private static final Map<String, String> ENTRY_LEVEL = Map.ofEntries(
            Map.entry("base_item", "base-item"),
            Map.entry("placement.max_stack", "placement.max-stack"),
            Map.entry("placement.stack_pickup", "placement.stack-pickup"),
            Map.entry("display.rotation_offset", "display.rotation-offset-degrees"),
            Map.entry("display.pitch", "display.pitch-degrees"),
            Map.entry("display.offset", "display.offset-blocks"),
            Map.entry("display.align_to_surface", "display.align-to-surface"),
            Map.entry("display.item_transform", "display.item-transform"),
            Map.entry("display.view_range", "display.view-range"),
            Map.entry("interaction.width", "interaction.width-blocks"),
            Map.entry("interaction.height", "interaction.height-blocks"),
            Map.entry("interaction.y_offset", "interaction.y-offset-blocks"));

    private LegacyKeys() {
    }

    /** Logs one warning per legacy key found in the config. */
    public static void warn(ConfigurationSection config, Logger log) {
        Map<String, Integer> found = new LinkedHashMap<>();

        for (String legacy : CONFIG_LEVEL.keySet()) {
            if (config.contains(legacy)) {
                found.merge(legacy, 1, Integer::sum);
            }
        }

        ConfigurationSection defaults = config.getConfigurationSection(DEFAULTS_SECTION);
        if (defaults != null) {
            for (String path : defaults.getKeys(true)) {
                if (ENTRY_LEVEL.containsKey(path)) {
                    found.merge(DEFAULTS_SECTION + "." + path, 1, Integer::sum);
                }
            }
        }

        for (DefinitionType type : DefinitionType.values()) {
            for (Map<?, ?> raw : config.getMapList(type.getConfigKey())) {
                Set<String> paths = new HashSet<>();
                collectPaths("", raw, paths);
                for (String path : paths) {
                    if (ENTRY_LEVEL.containsKey(path)) {
                        found.merge(path, 1, Integer::sum);
                    }
                }
            }
        }

        for (Map.Entry<String, Integer> entry : found.entrySet()) {
            String legacy = entry.getKey();
            String current = CONFIG_LEVEL.getOrDefault(legacy,
                    ENTRY_LEVEL.getOrDefault(legacy.startsWith(DEFAULTS_SECTION + ".")
                            ? legacy.substring(DEFAULTS_SECTION.length() + 1) : legacy, "?"));
            log.warning("Legacy key '" + legacy + "' is not supported since 2.0.0 and is ignored; use '"
                    + current + "' instead (found " + entry.getValue() + " time(s))");
        }
    }

    private static void collectPaths(String prefix, Map<?, ?> map, Set<String> out) {
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            String path = prefix.isEmpty() ? String.valueOf(entry.getKey()) : prefix + "." + entry.getKey();
            out.add(path);
            if (entry.getValue() instanceof Map<?, ?> nested) {
                collectPaths(path, nested, out);
            }
        }
    }
}
