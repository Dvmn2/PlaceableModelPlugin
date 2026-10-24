package net.dvmn2.placeablemodelplugin.listener;

import net.dvmn2.placeablemodelplugin.Lang;
import net.dvmn2.placeablemodelplugin.Permissions;
import net.dvmn2.placeablemodelplugin.config.DefinitionRegistry;
import net.dvmn2.placeablemodelplugin.config.PlaceableDefinition;
import net.dvmn2.placeablemodelplugin.manager.PlaceResult;
import net.dvmn2.placeablemodelplugin.manager.PlacedModelManager;
import net.dvmn2.placeablemodelplugin.util.InteractionGuard;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.function.Supplier;

/**
 * Right click on a block with a model item in the main hand places the model on that block.
 * <p>
 * Runs after protection plugins (HIGH priority, cancelled events are ignored), so a region that
 * denies the click also denies the placement. Sneaking lets the player place against interactable
 * blocks such as chests.
 */
public final class BlockInteractListener implements Listener {

    /** Center of a block along one axis, blocks. */
    private static final double BLOCK_CENTER = 0.5;

    private final PlacedModelManager manager;
    private final InteractionGuard guard;
    private final Supplier<DefinitionRegistry> registry;

    public BlockInteractListener(PlacedModelManager manager, InteractionGuard guard,
                                 Supplier<DefinitionRegistry> registry) {
        this.manager = manager;
        this.guard = guard;
        this.registry = registry;
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Block clicked = event.getClickedBlock();
        BlockFace face = event.getBlockFace();
        if (clicked == null) {
            return;
        }

        Player player = event.getPlayer();
        ItemStack held = player.getInventory().getItemInMainHand();
        PlaceableDefinition def = registry.get().find(held);
        if (def == null) {
            return;
        }
        // Without sneaking, interactable blocks (chests, doors) keep their normal behavior.
        if (!player.isSneaking() && clicked.getType().isInteractable()) {
            return;
        }

        // Cancel the click so the held item does not do anything else in vanilla.
        event.setCancelled(true);

        if (!player.hasPermission(Permissions.PLACE)) {
            if (guard.tryConsume(player, InteractionGuard.Action.BLOCK_DENIED)) {
                player.sendMessage(Lang.get(Lang.Key.NO_PERMISSION_PLACE, player));
            }
            return;
        }
        if (!guard.tryConsume(player, InteractionGuard.Action.BLOCK_PLACE)) {
            return;
        }

        PlaceResult result = manager.place(player, clickPoint(event, clicked, face), face, held, def);
        if (result == PlaceResult.SUCCESS) {
            manager.consumeOne(player);
        } else {
            ResultMessages.send(player, result);
        }
    }

    /** The exact clicked point, or the middle of the clicked face when the server did not report one. */
    private static Location clickPoint(PlayerInteractEvent event, Block clicked, BlockFace face) {
        Location exact = event.getInteractionPoint();
        if (exact != null) {
            return exact;
        }
        return clicked.getLocation().add(
                BLOCK_CENTER + face.getModX() * BLOCK_CENTER,
                BLOCK_CENTER + face.getModY() * BLOCK_CENTER,
                BLOCK_CENTER + face.getModZ() * BLOCK_CENTER);
    }
}
