# Weight System

A carry-weight system for **Minecraft 1.20.1 (Forge)**. Every item has a weight — the more you carry, the slower you move, and backpacks are weighed down by what is inside them.

## Features

- **Item weights** — every item has a configurable weight (kg); unlisted items use a configurable fallback value.
- **Backpack contents** — backpacks (vanilla shulker boxes and modded) count the items inside with a per-backpack weight ratio, including nested backpacks.
- **Curios accessories** — everything equipped in Curios slots counts toward your weight.
- **TaCZ integration** — guns, ammo and attachments are weighed by their real ID read from item NBT (TaCZ 1.2.0 and 1.1.x).
- **Backpack mod support** — Sophisticated Backpacks (storage + upgrade slots), Traveler's Backpack (storage + tool + upgrade slots), Backpacked, Useful Backpacks, Simply Backpacks.
- **Weight-based speed penalty** — movement speed scales down in configurable tiers as your load approaches the limit; can be disabled.
- **Enchantments** — Weight Lifting, Powerless and Overwhelming Strength change how much weight you feel.
- **HUD & tooltips** — item tooltips show weight, backpacks show ratio and content weight, and a configurable HUD shows total load and percentage (position, scale, opacity, progress bar).
- **Server-authoritative** — the HUD uses the server's calculation, so it always matches the speed penalty.
- **Performance** — weight is calculated once per player per game tick and cached; the speed modifier is only touched when it actually changes.

## Installation

1. Install **Minecraft 1.20.1** with **Forge 47.1.46+**.
2. Download the latest `weight-<version>.jar` and put it into your `mods/` folder.
3. Optional integrations (TaCZ, Curios, Sophisticated Backpacks, Traveler's Backpack, ...) are detected automatically — no extra setup.

## Compatibility

| Mod | Support |
|---|---|
| **TaCZ** (Timeless and Classics Zero) | 1.2.0 (all 70 guns / 25 ammo / 128 attachments) and 1.1.x — weights looked up by `GunId` / `AmmoId` / `AttachmentId` NBT |
| **Curios** | All equipped accessory slots (incl. the back slot) count toward weight |
| **Sophisticated Backpacks** | Storage slots + installed upgrades; works in inventory and worn in the Curios back slot |
| **Traveler's Backpack** | Storage + tool slots + upgrade slots; worn or carried |
| **Backpacked / Useful Backpacks / Simply Backpacks** | Backpacks and contents via generic item-handler capability |
| **Vanilla** | Shulker boxes (contents counted), all vanilla items |

Optional mods are accessed through reflection only — nothing breaks if they are not installed.

## Commands

| Command | What it does |
|---|---|
| `/weight query [player]` | Show total weight with a breakdown (inventory / curios / backpack contents) |
| `/weight compat` | Show compatibility channel status (Curios, Traveler's Backpack, Sophisticated Backpacks, TaCZ) |
| `/weight get <item>` | Show the configured weight of an item or key |
| `/weight set <item> <weight>` | Set an item's weight (supports TaCZ gun/ammo/attachment IDs) |
| `/weight default <item>` / `resetall` | Reset one item / all items to defaults |
| `/weight max <player> <weight>` / `reset` | Set or reset a player's carry limit |
| `/weight ratio set/get/list/reset` | Manage backpack content ratios |
| `/weight speed add/remove/list/reset/enable/disable` | Manage the speed penalty tiers |
| `/weight reload` | Reload all config files |

## Configuration

Config files live in `config/weight/`:

- `main.json` — fallback weight, fallback backpack ratio, base max carry weight, speed penalty switch, Curios / backpack-upgrade switches
- `speed_penalty.json` — speed multiplier tiers (e.g. `>80% → ×0.5`)
- `custom_items_weight.json` — your own weight overrides
- `backpack_ratios.json` — your own backpack ratio overrides

Built-in default weight tables are bundled in the jar (`assets/weight/defaults/`): `minecraft.json`, `backpacks.json`, `tacz_defaults.json`, `backpack_ratios.json`.

HUD settings: press **H** in-game (rebindable in Controls → "Weight·General").

## Build from source

Requires Java 17.

```bash
./gradlew build
# output: build/libs/weight-<version>.jar
```

## Changelog

- English: [CHANGELOG_EN.md](CHANGELOG_EN.md)
- 中文: [CHANGELOG.md](CHANGELOG.md)

## License

All Rights Reserved.
