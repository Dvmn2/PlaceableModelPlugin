package net.dvmn2.placeablemodelplugin.util;

import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Debounces repeated handling of one physical click per player and action.
 * <p>
 * Main thread only. Entries are bounded by (players x actions) and removed on quit via {@link #clear(UUID)}.
 */
public final class InteractionGuard {

    /** Actions that are debounced independently of each other. */
    public enum Action {
        BLOCK_PLACE,
        BLOCK_DENIED,
        ENTITY_USE,
        ITEM_ACTION
    }

    /** Debounce window, nanoseconds (100 ms). */
    private static final long DEBOUNCE_WINDOW_NANOS = 100_000_000L;

    private record Key(UUID player, Action action) {
    }

    private final Map<Key, Long> lastHandledAt = new HashMap<>();

    /**
     * Records the action and tells whether it should be handled.
     *
     * @return true for the first call within the debounce window
     */
    public boolean tryConsume(Player player, Action action) {
        long now = System.nanoTime();
        Long previous = lastHandledAt.put(new Key(player.getUniqueId(), action), now);
        return previous == null || now - previous > DEBOUNCE_WINDOW_NANOS;
    }

    /** Forgets all entries of the player. */
    public void clear(UUID player) {
        lastHandledAt.keySet().removeIf(key -> key.player().equals(player));
    }
}
