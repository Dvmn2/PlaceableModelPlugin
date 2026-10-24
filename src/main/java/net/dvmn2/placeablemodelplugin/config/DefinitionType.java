package net.dvmn2.placeablemodelplugin.config;

/**
 * How a held item is matched against a config entry. Each type has its own top-level list in {@code config.yml}.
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
}
