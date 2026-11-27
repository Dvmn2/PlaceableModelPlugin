package net.dvmn2.placeablemodelplugin;

import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import net.dvmn2.placeablemodelplugin.command.PlaceableModelCommand;
import net.dvmn2.placeablemodelplugin.config.DefinitionRegistry;
import net.dvmn2.placeablemodelplugin.config.ItemActionRegistry;
import net.dvmn2.placeablemodelplugin.config.LegacyKeys;
import net.dvmn2.placeablemodelplugin.listener.BlockInteractListener;
import net.dvmn2.placeablemodelplugin.listener.EntityInteractListener;
import net.dvmn2.placeablemodelplugin.listener.ItemActionListener;
import net.dvmn2.placeablemodelplugin.listener.PlayerQuitListener;
import net.dvmn2.placeablemodelplugin.manager.ItemActionManager;
import net.dvmn2.placeablemodelplugin.manager.PlacedModelManager;
import net.dvmn2.placeablemodelplugin.storage.ModelEntryStore;
import net.dvmn2.placeablemodelplugin.util.InteractionGuard;
import net.dvmn2.placeablemodelplugin.util.PluginKeys;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.logging.Logger;

/**
 * Entry point of PlaceableModelPlugin: places items with custom models as item displays and picks them up again.
 * <p>
 * The plugin keeps no files besides {@code config.yml} and the command-managed {@code models.yml}:
 * placed models live entirely in the world's entities. Item actions (items that change or play music
 * when used) are read from {@code config.yml}; only their music sessions are kept in memory.
 */
public final class PlaceableModelPlugin extends JavaPlugin {

    private volatile PlaceableModelSettings settings;
    private volatile DefinitionRegistry registry;
    private volatile ItemActionRegistry actionRegistry;
    private ModelEntryStore store;
    private ItemActionManager itemActions;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        store = new ModelEntryStore(getDataFolder().toPath(), getLogger());
        reloadFromConfig();

        PluginKeys keys = new PluginKeys(this);
        InteractionGuard guard = new InteractionGuard();
        itemActions = new ItemActionManager(this, () -> actionRegistry);
        itemActions.start();
        PlacedModelManager manager = new PlacedModelManager(this, keys, () -> registry, itemActions);

        // Item actions go first: a matching action cancels the click before the block listener can place the item.
        getServer().getPluginManager().registerEvents(new ItemActionListener(itemActions, guard), this);
        getServer().getPluginManager().registerEvents(
                new BlockInteractListener(manager, guard, () -> registry), this);
        getServer().getPluginManager().registerEvents(
                new EntityInteractListener(manager, itemActions, guard, () -> registry, () -> settings), this);
        getServer().getPluginManager().registerEvents(new PlayerQuitListener(guard), this);

        PlaceableModelCommand command = new PlaceableModelCommand(this, () -> registry, store);
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event ->
                event.registrar().register(
                        command.build(),
                        "Manage the PlaceableModelPlugin plugin",
                        List.of("pmodel")));

        getLogger().info("Enabled: " + registry.size() + " definition(s) and "
                + actionRegistry.size() + " item action(s) loaded.");
    }

    @Override
    public void onDisable() {
        if (itemActions != null) {
            itemActions.shutdown();
        }
    }

    /** Re-reads {@code config.yml} and {@code models.yml} and swaps in a fresh settings snapshot and registry. */
    public void reloadAll() {
        reloadConfig();
        reloadFromConfig();
    }

    /**
     * Rebuilds the registry from the already loaded config and the store's current entries, e.g. after a command
     * edit. Warnings are not repeated: the files were already reported when they were loaded.
     */
    public void rebuildRegistry() {
        Logger silent = Logger.getAnonymousLogger();
        silent.setUseParentHandlers(false);
        this.registry = buildRegistry(silent);
    }

    private void reloadFromConfig() {
        FileConfiguration config = getConfig();
        LegacyKeys.warn(config, getLogger());
        PlaceableModelSettings newSettings = PlaceableModelSettings.parse(config, getLogger());
        Lang.setLanguage(newSettings.language());
        this.settings = newSettings;
        store.load();
        this.registry = buildRegistry(getLogger());
        this.actionRegistry = ItemActionRegistry.parse(config, getLogger());
    }

    private DefinitionRegistry buildRegistry(Logger log) {
        return DefinitionRegistry.parse(getConfig(), store.snapshot(), ModelEntryStore.FILE_NAME, log);
    }
}
