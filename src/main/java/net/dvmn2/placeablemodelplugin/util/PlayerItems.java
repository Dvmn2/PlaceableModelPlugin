package net.dvmn2.placeablemodelplugin.util;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Map;

/**
 * Small helpers for handing items to players.
 */
public final class PlayerItems {

    private PlayerItems() {
    }

    /** Adds the item to the player's inventory; what does not fit drops at the player's feet. */
    public static void giveOrDrop(Player player, ItemStack item) {
        Map<Integer, ItemStack> leftover = player.getInventory().addItem(item);
        for (ItemStack extra : leftover.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), extra);
        }
    }
}
