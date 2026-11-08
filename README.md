# PlaceableModelPlugin

Paper plugin that places items with custom models as item displays and picks them back up. Companion client mod: none.

## Requirements
- Minecraft 1.21.11, Paper, Java 21
- No plugin dependencies

## Build and run
```bash
./gradlew build      # build/libs/PlaceableModelPlugin-2.1.0.jar
./gradlew runServer  # Paper 1.21.11 test server
```

## Architecture
| Class | Responsibility |
|---|---|
| `PlaceableModelPlugin` | composition root: loads settings, builds the registry, wires listeners and the command |
| `PlaceableModelSettings` | immutable snapshot of the `settings` section (`language`, `place-through-models`) |
| `Lang` | ru/en messages in MiniMessage; the only static holder (current language) |
| `Permissions` | permission node constants |
| `config.DefinitionRegistry` | immutable index of entries from `config.yml` and `models.yml`, item lookup, entry validation; swapped as a whole on reload and after every command edit |
| `config.DefinitionParser` | parses entry lists, validates values, applies defaults; invalid values are logged with their key path |
| `config.DefinitionType` | the four entry lists, and normalization of match values |
| `config.PlaceableDefinition` | one parsed entry (`Placement`, `Appearance`, `Hitbox`, `SoundSet` records) |
| `config.LegacyKeys` | reports 1.x snake_case keys that are no longer read |
| `manager.PlacedModelManager` | spawns and removes display + interaction pairs, stack logic, fires events; no runtime state |
| `manager.PlaceResult`, `manager.PickupResult` | outcomes of placing and picking up |
| `listener.BlockInteractListener` | right click on a block: place |
| `listener.EntityInteractListener` | right click on a model: pick up, stack, place through |
| `listener.PlayerQuitListener` | clears debounce state of the player |
| `listener.ResultMessages` | maps outcomes to player feedback |
| `command.PlaceableModelCommand` | `/placeablemodel` (alias `/pmodel`): `reload`, `list`, `info`, `add`, `remove`, `set`, `unset` |
| `command.EntryParameter` | parameters that `set` and `unset` accept, with the syntax of each value |
| `command.EntryInfo` | text lines for `info` |
| `storage.ModelEntryStore` | entries of `models.yml`: in-memory raw maps, validated edits, atomic writes |
| `storage.EditResult`, `storage.EditOutcome` | outcome of an edit, with validation problems for `INVALID_VALUE` |
| `event.PlaceableModelPlaceEvent`, `event.PlaceableModelPickupEvent` | cancellable events for other plugins |
| `util.PluginKeys` | PDC keys, built from the plugin instance |
| `util.InteractionGuard` | per-player click debounce |

Threading: everything runs on the main thread; the plugin has no async tasks. `models.yml` is small and is written synchronously on the main thread, atomically.

Lifecycle: `onEnable` runs `saveDefaultConfig()`, creates the store, loads `models.yml`, parses settings and the registry (language is applied there), builds the manager, registers listeners, registers the command and logs one line. There is nothing to stop in `onDisable`: the manager keeps no state, placed models live in the world, and every command edit is already on disk. `reloadAll()` re-reads `config.yml` and `models.yml` and swaps in a new settings snapshot and registry; existing models are not touched. `rebuildRegistry()` rebuilds only the registry (used after command edits) and does not repeat warnings.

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
`config.yml` is read-only for the plugin. The only file the plugin writes is `models.yml`, the entries managed by commands.

`models.yml` has the same four lists and entry format as `config.yml`, plus a `version` key (current format version: `1`; a higher version is reported and read as far as understood). `defaults` are not stored there: they always come from `config.yml`. The file is written atomically (temporary file, then move) after each edit. If it cannot be parsed, the store refuses all edits until `/placeablemodel reload` loads it successfully, so a broken file is never overwritten. Comments in the file are not preserved.

```yaml
version: 1
custom-model-data:
  - match: chair_wood
    placement:
      stackable: true
```

The state of every placed model is stored in the PDC of its two entities, under the namespace `placeablemodelplugin`:

| Key | Entity | Type | Content |
|---|---|---|---|
| `type` | both | string | `placed_display` or `placed_interaction` |
| `model_id` | both | string | UUID shared by the pair |
| `partner` | both | string | UUID of the other entity of the pair |
| `item` | interaction | byte array | the original item stack, `ItemStack#serializeAsBytes()` |

These keys are unchanged since 1.x, so models placed by 1.x keep working. Do not rename them.

Config migration 1.x to 2.0.0: all keys were renamed to kebab-case and measured values got unit suffixes (for example `max_stack` to `max-stack`, `offset` to `offset-blocks`, `width` to `width-blocks`). Old keys are not read; `LegacyKeys` logs one warning per old key with its replacement.

## Conventions and constraints
- Entries of `config.yml` come before entries of `models.yml` in every list, so on a conflict the config entry wins. Commands edit only `models.yml`; `add` refuses a match that `config.yml` already defines.
- Command edits are validated by `DefinitionRegistry.validate`, which runs the same `DefinitionParser.parseEntry` as loading and collects its warnings. Ranges and allowed values therefore exist only in `DefinitionParser`; `EntryParameter` only converts text to a value.
- `display.brightness` is one command parameter (`<block> <sky>`) because the parser requires both values together. `none` as a sound id is stored as the empty string, which disables the sound.
- `item-model` and `equipable` matches use the key argument, so ids such as `mypack:chair` need no quotes; `custom-model-data` and `rename` use a string argument, quote values that contain spaces.
- `hand` selectors read the item in the executor's main hand: `add hand` defaults to `custom-model-data` (the first string of `custom_model_data`, the same value the matcher uses). `set`, `unset` and `remove` with `hand` look for a `models.yml` entry matching the held item in any list.
- Code defaults in `DefinitionParser` MUST match the `defaults` section of the bundled `config.yml`, and the tables in `MODRINTH.md` MUST match both.
- `base-item` is an extra filter on the held item's material; it does not change what is displayed.
- Click listeners run at `HIGH` priority and ignore cancelled events, so protection plugins (which decide at `NORMAL`) are respected.
- `PlayerInteractEntityEvent` is handled only for the base class: its subclass `PlayerInteractAtEntityEvent` is filtered out because both events fire for one click. `InteractionGuard` still debounces repeated packets.
- Orphaned entities (a display without its interaction or the reverse) are deliberately not removed. A partner may sit in an unloaded chunk, and the interaction holds the player's item, so deleting on suspicion could destroy items. Pickup tolerates a missing display and falls back to the stored item.
- Stack scans are limited to 64 models to avoid endless loops.

## License
All Rights Reserved.
