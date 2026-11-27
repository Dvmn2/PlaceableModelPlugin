package net.dvmn2.placeablemodelplugin.listener;

import net.dvmn2.placeablemodelplugin.config.ItemActionMatch;
import net.dvmn2.placeablemodelplugin.manager.ItemActionManager;
import net.dvmn2.placeablemodelplugin.util.InteractionGuard;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;

/**
 * Right click in the air or on a block with items that have an {@code item-actions} entry, and the cleanup of
 * the player's music when the player leaves, dies or changes the world.
 * <p>
 * Must be registered before {@link BlockInteractListener}: both run at {@code HIGH}, and a matching action
 * cancels the click first, so that the item is not placed as a model on top of it.
 * <p>
 * {@code ignoreCancelled} is deliberately not set on the click handler: for a click in the air the event
 * reports {@code useInteractedBlock = DENY} from the start, so {@code isCancelled()} is already true and the
 * flag would drop every air click. The veto of protection plugins is {@code useItemInHand() == DENY}, which
 * {@code setCancelled(true)} sets as well.
 */
public final class ItemActionListener implements Listener {

    private final ItemActionManager itemActions;
    private final InteractionGuard guard;

    public ItemActionListener(ItemActionManager itemActions, InteractionGuard guard) {
        this.itemActions = itemActions;
        this.guard = guard;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerInteract(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        if (event.useItemInHand() == Event.Result.DENY) {
            return;
        }
        Player player = event.getPlayer();
        // With an empty main hand the client sends only the off-hand click. With a filled main hand the off-hand
        // click is a duplicate: the main-hand event already looked at both hands.
        if (event.getHand() == EquipmentSlot.OFF_HAND && !player.getInventory().getItemInMainHand().getType().isAir()) {
            return;
        }

        ItemActionMatch match = itemActions.find(player);
        if (match == null) {
            return;
        }
        event.setCancelled(true);
        if (!guard.tryConsume(player, InteractionGuard.Action.ITEM_ACTION)) {
            return;
        }
        ResultMessages.send(player, itemActions.perform(player, match));
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        itemActions.onPlayerLeft(event.getPlayer());
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        itemActions.onPlayerDied(event.getPlayer());
    }

    @EventHandler
    public void onPlayerChangedWorld(PlayerChangedWorldEvent event) {
        itemActions.onWorldChanged(event.getPlayer());
    }
}
