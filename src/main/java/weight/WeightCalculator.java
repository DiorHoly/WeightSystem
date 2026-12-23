package weight;

import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Weight calculation core (NeoForge 1.21.1).
 * <p>
 * Notes:
 * <ul>
 *   <li>TaCZ guns / ammo / attachments are single items with an NBT sub-ID in the
 *       {@code minecraft:custom_data} component ({@code GunId} / {@code AmmoId} /
 *       {@code AttachmentId}); the weight is looked up by that sub-ID so item base
 *       weight and gun weight are never double counted.</li>
 *   <li>Backpacks (shulker boxes and modded backpacks) count their contents with a
 *       per-backpack ratio, recursively, with a depth limit.</li>
 *   <li>Curios accessory slots are counted too (including backpacks worn in the back slot).</li>
 *   <li>Results are cached per player per game tick.</li>
 * </ul>
 */
public class WeightCalculator {
    public static final String TACZ_MOD_ID = "tacz";
    private static final ResourceLocation TACZ_GUN_ITEM = ResourceLocation.fromNamespaceAndPath("tacz", "modern_kinetic_gun");
    private static final ResourceLocation TACZ_AMMO_ITEM = ResourceLocation.fromNamespaceAndPath("tacz", "ammo");
    private static final ResourceLocation TACZ_ATTACHMENT_ITEM = ResourceLocation.fromNamespaceAndPath("tacz", "attachment");
    private static final ResourceLocation TACZ_AMMO_BOX_ITEM = ResourceLocation.fromNamespaceAndPath("tacz", "ammo_box");

    private static final String NBT_GUN_ID = "GunId";
    private static final String NBT_AMMO_ID = "AmmoId";
    private static final String NBT_ATTACHMENT_ID = "AttachmentId";

    private static final int MAX_BACKPACK_DEPTH = 16;

    private static final Map<UUID, CacheEntry> WEIGHT_CACHE = new HashMap<>();

    private static class CacheEntry {
        final long tick;
        final double value;

        CacheEntry(long tick, double value) {
            this.tick = tick;
            this.value = value;
        }
    }

    /** Weight breakdown (used by /weight query and for debugging) */
    public static class WeightBreakdown {
        /** Inventory (incl. armor and offhand) item weight */
        public double inventoryWeight;
        /** Curios accessory weight */
        public double curiosWeight;
        /** Backpack contents (nested backpacks, upgrades, tools, ...) */
        public double backpackContentWeight;
        /** Weight enchantment modifier */
        public double enchantModifier = 1.0;
        /** Final total weight */
        public double total;
        /** Number of equipped curios */
        public int curioCount;
        /** Whether a worn Traveler's Backpack was detected */
        public boolean travelBackpackWorn;
    }

    /** Get current total weight of a player (cached once per game tick). */
    public static double getCurrentWeight(Player player) {
        try {
            UUID uuid = player.getUUID();
            long tick = player.level().getGameTime();
            CacheEntry cached = WEIGHT_CACHE.get(uuid);
            if (cached != null && cached.tick == tick) {
                return cached.value;
            }

            double totalWeight = computeBreakdown(player).total;
            WEIGHT_CACHE.put(uuid, new CacheEntry(tick, totalWeight));
            return totalWeight;
        } catch (Exception e) {
            WeightMod.LOGGER.error("Error while calculating total weight", e);
            return 0.0;
        }
    }

    /** Get a fresh weight breakdown for the player (not cached). */
    public static WeightBreakdown getWeightBreakdown(Player player) {
        try {
            return computeBreakdown(player);
        } catch (Exception e) {
            WeightMod.LOGGER.error("Error while calculating weight breakdown", e);
            return new WeightBreakdown();
        }
    }

    /** Clear the weight cache for a player (called on logout). */
    public static void clearCache(UUID uuid) {
        WEIGHT_CACHE.remove(uuid);
    }

    public static double getMaxWeight(Player player) {
        try {
            if (player.getAttribute(WeightAttributes.MAX_CARRY_WEIGHT) != null) {
                return player.getAttributeValue(WeightAttributes.MAX_CARRY_WEIGHT);
            }
        } catch (Exception e) {
            WeightMod.LOGGER.warn("Unable to read max carry weight attribute, using main config fallback", e);
        }
        return WeightMainConfig.INSTANCE.getBaseMaxWeight();
    }

    private static WeightBreakdown computeBreakdown(Player player) {
        WeightBreakdown b = new WeightBreakdown();

        // 1) Player inventory (armor + offhand included)
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.isEmpty()) continue;
            b.inventoryWeight += getStackWeight(stack, 1.0f);
            if (isBackpackStack(stack)) {
                b.backpackContentWeight += getBackpackContentsWeight(stack, 1);
            }
        }

        // 2) Curios accessory slots (incl. backpacks worn in the back slot)
        if (WeightMainConfig.INSTANCE.isCountCuriosItems()) {
            List<ItemStack> curios = BackpackCompat.getCuriosEquippedStacks(player);
            b.curioCount = curios.size();
            for (ItemStack curio : curios) {
                if (curio.isEmpty()) continue;
                b.curiosWeight += getStackWeight(curio, 1.0f);
                if (isBackpackStack(curio)) {
                    if (BackpackCompat.isTravelersBackpackItem(curio)) {
                        b.travelBackpackWorn = true;
                    }
                    b.backpackContentWeight += getBackpackContentsWeight(curio, 1);
                }
            }
        }

        double subtotal = b.inventoryWeight + b.curiosWeight + b.backpackContentWeight;
        b.enchantModifier = WeightEnchantments.calculateWeightModifier(player);
        b.total = Math.max(subtotal * b.enchantModifier, 0.0);
        return b;
    }

    private static double getStackWeight(ItemStack stack, float ratio) {
        if (stack.isEmpty()) return 0.0;
        Double specific = getTaczSpecificWeight(stack);
        double itemWeight = specific != null ? specific : ItemWeightManager.getWeight(stack.getItem());
        return itemWeight * stack.getCount() * ratio;
    }

    /**
     * TaCZ specific weight lookup by NBT sub-ID.
     * Returns null when the item is not a TaCZ item or no sub-ID weight entry exists
     * (then the regular item weight is used).
     */
    public static Double getTaczSpecificWeight(ItemStack stack) {
        if (stack.isEmpty()) return null;
        ResourceLocation itemId = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (itemId == null || !itemId.getNamespace().equals(TACZ_MOD_ID)) return null;

        // Ammo box (a container that also carries an AmmoId) must not be treated as a single round
        if (itemId.equals(TACZ_AMMO_BOX_ITEM)) return null;

        String subId = null;
        if (itemId.equals(TACZ_GUN_ITEM)) {
            subId = getTagString(stack, NBT_GUN_ID);
        } else if (itemId.equals(TACZ_AMMO_ITEM)) {
            subId = getTagString(stack, NBT_AMMO_ID);
        } else if (itemId.equals(TACZ_ATTACHMENT_ITEM)) {
            subId = getTagString(stack, NBT_ATTACHMENT_ID);
        } else {
            // Future / addon TaCZ gun items: any TaCZ item carrying a GunId tag is looked up by gun ID
            String gunId = getTagString(stack, NBT_GUN_ID);
            if (!gunId.isEmpty()) subId = gunId;
        }
        if (subId == null || subId.isEmpty()) return null;

        return ItemWeightManager.getWeightExact(subId);
    }

    /** Read a custom NBT string from the item's minecraft:custom_data component (1.21.1). */
    private static String getTagString(ItemStack stack, String key) {
        CustomData data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        if (data.isEmpty()) return "";
        return data.copyTag().getString(key);
    }

    /**
     * Whether the stack is a backpack item.
     * Uses the item path (not the full ID — the {@code travelersbackpack} namespace
     * itself contains "backpack") plus the item-handler capability.
     */
    public static boolean isBackpackStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;

        ResourceLocation registryName = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        String path = registryName != null ? registryName.getPath().toLowerCase() : "";
        boolean isBackpackByKey = path.contains("backpack")
                || (path.contains("bag") && !path.contains("sleeping_bag"));

        boolean hasInventory = stack.getCapability(Capabilities.ItemHandler.ITEM) != null;

        return isBackpackByKey || hasInventory;
    }

    /** Backpack content weight for tooltips (incl. TB tools/upgrades and SB upgrade slots). */
    public static double getBackpackContentWeight(ItemStack backpackStack) {
        if (!isBackpackStack(backpackStack)) return 0.0;
        return getBackpackContentsWeight(backpackStack, 1);
    }

    private static double getBackpackContentsWeight(ItemStack backpackStack, int depth) {
        if (depth > MAX_BACKPACK_DEPTH) return 0.0;
        float ratio = ItemWeightManager.getBackpackRatio(backpackStack.getItem());
        boolean countUpgrades = WeightMainConfig.INSTANCE.isCountBackpackUpgradeItems();

        // Traveler's Backpack: storage + tool slots [+ upgrade slots] via its wrapper API
        if (BackpackCompat.isTravelersBackpackItem(backpackStack)) {
            List<ItemStack> stored = BackpackCompat.getTravelersBackpackStoredContents(backpackStack);
            if (stored != null) {
                double weight = calculateListWeight(stored, ratio, depth);
                if (countUpgrades) {
                    List<ItemStack> upgrades = BackpackCompat.getTravelersBackpackUpgradeStacks(backpackStack);
                    if (upgrades != null) weight += calculateListWeight(upgrades, ratio, depth);
                }
                return weight;
            }
            // TB channel unavailable → fall back to generic item-handler reading
        }

        // Generic backpacks: item-stack ITEM_HANDLER capability
        double weight = calculateBackpackContentWeight(backpackStack, ratio, depth);

        // Sophisticated Backpacks: add installed upgrade slots (its ITEM_HANDLER only exposes storage)
        if (countUpgrades) {
            List<ItemStack> upgrades = BackpackCompat.getSophisticatedBackpacksUpgradeStacks(backpackStack);
            if (upgrades != null && !upgrades.isEmpty()) {
                weight += calculateListWeight(upgrades, ratio, depth);
            }
        }
        return weight;
    }

    /** Recursive backpack content weight via the generic ITEM_HANDLER capability. */
    public static double calculateBackpackContentWeight(ItemStack backpackStack, float ratio, int depth) {
        if (depth > MAX_BACKPACK_DEPTH) return 0.0;
        IItemHandler handler = backpackStack.getCapability(Capabilities.ItemHandler.ITEM);
        if (handler == null) return 0.0;
        return calculateHandlerWeight(handler, ratio, depth);
    }

    private static double calculateHandlerWeight(IItemHandler handler, float ratio, int depth) {
        double sum = 0.0;
        for (int i = 0; i < handler.getSlots(); i++) {
            ItemStack innerStack = handler.getStackInSlot(i);
            if (innerStack.isEmpty()) continue;
            sum += getStackWeight(innerStack, ratio);
            if (isBackpackStack(innerStack)) {
                sum += getBackpackContentsWeight(innerStack, depth + 1);
            }
        }
        return sum;
    }

    private static double calculateListWeight(List<ItemStack> items, float ratio, int depth) {
        double sum = 0.0;
        for (ItemStack stack : items) {
            if (stack.isEmpty()) continue;
            sum += getStackWeight(stack, ratio);
            if (isBackpackStack(stack)) {
                sum += getBackpackContentsWeight(stack, depth + 1);
            }
        }
        return sum;
    }

    @SuppressWarnings("unused")
    public static boolean isOverweight(Player player) {
        return getCurrentWeight(player) > getMaxWeight(player);
    }

    @SuppressWarnings("unused")
    public static double getWeightPercentage(Player player) {
        double current = getCurrentWeight(player);
        double max = getMaxWeight(player);
        return max > 0 ? Math.min(current / max, 1.0) : 1.0;
    }
}
