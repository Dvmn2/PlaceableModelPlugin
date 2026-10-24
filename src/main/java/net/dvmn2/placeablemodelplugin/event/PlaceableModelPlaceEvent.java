package net.dvmn2.placeablemodelplugin.event;

import org.bukkit.Location;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.ItemStack;

/**
 * Called before a model is placed, by clicking a block, by clicking through another model
 * or by stacking onto a model. Cancelling the event keeps the world and the player's item untouched.
 * <p>
 * Always called on the main thread.
 */
public final class PlaceableModelPlaceEvent extends PlayerEvent implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Location location;
    private final BlockFace face;
    private final ItemStack item;
    private boolean cancelled;

    public PlaceableModelPlaceEvent(Player player, Location location, BlockFace face, ItemStack item) {
        super(player);
        this.location = location.clone();
        this.face = face;
        this.item = item.clone();
    }

    /** Returns a copy of the placement point: the clicked point on a surface, or the base of a stacked model. */
    public Location getLocation() {
        return location.clone();
    }

    /** Returns the clicked block face; {@link BlockFace#UP} when stacking. */
    public BlockFace getBlockFace() {
        return face;
    }

    /** Returns a copy of the item that will be placed (amount 1). */
    public ItemStack getItem() {
        return item.clone();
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
