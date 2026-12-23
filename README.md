# Weight System

A carry-weight system for **Minecraft 1.21.1 (NeoForge)**. Every item has a weight — the more you carry, the slower you move, and backpacks are weighed down by what is inside them.

This is the NeoForge 1.21.1 port of the Forge 1.20.1 **Weight System** mod (same feature set, v1.3.0).

## Features

- **Item weights** — every item has a configurable weight (kg); unlisted items use a configurable fallback value.
- **Backpack contents** — backpacks (vanilla shulker boxes and modded) count the items inside with a per-backpack weight ratio, including nested backpacks.
- **Curios accessories** — everything equipped in Curios slots counts toward your weight.
- **TaCZ integration** — guns, ammo and attachments are weighed by their real ID read from the item's `minecraft:custom_data` component (TaCZ 1.21.1 NeoForge).
- **Backpack mod support** — Sophisticated Backpacks (storage + upgrade slots), Traveler's Backpack (storage + tool + upgrade slots), Backpacked, Useful Backpacks, Simply Backpacks.
- **Weight-based speed penalty** — movement speed scales down in configurable tiers as your load approaches the limit; can be disabled.
- **Enchantments** — Weight Lifting, Powerless and Overwhelming Strength change how much weight you feel.
- **HUD & tooltips** — item tooltips show weight, backpacks show ratio and content weight, and a configurable HUD shows total load and percentage (position, scale, opacity, progress bar).
- **Server-authoritative** — the HUD uses the server's calculation, so it always matches the speed penalty.
- **Performance** — weight is calculated once per player per game tick and cached; the speed modifier is only touched when it actually changes.

## Installation

1. Install **Minecraft 1.21.1** with **NeoForge 21.1.x** (built against 21.1.176, requires Java 21).
2. Download the latest `weight-<version>-neoforge.jar` and put it into your `mods/` folder.
3. Optional integrations (TaCZ, Curios, Sophisticated Backpacks, Traveler's Backpack, ...) are detected automatically — no extra setup.

## Compatibility

| Mod | Support |
|---|---|
| **TaCZ** (Timeless and Classics Zero) | 1.21.1 NeoForge builds — weights looked up by the `GunId` / `AmmoId` / `AttachmentId` entry in the item's `custom_data` component |
| **Curios** | 9.x (1.21.1) — all equipped accessory slots (incl. the back slot) count toward weight |
| **Sophisticated Backpacks** | 1.21.1 NeoForge — storage slots + installed upgrades; works in inventory and worn in the Curios back slot |
| **Traveler's Backpack** | 1.21.1 NeoForge — storage + tool slots + upgrade slots; worn or carried |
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

## Enchantments (1.21.1 data-driven)

In 1.21.1 enchantments are data-driven; this mod ships them as datapack JSON files instead of registering them in code:

- `data/weight/enchantment/weight_lifting.json` — **Weight Lifting** (chest armor, max 5): −10% weight per level
- `data/weight/enchantment/powerless.json` — **Powerless** (chest armor, max 3): +20% weight per level
- `data/weight/enchantment/overwhelming_strength.json` — **Overwhelming Strength** (chest armor, max 1): total weight becomes 0

Their availability is controlled by enchantment tag files in `data/minecraft/tags/enchantment/` (non_treasure / treasure / curse / on_random_loot / tradeable), which merge with the vanilla tag lists.

## Build from source

Requires **Java 21**.

```bash
./gradlew build
# output: build/libs/weight-<version>.jar
```

> Note for users in mainland China: the official NeoForged Maven may be unreachable. See `gradle/bmclapi-proxy.py` and `gradle/GRADLE_SETUP_NOTES.md` for the local BMCLAPI mirror setup that was used to build this project.

## Changelog

- English: [CHANGELOG_EN.md](CHANGELOG_EN.md)
- 中文: [CHANGELOG.md](CHANGELOG.md)

## License

All Rights Reserved.
