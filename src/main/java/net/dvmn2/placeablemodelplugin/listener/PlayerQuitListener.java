package net.dvmn2.placeablemodelplugin.listener;

import net.dvmn2.placeablemodelplugin.util.InteractionGuard;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

/**
 * Drops per-player debounce state when the player leaves.
 */
public final class PlayerQuitListener implements Listener {

    private final InteractionGuard guard;

    public PlayerQuitListener(InteractionGuard guard) {
        this.guard = guard;
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        guard.clear(event.getPlayer().getUniqueId());
    }
}
