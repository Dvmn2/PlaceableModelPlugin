package net.dvmn2.placeablemodelplugin.listener;

import net.dvmn2.placeablemodelplugin.Lang;
import net.dvmn2.placeablemodelplugin.manager.ItemActionResult;
import net.dvmn2.placeablemodelplugin.manager.PickupResult;
import net.dvmn2.placeablemodelplugin.manager.PlaceResult;
import org.bukkit.entity.Player;

/**
 * Maps operation outcomes to player feedback, so every listener reports them the same way.
 */
final class ResultMessages {

    private ResultMessages() {
    }

    static void send(Player player, PlaceResult result) {
        switch (result) {
            case SURFACE_NOT_ALLOWED -> player.sendActionBar(Lang.get(Lang.Key.SURFACE_NOT_ALLOWED, player));
            case NO_ROOM -> player.sendActionBar(Lang.get(Lang.Key.STACK_BLOCKED, player));
            case STACK_LIMIT -> player.sendActionBar(Lang.get(Lang.Key.STACK_LIMIT, player));
            case SUCCESS, CANCELLED, INVALID_LOCATION -> {
                // Nothing to say: success is silent, and a cancelling plugin reports its own reason.
            }
        }
    }

    static void send(Player player, PickupResult result) {
        switch (result) {
            case BLOCKED_BY_STACK -> player.sendActionBar(Lang.get(Lang.Key.PICKUP_BLOCKED_STACK, player));
            case SUCCESS, CANCELLED -> {
                // Nothing to say: success is silent, and a cancelling plugin reports its own reason.
            }
        }
    }

    static void send(Player player, ItemActionResult result) {
        switch (result) {
            case NO_PERMISSION -> player.sendActionBar(Lang.get(Lang.Key.NO_PERMISSION_INTERACT, player));
            case PERFORMED, NOT_APPLICABLE, CANCELLED -> {
                // Nothing to say: success is silent, and a cancelling plugin reports its own reason.
            }
        }
    }
}
