package net.dvmn2.placeablemodelplugin.config;

import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.Set;

/**
 * One parsed config entry: how to recognise the item and how the placed model looks and behaves.
 * <p>
 * Vector fields are mutable JOML objects owned by the definition; callers MUST copy them before modifying.
 *
 * @param type       how {@code values} are matched against the item
 * @param values     normalized match values
 * @param baseItem   optional extra filter: the held item must be of this material, null for any material
 * @param placement  where and how the model may be placed
 * @param appearance display entity settings
 * @param hitbox     interaction entity settings
 * @param sounds     place / pickup sounds
 */
public record PlaceableDefinition(
        DefinitionType type,
        Set<String> values,
        @Nullable Material baseItem,
        Placement placement,
        Appearance appearance,
        Hitbox hitbox,
        SoundSet sounds) {

    /**
     * Placement rules.
     *
     * @param surfaces    allowed surfaces
     * @param stackable   whether the model can be stacked on top of itself
     * @param maxStack    maximum stack height, 0 means unlimited
     * @param stackPickup pickup behavior for stacks
     */
    public record Placement(Set<Surface> surfaces, boolean stackable, int maxStack, StackPickup stackPickup) {
    }

    /**
     * Item display settings.
     *
     * @param scale          display scale
     * @param offset         display offset from the placement point, blocks, in the model's rotated frame
     * @param rotationOffset extra yaw, degrees
     * @param pitch          extra pitch, degrees
     * @param alignToSurface whether the model rotates to face away from the clicked surface
     * @param itemTransform  item display transform
     * @param viewRange      view range multiplier
     * @param brightness     fixed brightness, null to use world light
     */
    public record Appearance(
            Vector3f scale,
            Vector3f offset,
            float rotationOffset,
            float pitch,
            boolean alignToSurface,
            ItemDisplay.ItemDisplayTransform itemTransform,
            float viewRange,
            Display.@Nullable Brightness brightness) {
    }

    /**
     * Interaction entity (hitbox) settings.
     *
     * @param width      hitbox width, blocks
     * @param height     hitbox height, blocks
     * @param yOffset    vertical hitbox offset, blocks
     * @param responsive whether the hitbox gives a swing response to clicks
     */
    public record Hitbox(float width, float height, float yOffset, boolean responsive) {
    }

    /**
     * Sounds played by the model; null means no sound.
     */
    public record SoundSet(@Nullable SoundSpec place, @Nullable SoundSpec pickup) {
    }

    /**
     * One sound.
     *
     * @param key    namespaced sound id
     * @param volume volume
     * @param pitch  pitch
     */
    public record SoundSpec(String key, float volume, float pitch) {
    }

    /** Returns true when the model may be placed on the given clicked face. */
    public boolean allows(BlockFace face) {
        return placement.surfaces().contains(Surface.of(face));
    }
}
