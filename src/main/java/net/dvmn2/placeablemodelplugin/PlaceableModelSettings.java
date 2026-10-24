package net.dvmn2.placeablemodelplugin;

import org.bukkit.configuration.ConfigurationSection;

import java.util.Locale;
import java.util.Set;
import java.util.logging.Logger;

/**
 * Immutable snapshot of the {@code settings} section of {@code config.yml}.
 *
 * @param language            message language: {@code ru}, {@code en} or {@code auto}
 * @param placeThroughModels  whether a click on a placed model places the held item on the block behind it
 */
public record PlaceableModelSettings(String language, boolean placeThroughModels) {

    private static final String ROOT = "settings.";
    private static final String DEFAULT_LANGUAGE = "auto";
    private static final boolean DEFAULT_PLACE_THROUGH_MODELS = true;
    private static final Set<String> LANGUAGES = Set.of("auto", "ru", "en");

    /** Reads the settings; invalid values are logged and replaced with defaults. */
    public static PlaceableModelSettings parse(ConfigurationSection config, Logger log) {
        String language = config.getString(ROOT + "language", DEFAULT_LANGUAGE).trim().toLowerCase(Locale.ROOT);
        if (!LANGUAGES.contains(language)) {
            log.warning("settings.language must be one of auto, ru, en, got '" + language
                    + "'; using " + DEFAULT_LANGUAGE);
            language = DEFAULT_LANGUAGE;
        }
        return new PlaceableModelSettings(
                language,
                config.getBoolean(ROOT + "place-through-models", DEFAULT_PLACE_THROUGH_MODELS));
    }
}
