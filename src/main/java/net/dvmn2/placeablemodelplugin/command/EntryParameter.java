package net.dvmn2.placeablemodelplugin.command;

import net.dvmn2.placeablemodelplugin.config.Surface;
import org.bukkit.Material;
import org.bukkit.entity.ItemDisplay;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Entry parameters that commands can set, with the syntax of their values.
 * <p>
 * Parsing only turns command text into a YAML-friendly value. Ranges and allowed words are checked afterwards
 * by the same validation that reads {@code config.yml}, so the rules live in one place.
 */
public enum EntryParameter {
    BASE_ITEM("base-item", Kind.MATERIAL),
    SURFACES("placement.surfaces", Kind.SURFACES),
    STACKABLE("placement.stackable", Kind.BOOLEAN),
    MAX_STACK("placement.max-stack", Kind.INTEGER),
    STACK_PICKUP("placement.stack-pickup", Kind.WORD),
    SCALE("display.scale", Kind.SCALE),
    OFFSET("display.offset-blocks", Kind.TRIPLE),
    ROTATION("display.rotation-offset-degrees", Kind.NUMBER),
    PITCH("display.pitch-degrees", Kind.NUMBER),
    ALIGN_TO_SURFACE("display.align-to-surface", Kind.BOOLEAN),
    ITEM_TRANSFORM("display.item-transform", Kind.WORD),
    VIEW_RANGE("display.view-range", Kind.NUMBER),
    BRIGHTNESS("display.brightness", Kind.BRIGHTNESS),
    WIDTH("interaction.width-blocks", Kind.NUMBER),
    HEIGHT("interaction.height-blocks", Kind.NUMBER),
    Y_OFFSET("interaction.y-offset-blocks", Kind.NUMBER),
    RESPONSIVE("interaction.responsive", Kind.BOOLEAN),
    PLACE_SOUND("sounds.place.sound", Kind.SOUND),
    PLACE_VOLUME("sounds.place.volume", Kind.NUMBER),
    PLACE_PITCH("sounds.place.pitch", Kind.NUMBER),
    PICKUP_SOUND("sounds.pickup.sound", Kind.SOUND),
    PICKUP_VOLUME("sounds.pickup.volume", Kind.NUMBER),
    PICKUP_PITCH("sounds.pickup.pitch", Kind.NUMBER);

    /** Shape of a parameter value; {@link #getSyntax()} is shown to the admin when a value cannot be parsed. */
    public enum Kind {
        BOOLEAN("true|false"),
        INTEGER("<int>"),
        NUMBER("<number>"),
        SCALE("<n> | <x> <y> <z>"),
        TRIPLE("<x> <y> <z>"),
        BRIGHTNESS("<block> <sky>"),
        MATERIAL("<material>"),
        SURFACES("floor|wall|ceiling ..."),
        WORD("<word>"),
        SOUND("<sound id> | none");

        private final String syntax;

        Kind(String syntax) {
            this.syntax = syntax;
        }

        /** Language-neutral notation of the accepted value. */
        public String getSyntax() {
            return syntax;
        }
    }

    private static final Pattern SEPARATORS = Pattern.compile("[\\s,]+");
    private static final int VECTOR_COMPONENTS = 3;
    private static final int BRIGHTNESS_COMPONENTS = 2;
    /** Command word that disables a sound; stored as the empty string the config uses for that. */
    private static final String NO_SOUND_WORD = "none";

    private final String path;
    private final Kind kind;

    EntryParameter(String path, Kind kind) {
        this.path = path;
        this.kind = kind;
    }

    /** Dotted config path of the parameter relative to an entry; also the command literal. */
    public String getPath() {
        return path;
    }

    public Kind getKind() {
        return kind;
    }

    /**
     * Turns command text into a value that can be stored in {@code models.yml}.
     *
     * @return the value, or null when the text does not have the syntax of {@link #getKind()}
     */
    public @Nullable Object parse(String raw) {
        String text = raw.trim();
        if (text.isEmpty()) {
            return null;
        }
        return switch (kind) {
            case BOOLEAN -> parseBoolean(text);
            case INTEGER -> parseInteger(text);
            case NUMBER -> parseNumber(text);
            case SCALE -> parseScale(text);
            case TRIPLE -> parseTriple(text);
            case BRIGHTNESS -> parseBrightness(text);
            case MATERIAL -> parseMaterial(text);
            case SURFACES -> parseSurfaces(text);
            case WORD -> SEPARATORS.split(text).length == 1 ? text : null;
            case SOUND -> NO_SOUND_WORD.equalsIgnoreCase(text) ? "" : text;
        };
    }

    /** Words offered as tab completion for the value; empty when the value is free-form. */
    public List<String> suggestions() {
        return switch (kind) {
            case BOOLEAN -> List.of("true", "false");
            case SURFACES -> Arrays.stream(Surface.values())
                    .map(surface -> surface.name().toLowerCase(Locale.ROOT))
                    .toList();
            case SOUND -> List.of(NO_SOUND_WORD);
            case WORD -> this == STACK_PICKUP ? List.of("all", "top-only") : transformNames();
            case INTEGER, NUMBER, SCALE, TRIPLE, BRIGHTNESS, MATERIAL -> List.of();
        };
    }

    private static List<String> transformNames() {
        return Arrays.stream(ItemDisplay.ItemDisplayTransform.values())
                .map(ItemDisplay.ItemDisplayTransform::name)
                .toList();
    }

    private static @Nullable Boolean parseBoolean(String text) {
        if (text.equalsIgnoreCase("true")) {
            return Boolean.TRUE;
        }
        return text.equalsIgnoreCase("false") ? Boolean.FALSE : null;
    }

    private static @Nullable Integer parseInteger(String text) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException ex) {
            return null; // Not a whole number: reported to the admin as an unparseable value.
        }
    }

    private static @Nullable Double parseNumber(String text) {
        try {
            return Double.parseDouble(text);
        } catch (NumberFormatException ex) {
            return null; // Not a number: reported to the admin as an unparseable value.
        }
    }

    private static @Nullable List<Double> parseNumbers(String[] tokens) {
        List<Double> numbers = new ArrayList<>();
        for (String token : tokens) {
            Double number = parseNumber(token);
            if (number == null) {
                return null;
            }
            numbers.add(number);
        }
        return numbers;
    }

    private static @Nullable Object parseScale(String text) {
        String[] tokens = SEPARATORS.split(text);
        if (tokens.length == 1) {
            return parseNumber(tokens[0]);
        }
        return tokens.length == VECTOR_COMPONENTS ? parseNumbers(tokens) : null;
    }

    private static @Nullable List<Double> parseTriple(String text) {
        String[] tokens = SEPARATORS.split(text);
        return tokens.length == VECTOR_COMPONENTS ? parseNumbers(tokens) : null;
    }

    private static @Nullable Map<String, Object> parseBrightness(String text) {
        String[] tokens = SEPARATORS.split(text);
        if (tokens.length != BRIGHTNESS_COMPONENTS) {
            return null;
        }
        Integer block = parseInteger(tokens[0]);
        Integer sky = parseInteger(tokens[1]);
        if (block == null || sky == null) {
            return null;
        }
        Map<String, Object> brightness = new LinkedHashMap<>();
        brightness.put("block", block);
        brightness.put("sky", sky);
        return brightness;
    }

    private static @Nullable String parseMaterial(String text) {
        Material material = Material.matchMaterial(text);
        return material != null && material.isItem() ? material.name() : null;
    }

    private static @Nullable List<String> parseSurfaces(String text) {
        Set<String> surfaces = new LinkedHashSet<>();
        for (String token : SEPARATORS.split(text)) {
            Surface surface = Surface.parse(token);
            if (surface == null) {
                return null;
            }
            surfaces.add(surface.name().toLowerCase(Locale.ROOT));
        }
        return List.copyOf(surfaces);
    }
}
