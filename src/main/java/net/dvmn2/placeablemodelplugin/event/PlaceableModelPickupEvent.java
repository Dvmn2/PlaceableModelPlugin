package net.dvmn2.placeablemodelplugin.event;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/**
 * Called before a placed model, together with the models stacked above it when the pickup mode requires it,
 * is picked up. Cancelling the event keeps every model in the world.
 * <p>
 * Always called on the main thread.
 */
public final class PlaceableModelPickupEvent extends PlayerEvent implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Location location;
    private final List<ItemStack> items;
    private boolean cancelled;

    public PlaceableModelPickupEvent(Player player, Location location, List<ItemStack> items) {
        super(player);
        this.location = location.clone();
        this.items = items.stream().map(ItemStack::clone).toList();
    }

    /** Returns a copy of the location of the clicked model. */
    public Location getLocation() {
        return location.clone();
    }

    /** Returns copies of the items that will be returned to the player, bottom model first. */
    public List<ItemStack> getItems() {
        return items.stream().map(ItemStack::clone).toList();
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancel) {
        this.cancelled = cancel;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
