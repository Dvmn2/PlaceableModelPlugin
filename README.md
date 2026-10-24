# PlaceableModelPlugin

Paper plugin that places items with custom models as item displays and picks them back up. Companion client mod: none.

## Requirements
- Minecraft 1.21.11, Paper, Java 21
- No plugin dependencies

## Build and run
```bash
./gradlew build      # build/libs/PlaceableModelPlugin-2.0.0.jar
./gradlew runServer  # Paper 1.21.11 test server
```

## Architecture
| Class | Responsibility |
|---|---|
| `PlaceableModelPlugin` | composition root: loads settings, builds the registry, wires listeners and the command |
| `PlaceableModelSettings` | immutable snapshot of the `settings` section (`language`, `place-through-models`) |
| `Lang` | ru/en messages in MiniMessage; the only static holder (current language) |
| `Permissions` | permission node constants |
| `config.DefinitionRegistry` | immutable index of config entries and item lookup; swapped as a whole on reload |
| `config.DefinitionParser` | parses entry lists, validates values, applies defaults; invalid values are logged with their key path |
| `config.PlaceableDefinition` | one parsed entry (`Placement`, `Appearance`, `Hitbox`, `SoundSet` records) |
| `config.LegacyKeys` | reports 1.x snake_case keys that are no longer read |
| `manager.PlacedModelManager` | spawns and removes display + interaction pairs, stack logic, fires events; no runtime state |
| `manager.PlaceResult`, `manager.PickupResult` | outcomes of placing and picking up |
| `listener.BlockInteractListener` | right click on a block: place |
| `listener.EntityInteractListener` | right click on a model: pick up, stack, place through |
| `listener.PlayerQuitListener` | clears debounce state of the player |
| `listener.ResultMessages` | maps outcomes to player feedback |
| `command.PlaceableModelCommand` | `/placeablemodel reload` (alias `/pmodel`) |
| `event.PlaceableModelPlaceEvent`, `event.PlaceableModelPickupEvent` | cancellable events for other plugins |
| `util.PluginKeys` | PDC keys, built from the plugin instance |
| `util.InteractionGuard` | per-player click debounce |

Threading: everything runs on the main thread; the plugin has no async tasks.

Lifecycle: `onEnable` runs `saveDefaultConfig()`, parses settings and the registry (language is applied there), builds the manager, registers listeners, registers the command and logs one line. There is nothing to stop in `onDisable`: the manager keeps no state, placed models live in the world. `reloadAll()` re-reads `config.yml` and swaps in a new settings snapshot and registry; existing models are not touched.

## Public API
There is no service. Other plugins can react to two cancellable events, both called on the main thread before the world or the player's inventory is changed.

| Event | Fired when | Data |
|---|---|---|
| `PlaceableModelPlaceEvent` | a model is about to be placed (block click, place through a model, stacking) | `getPlayer()`, `getLocation()`, `getBlockFace()` (`UP` when stacking), `getItem()` (copy, amount 1) |
| `PlaceableModelPickupEvent` | a model, with the models above it when `stack-pickup` is `all`, is about to be picked up | `getPlayer()`, `getLocation()`, `getItems()` (copies, bottom model first) |

```java
@EventHandler(ignoreCancelled = true)
public void onPlace(PlaceableModelPlaceEvent event) {
    if (!myRegions.canBuild(event.getPlayer(), event.getLocation())) {
        event.setCancelled(true);
    }
}
```

Models themselves are not protected by region plugins, because they are clicked through Interaction entities. Use these events for that.

## Protocol
None.

## Data and files
The plugin writes no data files; `config.yml` is the only file. The state of every placed model is stored in the PDC of its two entities, under the namespace `placeablemodelplugin`:

| Key | Entity | Type | Content |
|---|---|---|---|
| `type` | both | string | `placed_display` or `placed_interaction` |
| `model_id` | both | string | UUID shared by the pair |
| `partner` | both | string | UUID of the other entity of the pair |
| `item` | interaction | byte array | the original item stack, `ItemStack#serializeAsBytes()` |

These keys are unchanged since 1.x, so models placed by 1.x keep working. Do not rename them.

Config migration 1.x to 2.0.0: all keys were renamed to kebab-case and measured values got unit suffixes (for example `max_stack` to `max-stack`, `offset` to `offset-blocks`, `width` to `width-blocks`). Old keys are not read; `LegacyKeys` logs one warning per old key with its replacement.

## Conventions and constraints
- Code defaults in `DefinitionParser` MUST match the `defaults` section of the bundled `config.yml`, and the tables in `MODRINTH.md` MUST match both.
- `base-item` is an extra filter on the held item's material; it does not change what is displayed.
- Click listeners run at `HIGH` priority and ignore cancelled events, so protection plugins (which decide at `NORMAL`) are respected.
- `PlayerInteractEntityEvent` is handled only for the base class: its subclass `PlayerInteractAtEntityEvent` is filtered out because both events fire for one click. `InteractionGuard` still debounces repeated packets.
- Orphaned entities (a display without its interaction or the reverse) are deliberately not removed. A partner may sit in an unloaded chunk, and the interaction holds the player's item, so deleting on suspicion could destroy items. Pickup tolerates a missing display and falls back to the stored item.
- Stack scans are limited to 64 models to avoid endless loops.

## License
All Rights Reserved.
