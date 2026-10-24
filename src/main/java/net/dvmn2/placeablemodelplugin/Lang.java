package net.dvmn2.placeablemodelplugin;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/**
 * Player-facing messages in Russian and English, written in MiniMessage.
 * <p>
 * The language comes from {@code settings.language}: {@code ru} / {@code en} force a language,
 * {@code auto} uses the player's client locale (the console always gets English).
 * Thread-safe: the only mutable state is the volatile language setting.
 */
public final class Lang {

    public enum Key {
        NO_PERMISSION_PLACE,
        NO_PERMISSION_PICKUP,
        SURFACE_NOT_ALLOWED,
        STACK_BLOCKED,
        STACK_LIMIT,
        PICKUP_BLOCKED_STACK,
        RELOADED,
        USAGE
    }

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final Map<Key, String> RU = new EnumMap<>(Key.class);
    private static final Map<Key, String> EN = new EnumMap<>(Key.class);

    private static volatile String language = "auto";

    static {
        put(Key.NO_PERMISSION_PLACE,
                "<red>У вас нет прав, чтобы ставить этот предмет.",
                "<red>You don't have permission to place this item.");
        put(Key.NO_PERMISSION_PICKUP,
                "<red>У вас нет прав, чтобы подбирать этот предмет.",
                "<red>You don't have permission to pick this item up.");
        put(Key.SURFACE_NOT_ALLOWED,
                "<red>Этот предмет нельзя поставить на эту поверхность.",
                "<red>This item cannot be placed on this surface.");
        put(Key.STACK_BLOCKED,
                "<red>Сверху нет места для установки.",
                "<red>There is no room to place this on top.");
        put(Key.STACK_LIMIT,
                "<red>Достигнута максимальная высота стопки.",
                "<red>Maximum stack height reached.");
        put(Key.PICKUP_BLOCKED_STACK,
                "<red>Сначала уберите предметы, стоящие сверху.",
                "<red>Remove the items on top first.");
        put(Key.RELOADED,
                "<green>Конфигурация перезагружена. Загружено записей: <count>.",
                "<green>Configuration reloaded. Entries loaded: <count>.");
        put(Key.USAGE,
                "<red>Использование: /placeablemodel reload",
                "<red>Usage: /placeablemodel reload");
        verify();
    }

    private Lang() {
    }

    /** Sets the language mode: {@code ru}, {@code en} or {@code auto}; blank or null means {@code auto}. */
    public static void setLanguage(String value) {
        language = value == null || value.isBlank() ? "auto" : value.toLowerCase(Locale.ROOT);
    }

    /**
     * Builds a message for the given recipient.
     *
     * @param key       message key
     * @param sender    recipient, used to pick the language in {@code auto} mode
     * @param resolvers placeholders; all dynamic data MUST be passed through these
     */
    public static Component get(Key key, CommandSender sender, TagResolver... resolvers) {
        return MM.deserialize(table(sender).get(key), resolvers);
    }

    private static void put(Key key, String ru, String en) {
        RU.put(key, ru);
        EN.put(key, en);
    }

    private static void verify() {
        for (Key key : Key.values()) {
            if (!RU.containsKey(key) || !EN.containsKey(key)) {
                throw new IllegalStateException("Missing translation for " + key);
            }
        }
    }

    private static Map<Key, String> table(CommandSender sender) {
        return switch (language) {
            case "ru" -> RU;
            case "en" -> EN;
            default -> sender instanceof Player player
                    && "ru".equalsIgnoreCase(player.locale().getLanguage()) ? RU : EN;
        };
    }
}
