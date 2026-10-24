package net.dvmn2.placeablemodelplugin.util;

import net.dvmn2.placeablemodelplugin.PlaceableModelPlugin;
import org.bukkit.NamespacedKey;

/**
 * Factory of all {@code PersistentDataContainer} keys used to mark entities created by the plugin.
 * <p>
 * Key names are part of the on-world data format and MUST NOT change: placed models store
 * their state only in these keys.
 */
public final class PluginKeys {

    public static final String TYPE_DISPLAY = "placed_display";
    public static final String TYPE_INTERACTION = "placed_interaction";

    private final NamespacedKey type;
    private final NamespacedKey modelId;
    private final NamespacedKey partner;
    private final NamespacedKey item;

    public PluginKeys(PlaceableModelPlugin plugin) {
        this.type = new NamespacedKey(plugin, "type");
        this.modelId = new NamespacedKey(plugin, "model_id");
        this.partner = new NamespacedKey(plugin, "partner");
        this.item = new NamespacedKey(plugin, "item");
    }

    /** Entity kind: {@link #TYPE_DISPLAY} or {@link #TYPE_INTERACTION}. */
    public NamespacedKey type() {
        return type;
    }

    /** Shared UUID of a display + interaction pair. */
    public NamespacedKey modelId() {
        return modelId;
    }

    /** UUID of the paired entity (display to interaction and back). */
    public NamespacedKey partner() {
        return partner;
    }

    /** Serialized original item stack, stored on the interaction entity. */
    public NamespacedKey item() {
        return item;
    }
}
