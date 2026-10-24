package net.dvmn2.placeablemodelplugin.config;

import net.dvmn2.placeablemodelplugin.config.PlaceableDefinition.SoundSpec;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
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

    /** Parses the config; invalid entries are logged and skipped. */
    public static DefinitionRegistry parse(ConfigurationSection config, Logger log) {
        return new DefinitionParser(config, log).parse();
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
}
