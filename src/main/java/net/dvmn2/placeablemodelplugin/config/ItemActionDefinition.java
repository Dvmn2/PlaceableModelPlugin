package net.dvmn2.placeablemodelplugin.config;

import net.dvmn2.placeablemodelplugin.config.PlaceableDefinition.SoundSpec;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * One parsed {@code item-actions} entry: which items trigger it and what it does.
 * <p>
 * An action with a {@code tool} is a two-item action (the target changes, the tool is in the other hand);
 * an action without a tool works on a single item.
 *
 * @param target   the item that changes (or plays music)
 * @param tool     the item in the other hand, null for a single-item action
 * @param mainHand which item has to be in the main hand
 * @param sneak    whether the player has to sneak
 * @param result   how the target item changes, null for no change
 * @param toolUse  what happens to the tool
 * @param useSound sound played at the player, null for none
 * @param music    long sound with state, null for none
 */
public record ItemActionDefinition(
        ItemMatcher target,
        @Nullable ItemMatcher tool,
        MainHand mainHand,
        boolean sneak,
        @Nullable Result result,
        ToolUse toolUse,
        @Nullable SoundSpec useSound,
        @Nullable Music music) {

    /** Which of the two items must be in the main hand. */
    public enum MainHand {
        ANY,
        TARGET,
        TOOL
    }

    /** What a second use does while the music of the same player or model is playing. */
    public enum MusicMode {
        /** The same track is stopped; a different track replaces the old one. */
        TOGGLE,
        /** The old track is always stopped and the track starts again. */
        RESTART
    }

    /** Who hears music that is started from an item in hand. */
    public enum Audience {
        SELF,
        NEARBY
    }

    /**
     * Changes applied to the target item; null fields keep the current value.
     *
     * @param material        new material
     * @param customModelData new first string of {@code custom_model_data}
     * @param itemModel       new {@code item_model}
     * @param name            new custom name
     * @param lore            new lore; an empty list clears it
     */
    public record Result(
            @Nullable Material material,
            @Nullable String customModelData,
            @Nullable NamespacedKey itemModel,
            @Nullable Component name,
            @Nullable List<Component> lore) {

        public Result {
            lore = lore == null ? null : List.copyOf(lore);
        }

        /** Returns a changed copy of the item; the argument is not modified when the material changes. */
        public ItemStack applyTo(ItemStack single) {
            ItemStack item = material == null ? single : single.withType(material);
            ItemMeta meta = item.getItemMeta();
            if (meta == null) {
                return item;
            }
            if (customModelData != null) {
                CustomModelDataComponent component = meta.getCustomModelDataComponent();
                List<String> strings = new ArrayList<>(component.getStrings());
                if (strings.isEmpty()) {
                    strings.add(customModelData);
                } else {
                    strings.set(0, customModelData);
                }
                component.setStrings(strings);
                meta.setCustomModelDataComponent(component);
            }
            if (itemModel != null) {
                meta.setItemModel(itemModel);
            }
            if (name != null) {
                meta.displayName(name);
            }
            if (lore != null) {
                meta.lore(lore.isEmpty() ? null : lore);
            }
            item.setItemMeta(meta);
            return item;
        }
    }

    /**
     * What an action does to its tool.
     *
     * @param damage  durability points taken, 0 for none; ignored when {@code consume} is true
     * @param consume whether one tool is used up
     */
    public record ToolUse(int damage, boolean consume) {
    }

    /**
     * A long sound that is tracked, so it can be stopped again.
     *
     * @param sound           sound id, volume and pitch
     * @param source          sound category of the player's volume slider
     * @param mode            what a second use does
     * @param audience        who hears music started from an item in hand
     * @param radiusBlocks    listener radius for {@link Audience#NEARBY} and for placed models, blocks
     * @param durationSeconds length of the track, seconds, 0 when unknown
     * @param placed          whether a placed model of the item plays this music
     */
    public record Music(
            SoundSpec sound,
            Sound.Source source,
            MusicMode mode,
            Audience audience,
            float radiusBlocks,
            int durationSeconds,
            boolean placed) {
    }

    /**
     * Checks the hands against this action.
     * <p>
     * A single-item action looks at the main hand, or at the off hand when the main hand is empty
     * (an item in the off hand must not steal clicks meant for the main hand). A two-item action needs
     * both hands filled; {@link #mainHand} limits which item may be in the main hand.
     *
     * @return the matching slots, or null when the hands do not match
     */
    public @Nullable ItemActionMatch match(ItemStack main, ItemStack off) {
        boolean mainEmpty = main.getType().isAir();
        if (tool == null) {
            ItemStack held = mainEmpty ? off : main;
            if (!target.matches(held)) {
                return null;
            }
            return new ItemActionMatch(this, mainEmpty ? EquipmentSlot.OFF_HAND : EquipmentSlot.HAND, null);
        }
        if (mainEmpty || off.getType().isAir()) {
            return null;
        }
        if (mainHand != MainHand.TOOL && target.matches(main) && tool.matches(off)) {
            return new ItemActionMatch(this, EquipmentSlot.HAND, EquipmentSlot.OFF_HAND);
        }
        if (mainHand != MainHand.TARGET && target.matches(off) && tool.matches(main)) {
            return new ItemActionMatch(this, EquipmentSlot.OFF_HAND, EquipmentSlot.HAND);
        }
        return null;
    }
}
