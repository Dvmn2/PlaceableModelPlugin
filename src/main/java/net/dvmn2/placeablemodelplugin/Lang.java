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
        NO_PERMISSION_INTERACT,
        SURFACE_NOT_ALLOWED,
        STACK_BLOCKED,
        STACK_LIMIT,
        PICKUP_BLOCKED_STACK,
        RELOADED,
        USAGE,
        ONLY_PLAYERS,
        EMPTY_HAND,
        HAND_NO_VALUE,
        HAND_NOT_CONFIGURED,
        HAND_READ_ONLY,
        INVALID_MATCH,
        VALUE_UNPARSEABLE,
        ENTRY_ADDED,
        ENTRY_REMOVED,
        ENTRY_EXISTS,
        ENTRY_IN_CONFIG,
        ENTRY_NOT_FOUND,
        PARAMETER_SET,
        PARAMETER_UNSET,
        PARAMETER_NOT_SET,
        ENTRY_INVALID,
        PROBLEM_LINE,
        STORE_UNAVAILABLE,
        SAVE_FAILED,
        LIST_HEADER,
        LIST_LINE,
        LIST_EMPTY,
        LIST_MORE,
        INFO_NOT_FOUND,
        INFO_HEADER,
        INFO_LINE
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
        put(Key.NO_PERMISSION_INTERACT,
                "<red>У вас нет прав, чтобы использовать этот предмет так.",
                "<red>You don't have permission to use this item this way.");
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
                "<red>Использование: /placeablemodel <reload|list|info|add|remove|set|unset>",
                "<red>Usage: /placeablemodel <reload|list|info|add|remove|set|unset>");
        put(Key.ONLY_PLAYERS,
                "<red>Эту команду могут использовать только игроки.",
                "<red>This command can only be used by players.");
        put(Key.EMPTY_HAND,
                "<red>Возьмите предмет в главную руку.",
                "<red>Hold an item in your main hand.");
        put(Key.HAND_NO_VALUE,
                "<red>У предмета в руке нет значения для списка <type>.",
                "<red>The held item has no value for the <type> list.");
        put(Key.HAND_NOT_CONFIGURED,
                "<red>Предмет в руке не настроен. Добавьте его: /placeablemodel add hand",
                "<red>The held item is not configured. Add it with /placeablemodel add hand");
        put(Key.HAND_READ_ONLY,
                "<red>Запись для предмета в руке описана в config.yml; командами такие записи не меняются.",
                "<red>The entry for the held item is defined in config.yml; commands do not edit such entries.");
        put(Key.INVALID_MATCH,
                "<red>Некорректное значение match для списка <type>: <match>",
                "<red>Invalid match value for the <type> list: <match>");
        put(Key.VALUE_UNPARSEABLE,
                "<red>Не удалось разобрать значение для <param>. Ожидается: <expected>",
                "<red>Cannot parse the value for <param>. Expected: <expected>");
        put(Key.ENTRY_ADDED,
                "<green>Запись добавлена: <yellow><type> <white><match><green>. Остальные значения берутся из defaults.",
                "<green>Entry added: <yellow><type> <white><match><green>. Other values come from defaults.");
        put(Key.ENTRY_REMOVED,
                "<green>Запись удалена: <yellow><type> <white><match><green>.",
                "<green>Entry removed: <yellow><type> <white><match><green>.");
        put(Key.ENTRY_EXISTS,
                "<red>Запись <type> <match> уже есть в <file>.",
                "<red>The entry <type> <match> already exists in <file>.");
        put(Key.ENTRY_IN_CONFIG,
                "<red>Запись <type> <match> уже описана в config.yml.",
                "<red>The entry <type> <match> is already defined in config.yml.");
        put(Key.ENTRY_NOT_FOUND,
                "<red>Запись <type> <match> не найдена в <file> (записи из config.yml командами не меняются).",
                "<red>The entry <type> <match> was not found in <file> "
                        + "(commands do not edit config.yml entries).");
        put(Key.PARAMETER_SET,
                "<green>Запись <yellow><type> <white><match><green>: <param> = <value>.",
                "<green>Entry <yellow><type> <white><match><green>: <param> = <value>.");
        put(Key.PARAMETER_UNSET,
                "<green>Запись <yellow><type> <white><match><green>: <param> сброшен, значение берётся из defaults.",
                "<green>Entry <yellow><type> <white><match><green>: <param> cleared, the value comes from defaults.");
        put(Key.PARAMETER_NOT_SET,
                "<red>У записи <type> <match> параметр <param> не задан.",
                "<red>The entry <type> <match> has no <param> set.");
        put(Key.ENTRY_INVALID,
                "<red>Значение отклонено, запись не изменена:",
                "<red>Value rejected, the entry was not changed:");
        put(Key.PROBLEM_LINE,
                "<gray> - <problem>",
                "<gray> - <problem>");
        put(Key.STORE_UNAVAILABLE,
                "<red>Файл <file> не удалось прочитать, правки командами отключены. Исправьте файл и выполните "
                        + "/placeablemodel reload.",
                "<red>Cannot read <file>, command edits are disabled. Fix the file and run /placeablemodel reload.");
        put(Key.SAVE_FAILED,
                "<red>Не удалось записать <file>, изменение отменено. Подробности в консоли.",
                "<red>Cannot write <file>, the change was rolled back. See the console for details.");
        put(Key.LIST_HEADER,
                "<gold><type> <gray>(<count>)",
                "<gold><type> <gray>(<count>)");
        put(Key.LIST_LINE,
                "<gray> - <white><match> <dark_gray>(<source>)",
                "<gray> - <white><match> <dark_gray>(<source>)");
        put(Key.LIST_EMPTY,
                "<gray>Записей нет.",
                "<gray>No entries.");
        put(Key.LIST_MORE,
                "<gray>...и ещё записей: <count>.",
                "<gray>...and <count> more.");
        put(Key.INFO_NOT_FOUND,
                "<red>Запись не найдена.",
                "<red>Entry not found.");
        put(Key.INFO_HEADER,
                "<gold>Запись <yellow><type> <white><match> <gray>(<source>)",
                "<gold>Entry <yellow><type> <white><match> <gray>(<source>)");
        put(Key.INFO_LINE,
                "<gray><name>: <white><value>",
                "<gray><name>: <white><value>");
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
