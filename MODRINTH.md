# PlaceableModelPlugin

Paper plugin that lets players place items with custom models in the world as decorations and pick them up again.

## Features
- Place any item that matches a config entry by right-clicking a block: on floors, walls and ceilings.
- Match items by custom model data, item model, equippable model or anvil name.
- Pick a model up with an empty hand and get the original item back, with all its data.
- Optional stacking of identical models on top of each other, with a height limit.
- Place a model on the block behind another model instead of being blocked by its hitbox.
- Per-entry scale, offset, rotation, tilt, hitbox size and place/pickup sounds.
- Admin commands to add, edit and remove entries in game, including one that takes the model from the item in your hand.
- Works with protection plugins that cancel block clicks.
- Messages in English and Russian.

## Requirements
- Paper 1.21.11, Java 21
- No other plugins are required

## Installation
1. Put `PlaceableModelPlugin-<version>.jar` into the `plugins` folder.
2. Start the server; `plugins/PlaceableModelPlugin/config.yml` is created.
3. Add entries to the lists in `config.yml` and run `/placeablemodel reload`, or hold an item and run `/placeablemodel add hand`.

## Commands
| Command | Permission | Description |
|---|---|---|
| `/placeablemodel reload` | `placeablemodel.reload` | Reload `config.yml` and `models.yml` |
| `/placeablemodel list [<type>]` | `placeablemodel.config` | List entries and the file each comes from |
| `/placeablemodel info hand` | `placeablemodel.config` | Show the effective settings of the entry that matches the held item |
| `/placeablemodel info <type> <match>` | `placeablemodel.config` | Show the effective settings of an entry |
| `/placeablemodel add hand [<type>]` | `placeablemodel.config` | Add an entry for the held item; without a type, the first string of the item's `custom_model_data` is used |
| `/placeablemodel add <type> <match>` | `placeablemodel.config` | Add an entry with all values from `defaults` |
| `/placeablemodel remove hand` or `remove <type> <match>` | `placeablemodel.config` | Remove an entry |
| `/placeablemodel set hand <param> <value>` or `set <type> <match> <param> <value>` | `placeablemodel.config` | Set one parameter of an entry |
| `/placeablemodel unset hand <param>` or `unset <type> <match> <param>` | `placeablemodel.config` | Clear a parameter, so the value comes from `defaults` again |

`/pmodel` is an alias of `/placeablemodel`.

`<type>` is one of `custom-model-data`, `item-model`, `equipable`, `rename`. `hand` reads the item in your main hand and can only be used by players. Ids for `item-model` and `equipable` can be typed without quotes (`mypack:chair`); put values with spaces for `custom-model-data` and `rename` in double quotes.

`<param>` is a config key of an entry, with tab completion: `base-item`, `placement.surfaces`, `placement.stackable`, `placement.max-stack`, `placement.stack-pickup`, `display.scale`, `display.offset-blocks`, `display.rotation-offset-degrees`, `display.pitch-degrees`, `display.align-to-surface`, `display.item-transform`, `display.view-range`, `display.brightness`, `interaction.width-blocks`, `interaction.height-blocks`, `interaction.y-offset-blocks`, `interaction.responsive`, `sounds.place.sound`, `sounds.place.volume`, `sounds.place.pitch`, `sounds.pickup.sound`, `sounds.pickup.volume`, `sounds.pickup.pitch`. Values follow the table in Configuration, with these command forms:

| Parameter | Value form | Example |
|---|---|---|
| `placement.surfaces` | surfaces separated by spaces or commas | `floor wall` |
| `display.scale` | one number or three | `1.2` or `1 1 2` |
| `display.offset-blocks` | three numbers | `0 0.5 0` |
| `display.brightness` | block and sky light | `15 15` |
| `sounds.*.sound` | sound id, or `none` to disable | `minecraft:block.stone.place` |

A value outside its range is rejected with the reason, and the entry is left unchanged. Edits apply immediately; models that are already placed keep their look.

Commands edit only the entries stored in `models.yml`. Entries written in `config.yml` are shown by `list` and `info` but are never changed by commands.

## Permissions
| Permission | Default | Description |
|---|---|---|
| `placeablemodel.place` | everyone | Place models |
| `placeablemodel.pickup` | everyone | Pick models up |
| `placeablemodel.reload` | op | Use `/placeablemodel reload` |
| `placeablemodel.config` | op | Use `list`, `info`, `add`, `remove`, `set` and `unset` |
| `placeablemodel.admin` | op | All administrative permissions |

## Configuration
File: `plugins/PlaceableModelPlugin/config.yml`

Entries live in four lists, checked in this order, and the first match wins: `custom-model-data`, `item-model`, `equipable`, `rename`. Entries from `models.yml` (managed by commands, see Data) have the same four lists and are checked after the entries of `config.yml`. Every parameter below except `match` is optional and falls back to the same key under `defaults`, which is read from `config.yml` only.

| Key | Type | Default | Range | Description |
|---|---|---|---|---|
| `settings.language` | string | `auto` | `ru`, `en`, `auto` | Message language; `auto` follows the player's client language |
| `settings.place-through-models` | boolean | `true` | `true`, `false` | Clicking a placed model with a model item places it on the block behind |
| `match` | string or list | none, required | at least one value | Value to match; `item-model` and `equipable` use ids such as `mypack:chair` |
| `base-item` | material | none | any item material | Also require this material |
| `placement.surfaces` | list | `[floor, wall, ceiling]` | `floor`, `wall`, `ceiling` | Allowed surfaces; replaces the default list |
| `placement.stackable` | boolean | `false` | `true`, `false` | Allow stacking identical models; needs `floor` |
| `placement.max-stack` | int | `8` | `0..1000` | Maximum stack height; `0` is unlimited |
| `placement.stack-pickup` | string | `all` | `all`, `top-only` | Pick up the whole stack above, or only the top model |
| `display.scale` | number or list of 3 | `[1.0, 1.0, 1.0]` | each `-100..100` | Model scale |
| `display.offset-blocks` | list of 3 | `[0.0, 0.5, 0.0]` | each `-64..64` | Model center offset in blocks, in the model's own axes |
| `display.rotation-offset-degrees` | number | `0.0` | `-3600..3600` | Extra rotation around the vertical axis |
| `display.pitch-degrees` | number | `0.0` | `-3600..3600` | Tilt of the model; positive tilts the face down |
| `display.align-to-surface` | boolean | `true` | `true`, `false` | Lay the model on the clicked surface; `false` keeps it upright |
| `display.item-transform` | string | `NONE` | `NONE`, `FIXED`, `HEAD`, `GROUND`, `GUI`, `THIRDPERSON_*`, `FIRSTPERSON_*` | How the item is rendered |
| `display.view-range` | number | `1.0` | `0..64` | Render distance multiplier |
| `display.brightness.block` and `.sky` | int | unset | `0..15` | Fixed light levels; set both or neither |
| `interaction.width-blocks` | number | `1.0` | `0.01..64` | Hitbox width in blocks |
| `interaction.height-blocks` | number | `1.0` | `0.01..64` | Hitbox height in blocks |
| `interaction.y-offset-blocks` | number | `0.0` | `-64..64` | Vertical hitbox shift in blocks |
| `interaction.responsive` | boolean | `false` | `true`, `false` | The player's arm swings on click |
| `sounds.place.sound`, `sounds.pickup.sound` | string | `minecraft:block.wood.place`, `minecraft:block.wood.break` | sound id or empty | Sound id; an empty string disables the sound |
| `sounds.place.volume`, `sounds.pickup.volume` | number | `1.0` | `0..10` | Sound volume |
| `sounds.place.pitch`, `sounds.pickup.pitch` | number | `1.0` | `0.5..2` | Sound pitch |

Example entry:

```yaml
item-model:
  - match: "mypack:chair"
    placement:
      surfaces: [floor]
      stackable: true
      max-stack: 4
    display:
      scale: 1.2
      offset-blocks: [0.0, 0.6, 0.0]
    interaction:
      width-blocks: 0.8
      height-blocks: 1.2
```

Invalid values are reported in the console with their key path and replaced with the default.

## Data
The plugin creates `config.yml` and, after the first command edit, `models.yml` in the same folder. `models.yml` holds the entries created by commands, in the same format as the lists in `config.yml` (plus `version: 1`); you may edit it by hand and run `/placeablemodel reload`, but comments in it are lost on the next command edit. Back up both files together. If `models.yml` cannot be parsed, the console reports it and commands refuse to edit until you fix the file and reload; the file is never overwritten in that state. Placed models are stored inside the world's entities (an item display and an invisible interaction entity per model), so world backups already include them. To remove all models, delete these entities with a command such as `/kill @e[type=minecraft:interaction]`, which also removes interaction entities of other plugins, so use it with care.

## Companion mod
None.

## Troubleshooting
| Problem | Solution |
|---|---|
| The console says a legacy key "is not supported since 2.0.0" | Version 2.0.0 renamed config keys (for example `max_stack` to `max-stack`, `width` to `width-blocks`). Rename the keys as the warning says, or delete `config.yml` to get a new one |
| An item is not placed | Check that the entry matches the item and that the player has `placeablemodel.place`; run `/placeablemodel reload` after editing files. Use `/placeablemodel info hand` to see which entry matches the held item |
| `add hand` says the item has no value | The item has no `custom_model_data` strings; give a type (`add hand item-model`) or add the entry by hand with `add <type> <match>` |
| "was not found in models.yml" | The entry is written in `config.yml`; commands edit only `models.yml`. Edit `config.yml` and reload |
| "Cannot read models.yml" in the console | The file is not valid YAML. Fix it (or delete it) and run `/placeablemodel reload` |
| A `set` command says the value was rejected | The message names the key and the allowed range; the entry was not changed |
| "This item cannot be placed on this surface" | The clicked face is not listed in `placement.surfaces` |
| A model cannot be picked up | The player needs `placeablemodel.pickup`, an empty main hand, and with `stack-pickup: top-only` the top model must be picked first |
| Clicking a model does not place the item behind it | Enable `settings.place-through-models`, or sneak-click when `stackable` is on |
| Players can pick up models in protected regions | Region plugins do not protect Interaction entities; use a plugin that listens to `PlaceableModelPickupEvent` |

## License
All Rights Reserved.
