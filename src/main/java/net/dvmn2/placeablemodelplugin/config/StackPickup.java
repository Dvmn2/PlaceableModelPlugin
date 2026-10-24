package net.dvmn2.placeablemodelplugin.config;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * What happens when a model in a stack is picked up.
 */
public enum StackPickup {
    /** Picking up a model also picks up everything stacked above it. */
    ALL,
    /** Only the topmost model can be picked up. */
    TOP_ONLY;

    /** Parses a config value ({@code all} or {@code top-only}); returns null for unknown values. */
    public static @Nullable StackPickup parse(String value) {
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT).replace('-', '_'));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
