package net.dvmn2.placeablemodelplugin.config;

import org.bukkit.NamespacedKey;
import org.jetbrains.annotations.Nullable;

/**
 * How a held item is matched against a config entry. Each type has its own top-level list in {@code config.yml}
 * and in {@code models.yml}.
 */
public enum DefinitionType {
    CUSTOM_MODEL_DATA("custom-model-data"),
    ITEM_MODEL("item-model"),
    EQUIPABLE("equipable"),
    RENAME("rename");

    private final String configKey;

    DefinitionType(String configKey) {
        this.configKey = configKey;
    }

    /** Name of the top-level config list holding entries of this type. */
    public String getConfigKey() {
        return configKey;
    }

    /**
     * Brings a match value to the form used for lookups: identifiers become {@code namespace:path},
     * other values are kept as written.
     *
     * @return the normalized value, or null when the value is blank or is not a valid identifier
     */
    public @Nullable String normalizeMatch(String value) {
        if (value.isBlank()) {
            return null;
        }
        return switch (this) {
            case ITEM_MODEL, EQUIPABLE -> {
                NamespacedKey key = NamespacedKey.fromString(value.trim());
                yield key == null ? null : key.toString();
            }
            case CUSTOM_MODEL_DATA, RENAME -> value;
        };
    }
}
