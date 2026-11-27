package net.dvmn2.placeablemodelplugin.manager;

import net.dvmn2.placeablemodelplugin.Permissions;
import net.dvmn2.placeablemodelplugin.PlaceableModelPlugin;
import net.dvmn2.placeablemodelplugin.config.ItemActionDefinition;
import net.dvmn2.placeablemodelplugin.config.ItemActionDefinition.Audience;
import net.dvmn2.placeablemodelplugin.config.ItemActionDefinition.Music;
import net.dvmn2.placeablemodelplugin.config.ItemActionDefinition.MusicMode;
import net.dvmn2.placeablemodelplugin.config.ItemActionDefinition.Result;
import net.dvmn2.placeablemodelplugin.config.ItemActionDefinition.ToolUse;
import net.dvmn2.placeablemodelplugin.config.ItemActionMatch;
import net.dvmn2.placeablemodelplugin.config.ItemActionRegistry;
import net.dvmn2.placeablemodelplugin.config.PlaceableDefinition.SoundSpec;
import net.dvmn2.placeablemodelplugin.event.PlaceableModelItemActionEvent;
import net.dvmn2.placeablemodelplugin.util.PlayerItems;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.sound.SoundStop;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Runs item actions and owns the state of music that can be stopped again.
 * <p>
 * Music sessions are kept per player (music started from an item in hand, at most one per player) and per
 * placed model (at most one per hitbox). A session remembers who was sent the sound, so that exactly those
 * players get the stop. Sessions are not saved: after a restart nothing is playing.
 * <p>
 * Lifecycle: {@link #start()} schedules the check for removed models, {@link #shutdown()} stops all music.
 * Main thread only.
 */
public final class ItemActionManager {

    /** Scheduler ticks per second. */
    private static final long TICKS_PER_SECOND = 20L;
    /** Period of the check that ends the music of removed models, ticks (2 seconds). */
    private static final long MODEL_CHECK_PERIOD_TICKS = 40L;

    /** One running track and everyone who was sent it. */
    private static final class Session {

        private final UUID ownerId;
        private final boolean model;
        private final String soundId;
        private final Key key;
        private final Sound.Source source;
        private final Set<UUID> listeners;
        private @Nullable BukkitTask endTask;

        private Session(UUID ownerId, boolean model, String soundId, Key key, Sound.Source source,
                        Set<UUID> listeners) {
            this.ownerId = ownerId;
            this.model = model;
            this.soundId = soundId;
            this.key = key;
            this.source = source;
            this.listeners = listeners;
        }
    }

    private final PlaceableModelPlugin plugin;
    private final Supplier<ItemActionRegistry> registry;
    private final Map<UUID, Session> playerSessions = new HashMap<>();
    private final Map<UUID, Session> modelSessions = new HashMap<>();
    private @Nullable BukkitTask checkTask;

    public ItemActionManager(PlaceableModelPlugin plugin, Supplier<ItemActionRegistry> registry) {
        this.plugin = plugin;
        this.registry = registry;
    }

    // ---------- Lifecycle ----------

    /** Starts the periodic check for placed models that no longer exist. */
    public void start() {
        checkTask = plugin.getServer().getScheduler().runTaskTimer(
                plugin, this::endMusicOfRemovedModels, MODEL_CHECK_PERIOD_TICKS, MODEL_CHECK_PERIOD_TICKS);
    }

    /** Cancels the check task and stops all music. */
    public void shutdown() {
        if (checkTask != null) {
            checkTask.cancel();
            checkTask = null;
        }
        for (Session session : new ArrayList<>(playerSessions.values())) {
            stop(session);
        }
        for (Session session : new ArrayList<>(modelSessions.values())) {
            stop(session);
        }
    }

    // ---------- Actions in hand ----------

    /** Finds the action that applies to the player's hands and sneaking state, or null. */
    public @Nullable ItemActionMatch find(Player player) {
        PlayerInventory inventory = player.getInventory();
        return registry.get().find(inventory.getItemInMainHand(), inventory.getItemInOffHand(), player.isSneaking());
    }

    /** Runs the matched action: changes the target, wears the tool, plays the sound, toggles the music. */
    public ItemActionResult perform(Player player, ItemActionMatch match) {
        if (!player.hasPermission(Permissions.INTERACT)) {
            return ItemActionResult.NO_PERMISSION;
        }
        PlayerInventory inventory = player.getInventory();
        ItemActionDefinition action = match.definition();
        EquipmentSlot toolSlot = match.toolSlot();
        ItemStack tool = toolSlot == null ? null : inventory.getItem(toolSlot);
        if (callCancellable(new PlaceableModelItemActionEvent(
                player, inventory.getItem(match.targetSlot()), tool, null))) {
            return ItemActionResult.CANCELLED;
        }

        if (action.result() != null) {
            convert(player, match.targetSlot(), action.result());
        }
        if (toolSlot != null) {
            wearTool(player, toolSlot, action.toolUse());
        }
        playUseSound(player, action.useSound());
        if (action.music() != null) {
            toggleMusic(player, action.music());
        }
        return ItemActionResult.PERFORMED;
    }

    // ---------- Placed models ----------

    /** Returns true when a placed model of this item plays music (the stored item decides, not the hand). */
    public boolean hasPlacedMusic(ItemStack stored) {
        return registry.get().findPlacedMusic(stored) != null;
    }

    /**
     * Switches the music of a placed model: starts it for players in range, or stops it again.
     *
     * @param model  hitbox of the model
     * @param stored item stored in the hitbox
     */
    public ItemActionResult toggleModelMusic(Player player, Interaction model, ItemStack stored) {
        ItemActionDefinition action = registry.get().findPlacedMusic(stored);
        if (action == null || action.music() == null) {
            return ItemActionResult.NOT_APPLICABLE;
        }
        if (!player.hasPermission(Permissions.INTERACT)) {
            return ItemActionResult.NO_PERMISSION;
        }
        if (callCancellable(new PlaceableModelItemActionEvent(player, stored, null, model.getLocation()))) {
            return ItemActionResult.CANCELLED;
        }

        Music music = action.music();
        Session current = modelSessions.get(model.getUniqueId());
        if (current != null) {
            stop(current);
            if (isToggledOff(music, current)) {
                return ItemActionResult.PERFORMED;
            }
        }
        Collection<Player> nearby = model.getWorld().getNearbyPlayers(model.getLocation(), music.radiusBlocks());
        begin(model.getUniqueId(), true, model, music, nearby);
        return ItemActionResult.PERFORMED;
    }

    /** Ends the music of a model that is being removed. */
    public void onModelRemoved(UUID interactionId) {
        Session session = modelSessions.get(interactionId);
        if (session != null) {
            stop(session);
        }
    }

    /**
     * Called when the player placed an item as a model: music of the same track that the player carries
     * is stopped, so it does not keep following the player while the model stands on the floor.
     */
    public void onItemPlaced(Player player, ItemStack placed) {
        ItemActionDefinition action = registry.get().findPlacedMusic(placed);
        Session own = playerSessions.get(player.getUniqueId());
        if (action != null && action.music() != null && own != null
                && own.soundId.equals(action.music().sound().key())) {
            stop(own);
        }
    }

    // ---------- Player lifecycle ----------

    /** Stops the player's music and forgets the player as a listener. */
    public void onPlayerLeft(Player player) {
        endOwnMusic(player);
        forgetListener(player.getUniqueId());
    }

    /** Stops the music that follows the player. */
    public void onPlayerDied(Player player) {
        endOwnMusic(player);
    }

    /** Stops the music that follows the player; the player no longer hears music of the old world. */
    public void onWorldChanged(Player player) {
        endOwnMusic(player);
        forgetListener(player.getUniqueId());
    }

    // ---------- Private ----------

    private void convert(Player player, EquipmentSlot slot, Result result) {
        PlayerInventory inventory = player.getInventory();
        ItemStack target = inventory.getItem(slot);
        ItemStack converted = result.applyTo(target.asOne());
        if (target.getAmount() <= 1) {
            inventory.setItem(slot, converted);
            return;
        }
        if (player.getGameMode() != GameMode.CREATIVE) {
            target.setAmount(target.getAmount() - 1);
        }
        PlayerItems.giveOrDrop(player, converted);
    }

    private void wearTool(Player player, EquipmentSlot slot, ToolUse use) {
        if (player.getGameMode() == GameMode.CREATIVE) {
            return;
        }
        if (use.consume()) {
            ItemStack tool = player.getInventory().getItem(slot);
            if (tool.getAmount() <= 1) {
                player.getInventory().setItem(slot, null);
            } else {
                tool.setAmount(tool.getAmount() - 1);
            }
        } else if (use.damage() > 0) {
            player.damageItemStack(slot, use.damage());
        }
    }

    private void playUseSound(Player player, @Nullable SoundSpec spec) {
        if (spec == null) {
            return;
        }
        Location at = player.getEyeLocation();
        at.getWorld().playSound(at, spec.key(), SoundCategory.PLAYERS, spec.volume(), spec.pitch());
    }

    private void toggleMusic(Player player, Music music) {
        Session current = playerSessions.get(player.getUniqueId());
        if (current != null) {
            stop(current);
            if (isToggledOff(music, current)) {
                return;
            }
        }
        Collection<Player> listeners = music.audience() == Audience.SELF
                ? List.of(player)
                : player.getWorld().getNearbyPlayers(player.getLocation(), music.radiusBlocks());
        begin(player.getUniqueId(), false, player, music, listeners);
    }

    /** True when a second use of the same track in {@code toggle} mode only stops it. */
    private static boolean isToggledOff(Music music, Session stopped) {
        return music.mode() == MusicMode.TOGGLE && stopped.soundId.equals(music.sound().key());
    }

    /** Sends the sound to the listeners, with {@code emitter} as its source, and records the session. */
    private void begin(UUID ownerId, boolean model, Entity emitter, Music music,
                       Collection<? extends Player> listeners) {
        SoundSpec spec = music.sound();
        Key key = Key.key(spec.key());
        Sound sound = Sound.sound(key, music.source(), spec.volume(), spec.pitch());

        Set<UUID> heard = new HashSet<>();
        for (Player listener : listeners) {
            listener.playSound(sound, emitter);
            heard.add(listener.getUniqueId());
        }
        Session session = new Session(ownerId, model, spec.key(), key, music.source(), heard);
        (model ? modelSessions : playerSessions).put(ownerId, session);
        if (music.durationSeconds() > 0) {
            session.endTask = plugin.getServer().getScheduler().runTaskLater(
                    plugin, () -> forget(session), music.durationSeconds() * TICKS_PER_SECOND);
        }
    }

    /** Ends a session whose track finished by itself: nothing to stop on the clients. */
    private void forget(Session session) {
        session.endTask = null;
        (session.model ? modelSessions : playerSessions).remove(session.ownerId, session);
    }

    /** Ends a session: stops the track for everyone who was sent it. */
    private void stop(Session session) {
        if (session.endTask != null) {
            session.endTask.cancel();
            session.endTask = null;
        }
        (session.model ? modelSessions : playerSessions).remove(session.ownerId, session);
        SoundStop stop = SoundStop.namedOnSource(session.key, session.source);
        for (UUID id : session.listeners) {
            Player listener = plugin.getServer().getPlayer(id);
            if (listener != null) {
                listener.stopSound(stop);
            }
        }
    }

    private void endOwnMusic(Player player) {
        Session own = playerSessions.get(player.getUniqueId());
        if (own != null) {
            stop(own);
        }
    }

    private void forgetListener(UUID player) {
        for (Session session : playerSessions.values()) {
            session.listeners.remove(player);
        }
        for (Session session : modelSessions.values()) {
            session.listeners.remove(player);
        }
    }

    private void endMusicOfRemovedModels() {
        if (modelSessions.isEmpty()) {
            return;
        }
        List<Session> gone = new ArrayList<>();
        for (Session session : modelSessions.values()) {
            Entity entity = plugin.getServer().getEntity(session.ownerId);
            if (entity == null || !entity.isValid()) {
                gone.add(session);
            }
        }
        for (Session session : gone) {
            stop(session);
        }
    }

    /** Calls the event and returns true when a listener cancelled it. */
    private <T extends Event & Cancellable> boolean callCancellable(T event) {
        plugin.getServer().getPluginManager().callEvent(event);
        return event.isCancelled();
    }
}
