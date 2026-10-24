package net.dvmn2.placeablemodelplugin.config;

import org.bukkit.block.BlockFace;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Surface a model may be placed on, derived from the clicked block face.
 */
public enum Surface {
    FLOOR,
    CEILING,
    WALL;

    /** Maps a clicked block face to a surface; sloped and unknown faces count as walls. */
    public static Surface of(BlockFace face) {
        return switch (face) {
            case UP -> FLOOR;
            case DOWN -> CEILING;
            default -> WALL;
        };
    }

    /** Parses a config value case-insensitively; returns null for unknown values. */
    public static @Nullable Surface parse(String value) {
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
