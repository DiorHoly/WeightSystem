# Changelog

## 1.3.0 (current)

### Curios (accessory slots) compatibility
- All equipped Curios slots (including hidden ones) now count toward carry weight (controlled by `count_curios_items`, enabled by default)
- Automatic fallback from `getEquippedCurios()` to `getCurios() → ICurioStacksHandler.getStacks()` for broader Curios 5.x version compatibility
- New `/weight compat` self-check command: shows the status of Curios / Traveler's Backpack / Sophisticated Backpacks / TaCZ plus equipped curio and backpack counts
- `/weight query` now reports a weight breakdown: inventory / curios (count) / backpack contents / enchantment modifier / worn Traveler's Backpack

### Sophisticated Backpacks support
- Storage slots are read through the standard ITEM_HANDLER capability (verified: SB's ITEM_HANDLER exposes storage slots only)
- New dedicated channel via `CapabilityBackpackWrapper → getUpgradeHandler()` — installed upgrades now count as backpack contents (0.4 kg each, values in backpacks.json)
- Works both in the inventory and worn in the Curios back slot

### Traveler's Backpack support
- New dedicated channel via the official `BackpackWrapper.fromStack(stack)` API: reads storage slots + tool slots + upgrade slots (the generic ITEM_HANDLER only exposes storage)
- Falls back to the generic ITEM_HANDLER path automatically if the channel is unavailable
- Works worn in the Curios back slot or carried in the inventory; nested backpacks are still handled recursively

### Fixes
- Fixed `isBackpack()` mis-detection: it matched the full item ID, and the `travelersbackpack` namespace itself contains "backpack", so hoses, upgrades and sleeping bags were all treated as backpacks (wrong ratio/content tooltips). Detection now uses the item path plus container capability, and excludes sleeping bags
- Tooltips: backpacks with zero weight still show ratio and content information
- New main config option `count_backpack_upgrade_items` (default true): whether installed backpack upgrades count as contents

## 1.2.0

### TaCZ 1.2.0 support (compatible with 1.1.x)
- Updated for TaCZ 1.2.0:
  - Guns 47 → **70** (+23: AK-12, AK-74M, H.C.A.R., MCX Spear LT, MK18, QR-24, URGI, SVD, MRAD, HM50B, M1897, PKM, TEC-9, MP7A1, HK MK23, M9A4, Rhino 357, Taurus 500/943, LoneTrail, M1866, SCAR MK20, Kar98)
  - Ammo 21 → **25** (+ .22 WMR, .300 BLK, .500 MAG, 7.92×57)
  - Attachments 96 → **128** (+32 scopes, stocks, muzzles, grips, lasers and OEM parts)
  - New block item weights: gun pegboards, ammo storages (normal/gold/diamond), gun display case
  - New "DMR" (designated marksman rifle) category (weight 20)
- Generalized TaCZ sub-ID detection: any TaCZ item carrying a `GunId` tag is looked up by gun ID, future-proofing new gun items
- Special-cased `tacz:ammo_box` (an AmmoId container), so it is no longer counted as a single round
- All values are overridable in `config/weight/custom_items_weight.json`

### Backpack mod compatibility
- Curios slot scanning: items equipped in Curios slots (including the back slot) now count toward weight; zero impact when Curios is absent (reflection only, no hard dependency)
- Backpacks worn in the Curios back slot (Traveler's Backpack / Sophisticated Backpacks / Backpacked) are read via the item-stack `ITEM_HANDLER` capability and counted recursively
- New built-in `backpacks.json` default weight table covering:
  - Sophisticated Backpacks (6 backpacks + upgrades + sleeping bag)
  - Traveler's Backpack (45 backpacks + 16 sleeping bags + upgrades/hoses etc.)
  - Useful Backpacks (small/medium/large/ender chest + filters)
  - Backpacked (backpack, unlock token)
  - Simply Backpacks (5 tiers)
- Fixed `backpack_ratios.json`: Sophisticated Backpacks IDs corrected from the wrong `basic_backpack` to the real `backpack`, plus copper backpack; ratios added for Traveler's Backpack / Useful Backpacks / Backpacked / Simply Backpacks
- New main config option `count_curios_items` (default true) to disable Curios slot counting

## 1.1.0

### TaCZ integration fixes
- Fixed TaCZ weight config keys: the old config used translation keys (e.g. `tacz.gun.ak47.name`) which never match an item; now real IDs are used:
  - Guns looked up by NBT `GunId` (e.g. `tacz:ak47`)
  - Ammo by NBT `AmmoId` (e.g. `tacz:556x45`)
  - Attachments by NBT `AttachmentId` (e.g. `tacz:extended_mag_1`)
- Built-in `tacz_defaults.json` rewritten, covering all 47 guns, 21 ammo types and 96 attachments of TaCZ 1.1.7
- Fixed double counting of TaCZ item weight (item base weight + gun weight stacked)
- Configurable fallback weight for unlisted guns / ammo / attachments

### Performance
- Weight results cached per player per game tick — speed penalty, HUD and commands share one calculation
- Speed penalty modifier is only added/removed when the multiplier actually changes (no more per-tick attribute churn / client sync)
- Modifier is transient (`addTransientModifier`), never written to player saves
- Backpack recursion has a depth limit to guard against malformed structures
- Removed per-item debug logging

### Features
- Server → client weight status packet: HUD prefers server-authoritative values, consistent with the speed penalty
- HUD progress bar (toggle in the HUD settings screen)
- Weight shown at the top-left of any container screen (chests, backpacks, etc.)
- New `/weight query [player]`
- New `/weight get <item>`
- New `/weight reload`
- New `/weight ratio list`, `/weight ratio reset`
- New `/weight speed enable|disable`
- `/weight set` tab-completion now includes TaCZ gun / ammo / attachment IDs
- New main config `config/weight/main.json`: fallback weight, fallback backpack ratio, base max weight, speed penalty master switch
- New `enabled` switch in the speed penalty config

### Fixes
- Fixed HUD translation key missing format arguments (HUD only showed "Total Weight")
- Fixed division by zero when max weight is 0
- Fixed `/weight max` argument limit vs attribute limit (1000 → 100000)
- Config save strategy: only user overrides are saved, no more full-map export
- Network protocol bumped to 2.0 (adds the status sync packet)
