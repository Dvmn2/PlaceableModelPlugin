package net.dvmn2.placeablemodelplugin.command;

import net.dvmn2.placeablemodelplugin.config.PlaceableDefinition;
import net.dvmn2.placeablemodelplugin.config.PlaceableDefinition.SoundSpec;
import net.dvmn2.placeablemodelplugin.config.Surface;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Turns the effective values of an entry (after {@code defaults} were applied) into short text lines.
 * The names and values are config notation, not translatable text.
 */
final class EntryInfo {

    /** One line of the description. */
    record Line(String name, String value) {
    }

    private static final String NONE = "-";

    private EntryInfo() {
    }

    static List<Line> describe(PlaceableDefinition def) {
        List<Line> lines = new ArrayList<>();
        lines.add(new Line("base-item", def.baseItem() == null ? NONE : def.baseItem().name()));

        PlaceableDefinition.Placement placement = def.placement();
        lines.add(new Line("placement", "surfaces=" + surfaces(placement)
                + " stackable=" + placement.stackable()
                + " max-stack=" + placement.maxStack()
                + " stack-pickup=" + placement.stackPickup().name().toLowerCase(Locale.ROOT).replace('_', '-')));

        PlaceableDefinition.Appearance look = def.appearance();
        lines.add(new Line("display.shape", "scale=" + vector(look.scale())
                + " offset-blocks=" + vector(look.offset())
                + " rotation-offset-degrees=" + look.rotationOffset()
                + " pitch-degrees=" + look.pitch()));
        lines.add(new Line("display.render", "align-to-surface=" + look.alignToSurface()
                + " item-transform=" + look.itemTransform().name()
                + " view-range=" + look.viewRange()
                + " brightness=" + (look.brightness() == null
                        ? NONE
                        : look.brightness().getBlockLight() + "/" + look.brightness().getSkyLight())));

        PlaceableDefinition.Hitbox hitbox = def.hitbox();
        lines.add(new Line("interaction", "width-blocks=" + hitbox.width()
                + " height-blocks=" + hitbox.height()
                + " y-offset-blocks=" + hitbox.yOffset()
                + " responsive=" + hitbox.responsive()));

        lines.add(new Line("sounds", "place=" + sound(def.sounds().place())
                + " pickup=" + sound(def.sounds().pickup())));
        return lines;
    }

    private static String surfaces(PlaceableDefinition.Placement placement) {
        List<String> names = new ArrayList<>();
        for (Surface surface : Surface.values()) {
            if (placement.surfaces().contains(surface)) {
                names.add(surface.name().toLowerCase(Locale.ROOT));
            }
        }
        return String.join(",", names);
    }

    private static String vector(Vector3f vector) {
        return "[" + vector.x + ", " + vector.y + ", " + vector.z + "]";
    }

    private static String sound(@Nullable SoundSpec sound) {
        return sound == null ? NONE : sound.key() + " (volume " + sound.volume() + ", pitch " + sound.pitch() + ")";
    }
}
