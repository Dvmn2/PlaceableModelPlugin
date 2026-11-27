package net.dvmn2.placeablemodelplugin.listener;

import net.dvmn2.placeablemodelplugin.Lang;
import net.dvmn2.placeablemodelplugin.Permissions;
import net.dvmn2.placeablemodelplugin.PlaceableModelSettings;
import net.dvmn2.placeablemodelplugin.config.DefinitionRegistry;
import net.dvmn2.placeablemodelplugin.config.ItemActionMatch;
import net.dvmn2.placeablemodelplugin.config.PlaceableDefinition;
import net.dvmn2.placeablemodelplugin.manager.ItemActionManager;
import net.dvmn2.placeablemodelplugin.manager.PickupResult;
import net.dvmn2.placeablemodelplugin.manager.PlaceResult;
import net.dvmn2.placeablemodelplugin.manager.PlacedModelManager;
import net.dvmn2.placeablemodelplugin.util.InteractionGuard;
import org.bukkit.Location;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.RayTraceResult;

import java.util.function.Supplier;

/**
 * Right click on the Interaction entity of a placed model:
 * <ul>
 *     <li>items in hand that have an {@code item-actions} entry: the action runs (it wins over everything below);</li>
 *     <li>empty main hand and sneaking, the model's item has {@code music.placed}: the model's music is switched;</li>
 *     <li>empty main hand: pick the model up (the original item is returned);</li>
 *     <li>the same item in hand, {@code placement.stackable: true} and the player is not sneaking:
 *     the item is placed on top of the stack;</li>
 *     <li>another model item in hand and {@code settings.place-through-models} is on: the item is placed
 *     on the block behind the hitbox (otherwise the hitbox would stop models from being placed side by side).</li>
 * </ul>
 * The event is always cancelled so the click does not leak into vanilla logic.
 */
public final class EntityInteractListener implements Listener {

    /** Reach of the block ray trace used to place through a model, blocks. */
    private static final double REACH_BLOCKS = 5.0;

    private final PlacedModelManager manager;
    private final ItemActionManager itemActions;
    private final InteractionGuard guard;
    private final Supplier<DefinitionRegistry> registry;
    private final Supplier<PlaceableModelSettings> settings;

    public EntityInteractListener(PlacedModelManager manager, ItemActionManager itemActions,
                                  InteractionGuard guard, Supplier<DefinitionRegistry> registry,
                                  Supplier<PlaceableModelSettings> settings) {
        this.manager = manager;
        this.itemActions = itemActions;
        this.guard = guard;
        this.registry = registry;
        this.settings = settings;
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void onEntityInteract(PlayerInteractEntityEvent event) {
        // PlayerInteractAtEntityEvent is a subclass fired for the same click: handle only the base event.
        if (event instanceof PlayerInteractAtEntityEvent || event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        if (!(event.getRightClicked() instanceof Interaction interaction)
                || !manager.isPlacedInteraction(interaction)) {
            return; // someone else's Interaction entity
        }

        event.setCancelled(true);

        Player player = event.getPlayer();
        if (!guard.tryConsume(player, InteractionGuard.Action.ENTITY_USE)) {
            return;
        }

        ItemStack held = player.getInventory().getItemInMainHand();
        if (held.getType().isAir()) {
            if (!player.isSneaking() || !handleModelMusic(player, interaction)) {
                handlePickup(player, interaction);
            }
        } else {
            handleHeldItem(player, interaction, held);
        }
    }

    /**
     * Switches the music of the model when its item has {@code music.placed}.
     *
     * @return true when the click was used for the music, false when the model has no music
     */
    private boolean handleModelMusic(Player player, Interaction interaction) {
        ItemStack stored = manager.readStoredItem(interaction);
        if (stored == null || !itemActions.hasPlacedMusic(stored)) {
            return false;
        }
        // The same guard as for clicks in the air: the client may also send a use-item click for this press.
        if (guard.tryConsume(player, InteractionGuard.Action.ITEM_ACTION)) {
            ResultMessages.send(player, itemActions.toggleModelMusic(player, interaction, stored));
        }
        return true;
    }

    private void handlePickup(Player player, Interaction interaction) {
        if (!player.hasPermission(Permissions.PICKUP)) {
            player.sendMessage(Lang.get(Lang.Key.NO_PERMISSION_PICKUP, player));
            return;
        }
        PickupResult result = manager.pickup(player, interaction);
        ResultMessages.send(player, result);
    }

    private void handleHeldItem(Player player, Interaction interaction, ItemStack held) {
        ItemActionMatch match = itemActions.find(player);
        if (match != null) {
            if (guard.tryConsume(player, InteractionGuard.Action.ITEM_ACTION)) {
                ResultMessages.send(player, itemActions.perform(player, match));
            }
            return;
        }

        PlaceableDefinition def = registry.get().find(held);
        if (def == null) {
            return;
        }
        if (!player.hasPermission(Permissions.PLACE)) {
            player.sendMessage(Lang.get(Lang.Key.NO_PERMISSION_PLACE, player));
            return;
        }

        // Same item, stacking allowed, player not sneaking: place on top.
        // With Shift the click works as a regular "place through the model".
        if (def.placement().stackable()
                && def.allows(BlockFace.UP)
                && !player.isSneaking()
                && manager.isSameModel(interaction, def)) {
            applyPlaceResult(player, manager.placeOnTop(player, interaction, held, def));
            return;
        }

        if (settings.get().placeThroughModels()) {
            placeThrough(player, held, def);
        }
    }

    private void placeThrough(Player player, ItemStack held, PlaceableDefinition def) {
        // The ray only hits blocks: entities (including our hitbox) are ignored.
        RayTraceResult hit = player.rayTraceBlocks(REACH_BLOCKS);
        if (hit == null || hit.getHitBlock() == null || hit.getHitBlockFace() == null) {
            return;
        }
        Location point = hit.getHitPosition().toLocation(player.getWorld());
        applyPlaceResult(player, manager.place(player, point, hit.getHitBlockFace(), held, def));
    }

    private void applyPlaceResult(Player player, PlaceResult result) {
        if (result == PlaceResult.SUCCESS) {
            manager.consumeOne(player);
        } else {
            ResultMessages.send(player, result);
        }
    }
}
