package net.dvmn2.placeablemodelplugin.event;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Called before an item action runs: an item in hand changes, a sound plays, or music is switched on or off.
 * Cancelling the event keeps the items, the sounds and the music untouched.
 * <p>
 * Always called on the main thread.
 */
public final class PlaceableModelItemActionEvent extends PlayerEvent implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final ItemStack target;
    private final @Nullable ItemStack tool;
    private final @Nullable Location modelLocation;
    private boolean cancelled;

    public PlaceableModelItemActionEvent(Player player, ItemStack target, @Nullable ItemStack tool,
                                         @Nullable Location modelLocation) {
        super(player);
        this.target = target.clone();
        this.tool = tool == null ? null : tool.clone();
        this.modelLocation = modelLocation == null ? null : modelLocation.clone();
    }

    /** Returns a copy of the item the action changes or plays music for (the whole stack in hand). */
    public ItemStack getTarget() {
        return target.clone();
    }

    /** Returns a copy of the tool in the other hand, or null for a single-item action. */
    public @Nullable ItemStack getTool() {
        return tool == null ? null : tool.clone();
    }

    /** Returns a copy of the model's location when the music of a placed model is toggled, otherwise null. */
    public @Nullable Location getModelLocation() {
        return modelLocation == null ? null : modelLocation.clone();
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
