# Weight System

**Short description (one-liner):**
Weight System adds item weight, backpack content weight and weight-based speed penalties to Minecraft — with TaCZ gun support and compatibility with Curios, Sophisticated Backpacks and Traveler's Backpack.

> **Minecraft 1.21.1 / NeoForge port** of the Forge 1.20.1 Weight System mod (v1.3.0 feature set).

## Description

Weight System gives every item a weight in kilograms. Your total carry weight sums up your inventory, your Curios accessories and everything inside the backpacks you carry or wear. Carry too much and you move slower; a configurable HUD shows your current load at a glance.

- **Item weights** — every item has a configurable weight; unlisted items use a fallback value you can change.
- **Backpack contents** — backpacks (vanilla shulker boxes and modded) count the items inside with a per-backpack weight ratio, including nested backpacks.
- **Curios accessories** — everything equipped in Curios slots counts toward weight.
- **TaCZ integration** — guns, ammo and attachments are weighed by their actual ID (read from the item's `custom_data` component on 1.21.1).
- **Backpack mod support** — Sophisticated Backpacks (storage + upgrade slots), Traveler's Backpack (storage + tool + upgrade slots), Backpacked, Useful Backpacks, Simply Backpacks.
- **Weight-based speed penalty** — movement speed scales down in configurable tiers as your load approaches the limit; can be disabled.
- **Enchantments** — Weight Lifting, Powerless and Overwhelming Strength change how much weight you feel.
- **HUD & tooltips** — item tooltips show weight, backpacks show their ratio and content weight, and a configurable HUD shows total load and percentage (position, scale, opacity, progress bar).
- **Server-authoritative** — the HUD uses the server's calculation, so it always matches the speed penalty.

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

## Requirements

- Minecraft **1.21.1**, **NeoForge 21.1.x** (built against 21.1.176), Java 21
- Optional: TaCZ (1.21.1 NeoForge), Curios (9.x), Sophisticated Backpacks (1.21.1), Traveler's Backpack (1.21.1), Backpacked, Useful Backpacks, Simply Backpacks

## Config files (`config/weight/`)

- `main.json` — fallback weight, fallback ratio, base max carry weight, speed penalty switch, Curios / backpack-upgrade switches
- `speed_penalty.json` — speed multiplier tiers
- `custom_items_weight.json` — your own weight overrides
- `backpack_ratios.json` — your own backpack ratio overrides

## 1.21.1 data-driven enchantments

Enchantments are shipped as datapack JSON (`data/weight/enchantment/*.json`) and their availability through enchantment tags (`data/minecraft/tags/enchantment/`).

---

### For mods.toml / mod-list description

```toml
description='''Weight System adds carry weight to Minecraft: every item weighs something, backpacks count what is inside, and carrying too much slows you down.
- Item and backpack content weight with recursive calculation and per-backpack ratios
- Configurable HUD, weight-based speed penalty tiers and three weight enchantments
- TaCZ 1.21.1 gun/ammo/attachment weights
- Curios (9.x) accessory slots and backpack mod support: Traveler's Backpack, Sophisticated Backpacks, Backpacked, Useful Backpacks, Simply Backpacks
- Commands: /weight query|compat|set|get|default|resetall|max|ratio|speed|reload'''
```
