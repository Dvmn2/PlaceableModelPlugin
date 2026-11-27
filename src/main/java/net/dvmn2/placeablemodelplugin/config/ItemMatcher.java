package net.dvmn2.placeablemodelplugin.config;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Set;

/**
 * A set of alternative item conditions: an item matches when any selector matches it.
 *
 * @param selectors alternatives, never empty
 */
public record ItemMatcher(List<Selector> selectors) {

    public ItemMatcher {
        selectors = List.copyOf(selectors);
    }

    /**
     * One condition: every given part must hold at once.
     *
     * @param type      how {@code values} are compared with the item, null when only the material is checked
     * @param values    normalized match values, empty when {@code type} is null
     * @param materials allowed materials, empty for any material
     */
    public record Selector(@Nullable DefinitionType type, Set<String> values, Set<Material> materials) {

        public Selector {
            values = Set.copyOf(values);
            materials = Set.copyOf(materials);
        }

        /** Returns true when the item satisfies every part of this selector. */
        public boolean matches(@Nullable ItemStack item) {
            if (item == null || item.getType().isAir()) {
                return false;
            }
            if (!materials.isEmpty() && !materials.contains(item.getType())) {
                return false;
            }
            if (type == null) {
                return true;
            }
            String actual = DefinitionRegistry.extractMatch(type, item);
            return actual != null && values.contains(actual);
        }
    }

    /** Returns true when at least one selector matches the item. */
    public boolean matches(@Nullable ItemStack item) {
        for (Selector selector : selectors) {
            if (selector.matches(item)) {
                return true;
            }
        }
        return false;
    }
}
