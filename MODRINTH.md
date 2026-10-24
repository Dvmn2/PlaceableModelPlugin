# PlaceableModelPlugin

Paper plugin that lets players place items with custom models in the world as decorations and pick them up again.

## Features
- Place any item that matches a config entry by right-clicking a block: on floors, walls and ceilings.
- Match items by custom model data, item model, equippable model or anvil name.
- Pick a model up with an empty hand and get the original item back, with all its data.
- Optional stacking of identical models on top of each other, with a height limit.
- Place a model on the block behind another model instead of being blocked by its hitbox.
- Per-entry scale, offset, rotation, tilt, hitbox size and place/pickup sounds.
- Works with protection plugins that cancel block clicks.
- Messages in English and Russian.

## Requirements
- Paper 1.21.11, Java 21
- No other plugins are required

## Installation
1. Put `PlaceableModelPlugin-<version>.jar` into the `plugins` folder.
2. Start the server; `plugins/PlaceableModelPlugin/config.yml` is created.
3. Add entries to the lists in `config.yml` and run `/placeablemodel reload`.

## Commands
| Command | Permission | Description |
|---|---|---|
| `/placeablemodel reload` | `placeablemodel.reload` | Reload `config.yml` |

`/pmodel` is an alias of `/placeablemodel`.

## Permissions
| Permission | Default | Description |
|---|---|---|
| `placeablemodel.place` | everyone | Place models |
| `placeablemodel.pickup` | everyone | Pick models up |
| `placeablemodel.reload` | op | Use `/placeablemodel reload` |
| `placeablemodel.admin` | op | All administrative permissions |

## Configuration
File: `plugins/PlaceableModelPlugin/config.yml`

Entries live in four lists, checked in this order, and the first match wins: `custom-model-data`, `item-model`, `equipable`, `rename`. Every parameter below except `match` is optional and falls back to the same key under `defaults`.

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
The plugin creates only `config.yml`. Placed models are stored inside the world's entities (an item display and an invisible interaction entity per model), so world backups already include them. To remove all models, delete these entities with a command such as `/kill @e[type=minecraft:interaction]`, which also removes interaction entities of other plugins, so use it with care.

## Companion mod
None.

## Troubleshooting
| Problem | Solution |
|---|---|
| The console says a legacy key "is not supported since 2.0.0" | Version 2.0.0 renamed config keys (for example `max_stack` to `max-stack`, `width` to `width-blocks`). Rename the keys as the warning says, or delete `config.yml` to get a new one |
| An item is not placed | Check that the entry matches the item and that the player has `placeablemodel.place`; run `/placeablemodel reload` after editing |
| "This item cannot be placed on this surface" | The clicked face is not listed in `placement.surfaces` |
| A model cannot be picked up | The player needs `placeablemodel.pickup`, an empty main hand, and with `stack-pickup: top-only` the top model must be picked first |
| Clicking a model does not place the item behind it | Enable `settings.place-through-models`, or sneak-click when `stackable` is on |
| Players can pick up models in protected regions | Region plugins do not protect Interaction entities; use a plugin that listens to `PlaceableModelPickupEvent` |

## License
All Rights Reserved.
