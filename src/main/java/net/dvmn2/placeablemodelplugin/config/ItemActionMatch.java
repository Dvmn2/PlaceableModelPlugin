package net.dvmn2.placeablemodelplugin.config;

import org.bukkit.inventory.EquipmentSlot;
import org.jetbrains.annotations.Nullable;

/**
 * The outcome of matching the player's hands against the item actions.
 *
 * @param definition the action that applies
 * @param targetSlot hand that holds the item the action changes
 * @param toolSlot   hand that holds the tool, null for a single-item action
 */
public record ItemActionMatch(ItemActionDefinition definition, EquipmentSlot targetSlot,
                              @Nullable EquipmentSlot toolSlot) {
}
