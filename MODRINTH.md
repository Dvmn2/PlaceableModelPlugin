# PlaceableModelPlugin

Paper plugin that lets players place items with custom models in the world as decorations and pick them up again, and lets items in the hands react to each other or play music.

## Features
- Place any item that matches a config entry by right-clicking a block: on floors, walls and ceilings.
- Match items by custom model data, item model, equippable model or anvil name.
- Pick a model up with an empty hand and get the original item back, with all its data.
- Optional stacking of identical models on top of each other, with a height limit.
- Place a model on the block behind another model instead of being blocked by its hitbox.
- Per-entry scale, offset, rotation, tilt, hitbox size and place/pickup sounds.
- Admin commands to add, edit and remove entries in game, including one that takes the model from the item in your hand.
- Works with protection plugins that cancel block clicks.
- Item actions: an item changes its model, name, lore or material when another item (a knife, for example) is used with it, or by itself; a sound plays.
- Music from an item (a player, for example): sneak + right click starts it, the next one stops it. Music can follow the player or come from a placed model.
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
| `placeablemodel.interact` | everyone | Use item actions and switch the music of placed models |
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

### Item actions
Item actions are written in two more sections of `config.yml`, `item-groups` and `item-actions`. Commands do not edit them; run `/placeablemodel reload` after editing. The file itself has the full description and examples.

A **selector** says which item is meant: a map with one of `custom-model-data`, `item-model`, `equipable` or `rename`, optionally combined with `material` (a material, a `#tag` such as `#minecraft:swords`, or a list). `item-groups` holds named lists of selectors that you reference as `"#name"`, for example all your knives. The first matching entry of `item-actions` wins.

| Key | Type | Default | Range | Description |
|---|---|---|---|---|
| `target` | selector, `"#group"` or list | none, required | at least one valid selector | The item that changes |
| `tool` | selector, `"#group"` or list | none | at least one valid selector | The item in the other hand; without it the action works on a single item |
| `main-hand` | string | `any` | `any`, `target`, `tool` | Which item must be in the main hand (two-item actions) |
| `sneak` | boolean | `true` | `true`, `false` | Require sneaking (shift + right click) |
| `result.material` | material | unchanged | item material | New material of the target |
| `result.custom-model-data` | string | unchanged | up to 512 characters | New first string of `custom_model_data` |
| `result.item-model` | id | unchanged | `namespace:path` | New item model |
| `result.name` | MiniMessage | unchanged | up to 512 characters | New name, not italic unless you use `<i>` |
| `result.lore` | list of MiniMessage | unchanged | up to 32 lines | New lore; `[]` clears it |
| `tool-damage` | int | `0` | `0..1000` | Durability taken from the tool |
| `tool-consume` | boolean | `false` | `true`, `false` | Use up one tool; then `tool-damage` is ignored |
| `sounds.use.sound` | string | none | sound id or empty | Sound played at the player; an empty string means none |
| `sounds.use.volume`, `sounds.use.pitch` | number | `1.0` | `0..10`, `0.5..2` | Volume and pitch |
| `music.sound` | string | none, required for music | sound id | Track from your resource pack |
| `music.volume`, `music.pitch` | number | `1.0` | `0..10`, `0.5..2` | Volume and pitch |
| `music.category` | string | `record` | `master`, `music`, `record`, `weather`, `block`, `hostile`, `neutral`, `player`, `ambient`, `voice` | The volume slider that controls the music |
| `music.mode` | string | `toggle` | `toggle`, `restart` | `toggle`: using it again stops the same track. `restart`: it always stops the old track and starts again |
| `music.audience` | string | `self` | `self`, `nearby` | Who hears music started from an item in hand |
| `music.radius-blocks` | number | `16.0` | `1..128` | Range for `nearby` and for placed models, in blocks |
| `music.duration-seconds` | int | `0` | `0..86400` | Length of the track; `0` means unknown, the music counts as playing until it is stopped |
| `music.placed` | boolean | `true` | `true`, `false` | A placed model of the item plays the music too |

With a stack in hand one item changes: the changed item goes to the inventory (or drops at the player's feet), the rest of the stack stays. The changed item must no longer match the entry, or it changes again on every use. A two-item action needs both hands filled. A single-item action uses the main hand, or the off hand when the main hand is empty. An item action wins over placing the item as a model.

```yaml
item-groups:
  knives:
    - {custom-model-data: "knife_iron"}
    - {material: "#minecraft:swords"}

item-actions:
  - target: {custom-model-data: "flour_closed"}
    tool: "#knives"
    result:
      custom-model-data: "flour_open"
      name: "<white>Open flour bag"
    sounds:
      use: {sound: "mypack:item.flour.open"}
    tool-damage: 1
  - target: {custom-model-data: "player"}
    music:
      sound: "mypack:music.track1"
      mode: toggle
      audience: nearby
```

Music started from an item follows the player and keeps playing when the item leaves the hands. A player has one such track at a time; it stops when the player starts another one, uses the item again (`toggle`), leaves, dies or changes the world. Music of a placed model stays at the model: sneak + right click on it with an empty main hand switches it, and a normal right click still picks the model up. It is heard by the players in range when it was switched on and stops when the model is picked up or removed. Music is not saved: after a restart nothing is playing.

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
| An item action does nothing | Check the console for warnings about `item-actions`; make sure the player sneaks (unless `sneak: false`) and has `placeablemodel.interact`. A two-item action needs both hands filled; a single-item action uses the main hand, or the off hand when the main hand is empty |
| An item action does not work inside a protected region | A protection plugin cancelled the click on the block. Clicks in the air are not affected |
| The changed item changes again on every use | The `result` still matches the `target` of the same entry; change the value that the entry matches |
| Music cannot be stopped or keeps resetting | With `mode: restart` a second use starts the track again; use `toggle` to stop it. Set `music.duration-seconds` so the state resets when the track ends |
| A `#tag` or group is reported as unknown | Groups must be defined in `item-groups` and tags must exist on the server; reload after a datapack change |
| Players can pick up models in protected regions | Region plugins do not protect Interaction entities; use a plugin that listens to `PlaceableModelPickupEvent` |

## License
All Rights Reserved.
