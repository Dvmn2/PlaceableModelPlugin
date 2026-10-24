package net.dvmn2.placeablemodelplugin;

import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import net.dvmn2.placeablemodelplugin.command.PlaceableModelCommand;
import net.dvmn2.placeablemodelplugin.config.DefinitionRegistry;
import net.dvmn2.placeablemodelplugin.config.LegacyKeys;
import net.dvmn2.placeablemodelplugin.listener.BlockInteractListener;
import net.dvmn2.placeablemodelplugin.listener.EntityInteractListener;
import net.dvmn2.placeablemodelplugin.listener.PlayerQuitListener;
import net.dvmn2.placeablemodelplugin.manager.PlacedModelManager;
import net.dvmn2.placeablemodelplugin.util.InteractionGuard;
import net.dvmn2.placeablemodelplugin.util.PluginKeys;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

/**
 * Entry point of PlaceableModelPlugin: places items with custom models as item displays and picks them up again.
 * <p>
 * The plugin keeps no files besides {@code config.yml}: placed models live entirely in the world's entities.
 */
public final class PlaceableModelPlugin extends JavaPlugin {

    private volatile PlaceableModelSettings settings;
    private volatile DefinitionRegistry registry;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        reloadFromConfig();

        PluginKeys keys = new PluginKeys(this);
        InteractionGuard guard = new InteractionGuard();
        PlacedModelManager manager = new PlacedModelManager(this, keys, () -> registry);

        getServer().getPluginManager().registerEvents(
                new BlockInteractListener(manager, guard, () -> registry), this);
        getServer().getPluginManager().registerEvents(
                new EntityInteractListener(manager, guard, () -> registry, () -> settings), this);
        getServer().getPluginManager().registerEvents(new PlayerQuitListener(guard), this);

        PlaceableModelCommand command = new PlaceableModelCommand(this, () -> registry);
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event ->
                event.registrar().register(
                        command.build(),
                        "Manage the PlaceableModelPlugin plugin",
                        List.of("pmodel")));

        getLogger().info("Enabled: " + registry.size() + " definition(s) loaded.");
    }

    /** Re-reads {@code config.yml} and swaps in a freshly built settings snapshot and registry. */
    public void reloadAll() {
        reloadConfig();
        reloadFromConfig();
    }

    private void reloadFromConfig() {
        FileConfiguration config = getConfig();
        LegacyKeys.warn(config, getLogger());
        PlaceableModelSettings newSettings = PlaceableModelSettings.parse(config, getLogger());
        Lang.setLanguage(newSettings.language());
        this.settings = newSettings;
        this.registry = DefinitionRegistry.parse(config, getLogger());
    }
}
