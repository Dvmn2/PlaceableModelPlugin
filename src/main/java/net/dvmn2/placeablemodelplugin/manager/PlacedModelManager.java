package net.dvmn2.placeablemodelplugin.manager;

import net.dvmn2.placeablemodelplugin.PlaceableModelPlugin;
import net.dvmn2.placeablemodelplugin.config.DefinitionRegistry;
import net.dvmn2.placeablemodelplugin.config.PlaceableDefinition;
import net.dvmn2.placeablemodelplugin.config.PlaceableDefinition.Appearance;
import net.dvmn2.placeablemodelplugin.config.PlaceableDefinition.Hitbox;
import net.dvmn2.placeablemodelplugin.config.PlaceableDefinition.SoundSpec;
import net.dvmn2.placeablemodelplugin.config.StackPickup;
import net.dvmn2.placeablemodelplugin.event.PlaceableModelPickupEvent;
import net.dvmn2.placeablemodelplugin.event.PlaceableModelPlaceEvent;
import net.dvmn2.placeablemodelplugin.util.PlayerItems;
import net.dvmn2.placeablemodelplugin.util.PluginKeys;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Creates and removes "ItemDisplay (appearance) + Interaction (hitbox)" pairs in the world.
 * <p>
 * Display entities cannot be clicked, so every model gets an invisible Interaction entity next to it.
 * The original item (with all components) is stored in the Interaction's PDC and returned to the player
 * on pickup without loss. The manager has no runtime state of its own: everything lives in the entities,
 * so there is nothing to start or shut down.
 * <p>
 * Main thread only.
 */
public final class PlacedModelManager {

    /** Maximum number of models scanned in one stack (guards against endless loops). */
    private static final int MAX_STACK_SCAN = 64;
    /** Distance past a hitbox edge where the neighbouring hitbox is probed, blocks. */
    private static final double ADJACENT_PROBE_EPSILON_BLOCKS = 0.01;
    /** Half-size of the entity search box around a probe point, blocks. */
    private static final double PROBE_SEARCH_RADIUS_BLOCKS = 0.1;
    /** Radius for finding a display whose UUID link is lost, blocks. */
    private static final double PARTNER_SEARCH_RADIUS_BLOCKS = 4.0;

    private final PlaceableModelPlugin plugin;
    private final PluginKeys keys;
    private final Supplier<DefinitionRegistry> registry;
    private final ItemActionManager itemActions;

    public PlacedModelManager(PlaceableModelPlugin plugin, PluginKeys keys, Supplier<DefinitionRegistry> registry,
                              ItemActionManager itemActions) {
        this.plugin = plugin;
        this.keys = keys;
        this.registry = registry;
        this.itemActions = itemActions;
    }

    // ------------------------------------------------------------------
    //  Placing
    // ------------------------------------------------------------------

    /**
     * Places a model on the point {@code point} of the clicked face {@code face}.
     *
     * @return the outcome; on {@link PlaceResult#SUCCESS} the caller consumes the held item
     */
    public PlaceResult place(Player player, Location point, BlockFace face, ItemStack held,
                             PlaceableDefinition def) {
        World world = point.getWorld();
        if (world == null) {
            return PlaceResult.INVALID_LOCATION;
        }
        if (!def.allows(face)) {
            return PlaceResult.SURFACE_NOT_ALLOWED;
        }
        Location origin = new Location(world, point.getX(), point.getY(), point.getZ());
        ItemStack single = held.asOne();
        if (callCancellable(new PlaceableModelPlaceEvent(player, origin, face, single))) {
            return PlaceResult.CANCELLED;
        }
        Quaternionf baseRotation = computeRotation(face, player.getLocation().getYaw(), def);
        spawnPair(origin, baseRotation, single, def);
        itemActions.onItemPlaced(player, single);
        return PlaceResult.SUCCESS;
    }

    /**
     * Places a model on top of the stack that contains {@code clicked}: the bottom of the new hitbox
     * matches the top of the stack's highest hitbox. Horizontally the model is centered on the stack,
     * the orientation is the same as when placing on a floor.
     *
     * @return the outcome; on {@link PlaceResult#SUCCESS} the caller consumes the held item
     */
    public PlaceResult placeOnTop(Player player, Interaction clicked, ItemStack held, PlaceableDefinition def) {
        Interaction below = findStackTop(clicked, def);
        if (below == null) {
            return PlaceResult.NO_ROOM;
        }
        int maxStack = def.placement().maxStack();
        if (maxStack > 0 && stackHeight(below, def) >= maxStack) {
            return PlaceResult.STACK_LIMIT;
        }

        World world = below.getWorld();
        Location belowLoc = below.getLocation();
        double interactionBottom = belowLoc.getY() + below.getInteractionHeight();

        Quaternionf baseRotation = computeRotation(BlockFace.UP, player.getLocation().getYaw(), def);
        Vector3f offsetWorld = baseRotation.transform(new Vector3f(def.appearance().offset()));

        // Inverse of spawnPair: the hitbox bottom must satisfy
        //   interactionLoc.y = visualCenter.y + yOffset - height / 2 = interactionBottom
        Hitbox hitbox = def.hitbox();
        double centerY = interactionBottom - hitbox.yOffset() + hitbox.height() / 2.0;
        Location origin = new Location(world,
                belowLoc.getX() - offsetWorld.x,
                centerY - offsetWorld.y,
                belowLoc.getZ() - offsetWorld.z);

        ItemStack single = held.asOne();
        if (callCancellable(new PlaceableModelPlaceEvent(player, origin, BlockFace.UP, single))) {
            return PlaceResult.CANCELLED;
        }
        spawnPair(origin, baseRotation, single, def);
        itemActions.onItemPlaced(player, single);
        return PlaceResult.SUCCESS;
    }

    /**
     * Spawns the ItemDisplay + Interaction pair.
     *
     * @param origin       position of the display entity
     * @param baseRotation model orientation without the extra pitch
     */
    private void spawnPair(Location origin, Quaternionf baseRotation, ItemStack single, PlaceableDefinition def) {
        World world = origin.getWorld();
        Appearance look = def.appearance();
        Hitbox hitbox = def.hitbox();

        // The offset is computed in the model's frame WITHOUT pitch, and the pitch is applied on top:
        // the model tilts around its own center and the center does not depend on the pitch.
        Vector3f offsetWorld = baseRotation.transform(new Vector3f(look.offset()));
        Quaternionf rotation = new Quaternionf(baseRotation)
                .rotateX((float) Math.toRadians(look.pitch()));

        Location visualCenter = origin.clone().add(offsetWorld.x, offsetWorld.y, offsetWorld.z);

        // An Interaction box grows upward from the entity position, so shift it down by half
        // of its height to align the box center with the model center.
        Location interactionLoc = visualCenter.clone()
                .add(0, hitbox.yOffset() - hitbox.height() / 2.0, 0);

        UUID modelId = UUID.randomUUID();

        ItemDisplay display = world.spawn(origin, ItemDisplay.class, entity -> {
            entity.setItemStack(single);
            entity.setItemDisplayTransform(look.itemTransform());
            entity.setBillboard(Display.Billboard.FIXED);
            entity.setViewRange(look.viewRange());
            if (look.brightness() != null) {
                entity.setBrightness(look.brightness());
            }
            entity.setTransformation(new Transformation(
                    offsetWorld, rotation, new Vector3f(look.scale()), new Quaternionf()));

            PersistentDataContainer pdc = entity.getPersistentDataContainer();
            pdc.set(keys.type(), PersistentDataType.STRING, PluginKeys.TYPE_DISPLAY);
            pdc.set(keys.modelId(), PersistentDataType.STRING, modelId.toString());
        });

        Interaction interaction;
        try {
            interaction = world.spawn(interactionLoc, Interaction.class, entity -> {
                entity.setInteractionWidth(hitbox.width());
                entity.setInteractionHeight(hitbox.height());
                entity.setResponsive(hitbox.responsive());

                PersistentDataContainer pdc = entity.getPersistentDataContainer();
                pdc.set(keys.type(), PersistentDataType.STRING, PluginKeys.TYPE_INTERACTION);
                pdc.set(keys.modelId(), PersistentDataType.STRING, modelId.toString());
                pdc.set(keys.partner(), PersistentDataType.STRING, display.getUniqueId().toString());
                pdc.set(keys.item(), PersistentDataType.BYTE_ARRAY, single.serializeAsBytes());
            });
        } catch (RuntimeException ex) {
            // Do not leave a display without a hitbox behind, then let the caller see the failure.
            display.remove();
            throw ex;
        }

        display.getPersistentDataContainer().set(
                keys.partner(), PersistentDataType.STRING, interaction.getUniqueId().toString());

        playSound(visualCenter, def.sounds().place());
    }

    // ------------------------------------------------------------------
    //  Stacks
    // ------------------------------------------------------------------

    /** Returns true when the entity is a hitbox created by this plugin. */
    public boolean isPlacedInteraction(Interaction interaction) {
        return PluginKeys.TYPE_INTERACTION.equals(
                interaction.getPersistentDataContainer().get(keys.type(), PersistentDataType.STRING));
    }

    /**
     * Reads the original item stored in the hitbox of a placed model.
     *
     * @return a copy of the item, or null when the data is missing or cannot be read
     */
    public @Nullable ItemStack readStoredItem(Interaction interaction) {
        byte[] bytes = interaction.getPersistentDataContainer().get(keys.item(), PersistentDataType.BYTE_ARRAY);
        if (bytes == null) {
            return null;
        }
        try {
            return ItemStack.deserializeBytes(bytes);
        } catch (RuntimeException ex) {
            // Stored data is untrusted: report it and let the caller fall back.
            Location loc = interaction.getLocation();
            plugin.getLogger().warning("Failed to deserialize the stored item of the model at "
                    + loc.getWorld().getName() + " " + loc.getBlockX() + " " + loc.getBlockY() + " "
                    + loc.getBlockZ() + ": " + ex.getMessage());
            return null;
        }
    }

    /**
     * Checks that the placed model {@code interaction} is the item described by {@code def}
     * (config entries are compared, not NBT).
     */
    public boolean isSameModel(Interaction interaction, PlaceableDefinition def) {
        ItemStack stored = readStoredItem(interaction);
        return stored != null && registry.get().find(stored) == def;
    }

    /**
     * Climbs the stack above {@code start} while the model above is the same item and returns the topmost one.
     *
     * @return the topmost model, or null when a model of another item sits on top (no room)
     * or the stack is taller than the scan limit
     */
    private @Nullable Interaction findStackTop(Interaction start, PlaceableDefinition def) {
        Interaction current = start;
        for (int i = 0; i < MAX_STACK_SCAN; i++) {
            Interaction above = findAdjacent(current, true);
            if (above == null) {
                return current;
            }
            if (!isSameModel(above, def)) {
                return null;
            }
            current = above;
        }
        return null;
    }

    /**
     * Counts consecutive models of the same item, ending with {@code top} and going down.
     * A model of another item under the stack (a table, for example) is not counted.
     */
    private int stackHeight(Interaction top, PlaceableDefinition def) {
        int count = 1;
        Interaction current = top;
        for (int i = 0; i < MAX_STACK_SCAN; i++) {
            Interaction below = findAdjacent(current, false);
            if (below == null || !isSameModel(below, def)) {
                break;
            }
            count++;
            current = below;
        }
        return count;
    }

    /** All models resting directly on each other above {@code start}, bottom to top, whatever the item. */
    private List<Interaction> collectAbove(Interaction start) {
        List<Interaction> result = new ArrayList<>();
        Interaction current = start;
        for (int i = 0; i < MAX_STACK_SCAN; i++) {
            Interaction above = findAdjacent(current, true);
            if (above == null) {
                break;
            }
            result.add(above);
            current = above;
        }
        return result;
    }

    /**
     * Finds a placed model whose hitbox touches the hitbox of {@code current} from above or below
     * (the point just above or below its center is probed).
     */
    private @Nullable Interaction findAdjacent(Interaction current, boolean above) {
        Location loc = current.getLocation();
        double y = above
                ? loc.getY() + current.getInteractionHeight() + ADJACENT_PROBE_EPSILON_BLOCKS
                : loc.getY() - ADJACENT_PROBE_EPSILON_BLOCKS;
        Vector probe = new Vector(loc.getX(), y, loc.getZ());
        Location probeLoc = new Location(current.getWorld(), probe.getX(), probe.getY(), probe.getZ());

        for (Entity nearby : current.getWorld().getNearbyEntities(
                probeLoc, PROBE_SEARCH_RADIUS_BLOCKS, PROBE_SEARCH_RADIUS_BLOCKS, PROBE_SEARCH_RADIUS_BLOCKS)) {
            if (nearby instanceof Interaction other
                    && !other.getUniqueId().equals(current.getUniqueId())
                    && isPlacedInteraction(other)
                    && other.getBoundingBox().contains(probe)) {
                return other;
            }
        }
        return null;
    }


    /**
     * Model orientation. The rotation lives in the transformation rather than in the entity yaw,
     * because models can also be laid onto walls and ceilings.
     * <ul>
     *     <li>UP: stands on the floor, facing the player;</li>
     *     <li>DOWN: hangs upside down;</li>
     *     <li>side faces: the top of the model points away from the wall.</li>
     * </ul>
     * With {@code align-to-surface: false} the model always stands upright. The extra
     * {@code display.pitch-degrees} is not included here: it is added separately and is unrelated
     * to the player's pitch (only the player's yaw is used).
     */
    private Quaternionf computeRotation(BlockFace face, float playerYaw, PlaceableDefinition def) {
        float facingYaw = playerYaw + 180f + def.appearance().rotationOffset();
        Quaternionf q = new Quaternionf();

        if (!def.appearance().alignToSurface() || face == BlockFace.UP) {
            return q.rotateY((float) Math.toRadians(-facingYaw));
        }
        if (face == BlockFace.DOWN) {
            return q.rotateY((float) Math.toRadians(-facingYaw)).rotateX((float) Math.PI);
        }

        // Side face: the model's local +Y becomes the face normal.
        float theta = (float) Math.atan2(face.getModX(), face.getModZ());
        return q.rotateY(theta)
                .rotateX((float) (Math.PI / 2.0))
                .rotateY((float) Math.PI)                                                  // model face points up
                .rotateY((float) Math.toRadians(-def.appearance().rotationOffset()));      // extra turn along the wall
    }

    // ------------------------------------------------------------------
    //  Picking up
    // ------------------------------------------------------------------

    /** One model about to be removed: its hitbox, its display (if found) and the item to return. */
    private record Removal(Interaction interaction, @Nullable Entity display, @Nullable ItemStack item) {
    }

    /**
     * Removes the model and returns the original item to the player. When other models are stacked above,
     * the behavior depends on {@code placement.stack-pickup}: {@code all} picks up everything,
     * {@code top-only} refuses the pickup.
     */
    public PickupResult pickup(Player player, Interaction interaction) {
        DefinitionRegistry current = registry.get();
        ItemStack clickedItem = readStoredItem(interaction);
        PlaceableDefinition def = clickedItem != null ? current.find(clickedItem) : null;
        // The entry may have been removed from the config after placing: fall back to the defaults.
        StackPickup mode = def != null ? def.placement().stackPickup() : current.getDefaultStackPickup();
        SoundSpec sound = def != null ? def.sounds().pickup() : current.getDefaultPickupSound();

        List<Interaction> above = collectAbove(interaction);
        if (!above.isEmpty() && mode == StackPickup.TOP_ONLY) {
            return PickupResult.BLOCKED_BY_STACK;
        }

        List<Removal> removals = new ArrayList<>(above.size() + 1);
        removals.add(prepareRemoval(interaction));
        for (Interaction extra : above) {
            removals.add(prepareRemoval(extra));
        }

        List<ItemStack> items = new ArrayList<>(removals.size());
        for (Removal removal : removals) {
            if (removal.item() != null && !removal.item().getType().isAir()) {
                items.add(removal.item());
            }
        }
        Location soundLoc = interaction.getLocation().add(0, interaction.getInteractionHeight() / 2.0, 0);
        if (callCancellable(new PlaceableModelPickupEvent(player, interaction.getLocation(), items))) {
            return PickupResult.CANCELLED;
        }

        for (Removal removal : removals) {
            itemActions.onModelRemoved(removal.interaction().getUniqueId());
            removal.interaction().remove();
            if (removal.display() != null) {
                removal.display().remove();
            }
        }
        // If the data is damaged there is no item: the entities are just removed so they do not get in the way.
        for (ItemStack item : items) {
            PlayerItems.giveOrDrop(player, item);
        }

        playSound(soundLoc, sound);
        return PickupResult.SUCCESS;
    }

    private Removal prepareRemoval(Interaction interaction) {
        ItemStack item = readStoredItem(interaction);
        Entity display = findDisplay(interaction);
        if (item == null && display instanceof ItemDisplay itemDisplay) {
            item = itemDisplay.getItemStack(); // fallback
        }
        return new Removal(interaction, display, item);
    }

    /**
     * Finds the paired ItemDisplay: first by UUID, then (fallback) by the shared model id among nearby entities.
     */
    private @Nullable Entity findDisplay(Interaction interaction) {
        PersistentDataContainer pdc = interaction.getPersistentDataContainer();
        String partnerRaw = pdc.get(keys.partner(), PersistentDataType.STRING);
        if (partnerRaw != null) {
            try {
                Entity partner = plugin.getServer().getEntity(UUID.fromString(partnerRaw));
                if (partner instanceof ItemDisplay) {
                    return partner;
                }
            } catch (IllegalArgumentException ignored) {
                // Broken UUID: search the neighbourhood instead.
            }
        }

        String modelId = pdc.get(keys.modelId(), PersistentDataType.STRING);
        if (modelId == null) {
            return null;
        }
        for (Entity nearby : interaction.getNearbyEntities(
                PARTNER_SEARCH_RADIUS_BLOCKS, PARTNER_SEARCH_RADIUS_BLOCKS, PARTNER_SEARCH_RADIUS_BLOCKS)) {
            if (!(nearby instanceof ItemDisplay)) {
                continue;
            }
            PersistentDataContainer other = nearby.getPersistentDataContainer();
            if (PluginKeys.TYPE_DISPLAY.equals(other.get(keys.type(), PersistentDataType.STRING))
                    && modelId.equals(other.get(keys.modelId(), PersistentDataType.STRING))) {
                return nearby;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------
    //  Helpers
    // ------------------------------------------------------------------

    /** Takes one item from the player's main hand; creative mode keeps the stack. */
    public void consumeOne(Player player) {
        if (player.getGameMode() == GameMode.CREATIVE) {
            return;
        }
        ItemStack current = player.getInventory().getItemInMainHand();
        if (current.getAmount() <= 1) {
            player.getInventory().setItemInMainHand(null);
        } else {
            current.setAmount(current.getAmount() - 1);
        }
    }

    /** Calls the event and returns true when a listener cancelled it. */
    private <T extends Event & Cancellable> boolean callCancellable(T event) {
        plugin.getServer().getPluginManager().callEvent(event);
        return event.isCancelled();
    }

    private void playSound(Location location, @Nullable SoundSpec spec) {
        if (spec == null || location.getWorld() == null) {
            return;
        }
        location.getWorld().playSound(location, spec.key(), SoundCategory.BLOCKS, spec.volume(), spec.pitch());
    }
}
