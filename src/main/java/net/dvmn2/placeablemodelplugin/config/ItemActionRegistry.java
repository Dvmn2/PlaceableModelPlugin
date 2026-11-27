package net.dvmn2.placeablemodelplugin.config;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.logging.Logger;

/**
 * Immutable list of the {@code item-actions} entries of {@code config.yml}, in file order.
 * A reload builds a new instance and swaps the reference.
 */
public final class ItemActionRegistry {

    private final List<ItemActionDefinition> actions;

    ItemActionRegistry(List<ItemActionDefinition> actions) {
        this.actions = List.copyOf(actions);
    }

    /**
     * Parses {@code item-groups} and {@code item-actions}; invalid entries are logged and skipped.
     *
     * @param config the plugin config
     * @param log    receives one warning per invalid value
     */
    public static ItemActionRegistry parse(ConfigurationSection config, Logger log) {
        return new ItemActionParser(config, log).parse();
    }

    /**
     * Finds the first action that matches the hands.
     *
     * @param main     item in the main hand
     * @param off      item in the off hand
     * @param sneaking whether the player sneaks
     * @return the match, or null when no action applies
     */
    public @Nullable ItemActionMatch find(ItemStack main, ItemStack off, boolean sneaking) {
        if (actions.isEmpty() || (main.getType().isAir() && off.getType().isAir())) {
            return null;
        }
        for (ItemActionDefinition action : actions) {
            if (action.sneak() && !sneaking) {
                continue;
            }
            ItemActionMatch match = action.match(main, off);
            if (match != null) {
                return match;
            }
        }
        return null;
    }

    /** Finds the single-item action with {@code music.placed} whose target matches the stored item of a model. */
    public @Nullable ItemActionDefinition findPlacedMusic(ItemStack stored) {
        for (ItemActionDefinition action : actions) {
            ItemActionDefinition.Music music = action.music();
            if (action.tool() == null && music != null && music.placed() && action.target().matches(stored)) {
                return action;
            }
        }
        return null;
    }

    /** Number of loaded actions. */
    public int size() {
        return actions.size();
    }
}
