package weight;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 负重计算核心。
 * 说明：
 *  - TaCZ 枪械/弹药/配件均为单一物品 + NBT 子ID（GunId / AmmoId / AttachmentId），
 *    重量按子ID精确查表，避免与物品基础重量重复计算；
 *  - 背包（含潜影盒、各类模组背包）内容物按折算比例递归计算，带深度上限防异常；
 *  - Curios 饰品栏中的物品（含穿戴在背槽的背包）计入负重：
 *      · Traveler's Backpack 走官方 wrapper 通道（储物槽 + 工具槽 + 升级槽）；
 *      · Sophisticated Backpacks 走 ITEM_HANDLER（存储槽）+ CapabilityBackpackWrapper（升级槽）；
 *      · 其余饰品桶装容器走通用 ITEM_HANDLER 能力；
 *  - 计算结果按玩家 + 游戏刻缓存，同一 tick 内多次调用（移速惩罚、HUD、指令）只算一次。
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

    /** 负重分项明细（/weight query 展示与调试使用） */
    public static class WeightBreakdown {
        /** 物品栏（含盔甲槽、副手槽）物品自身重量 */
        public double inventoryWeight;
        /** 饰品栏（Curios）物品自身重量 */
        public double curiosWeight;
        /** 背包内容物重量（含嵌套背包、升级件、TB 工具槽等） */
        public double backpackContentWeight;
        /** 负重附魔修正系数 */
        public double enchantModifier = 1.0;
        /** 最终总负重 */
        public double total;
        /** 饰品栏物品数量 */
        public int curioCount;
        /** 是否检测到穿戴中的 Traveler's Backpack */
        public boolean travelBackpackWorn;
    }

    /** 获取玩家当前总负重（含缓存，同一游戏刻内只计算一次） */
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
            // 捕获所有异常，确保 HUD 与移速惩罚不崩溃
            WeightMod.LOGGER.error("计算总重量时出错", e);
            return 0.0;
        }
    }

    /** 获取完整的负重分项明细（不走缓存，按当前状态实时计算） */
    public static WeightBreakdown getWeightBreakdown(Player player) {
        try {
            return computeBreakdown(player);
        } catch (Exception e) {
            WeightMod.LOGGER.error("计算负重明细时出错", e);
            return new WeightBreakdown();
        }
    }

    /** 清除指定玩家的计算缓存（玩家退出时调用） */
    public static void clearCache(UUID uuid) {
        WEIGHT_CACHE.remove(uuid);
    }

    public static double getMaxWeight(Player player) {
        try {
            if (player.getAttribute(WeightAttributes.MAX_CARRY_WEIGHT.get()) != null) {
                return player.getAttributeValue(WeightAttributes.MAX_CARRY_WEIGHT.get());
            }
        } catch (Exception e) {
            WeightMod.LOGGER.warn("无法读取最大负重属性，使用主配置兜底值", e);
        }
        return WeightMainConfig.INSTANCE.getBaseMaxWeight();
    }

    private static WeightBreakdown computeBreakdown(Player player) {
        WeightBreakdown b = new WeightBreakdown();

        // 1) 玩家物品栏（含盔甲槽、副手槽）
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.isEmpty()) continue;
            b.inventoryWeight += getStackWeight(stack, 1.0f);
            if (isBackpackStack(stack)) {
                b.backpackContentWeight += getBackpackContentsWeight(stack, 1);
            }
        }

        // 2) Curios 饰品栏（含穿戴在背槽的背包）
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

    /**
     * 计算单个物品堆的重量。
     * TaCZ 枪械/弹药/配件按 NBT 子ID 精确查表；其余物品按注册名查表。
     */
    private static double getStackWeight(ItemStack stack, float ratio) {
        if (stack.isEmpty()) return 0.0;
        Double specific = getTaczSpecificWeight(stack);
        double itemWeight = specific != null ? specific : ItemWeightManager.getWeight(stack.getItem());
        return itemWeight * stack.getCount() * ratio;
    }

    /**
     * 获取 TaCZ 物品的具体重量（按 NBT 子ID 查表）。
     * 仅当物品属于 TaCZ 且配置表中存在对应子ID时返回具体重量，否则返回 null（走普通物品重量）。
     * 兼容 TaCZ 1.1.7 与 1.2.0+：核心物品ID不变（modern_kinetic_gun / ammo / attachment），
     * 且对携带 GunId 的将来新增枪械物品也按枪械重量处理。
     */
    public static Double getTaczSpecificWeight(ItemStack stack) {
        if (stack.isEmpty()) return null;
        ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (itemId == null || !itemId.getNamespace().equals(TACZ_MOD_ID)) return null;

        // 弹药箱（带 AmmoId 的容器）不按单发弹药处理
        if (itemId.equals(TACZ_AMMO_BOX_ITEM)) return null;

        String subId = null;
        if (itemId.equals(TACZ_GUN_ITEM)) {
            subId = getTagString(stack, NBT_GUN_ID);
        } else if (itemId.equals(TACZ_AMMO_ITEM)) {
            subId = getTagString(stack, NBT_AMMO_ID);
        } else if (itemId.equals(TACZ_ATTACHMENT_ITEM)) {
            subId = getTagString(stack, NBT_ATTACHMENT_ID);
        } else {
            // 未来版本/扩展枪械物品：只要 NBT 携带 GunId 就按枪械重量查表
            String gunId = getTagString(stack, NBT_GUN_ID);
            if (!gunId.isEmpty()) subId = gunId;
        }
        if (subId == null || subId.isEmpty()) return null;

        return ItemWeightManager.getWeightExact(subId);
    }

    private static String getTagString(ItemStack stack, String key) {
        if (stack.getTag() == null) return "";
        return stack.getTag().getString(key);
    }

    /**
     * 是否为背包类物品。
     * 注意：必须按「物品路径名」而不是完整 ID 判断——Traveler's Backpack 的命名空间
     * travelersbackpack 本身含 backpack，若按完整 ID 做子串匹配会把软管、升级件、睡袋
     * 等非背包物品全部误判为背包。这里改为路径名 + 容器能力（ITEM_HANDLER）双重判断。
     */
    public static boolean isBackpackStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;

        ResourceLocation registryName = ForgeRegistries.ITEMS.getKey(stack.getItem());
        String path = registryName != null ? registryName.getPath().toLowerCase() : "";
        boolean isBackpackByKey = path.contains("backpack")
                || (path.contains("bag") && !path.contains("sleeping_bag"));

        boolean hasInventory = stack.getCapability(ForgeCapabilities.ITEM_HANDLER).isPresent();

        return isBackpackByKey || hasInventory;
    }

    /** 计算背包内容物总重（工具提示使用，含 TB 工具/升级栏、SB 升级槽） */
    public static double getBackpackContentWeight(ItemStack backpackStack) {
        if (!isBackpackStack(backpackStack)) return 0.0;
        return getBackpackContentsWeight(backpackStack, 1);
    }

    /**
     * 计算某个背包内容物重量（含嵌套背包、模组专用槽位）。
     * Traveler's Backpack 走官方 wrapper 通道，其余走通用 ITEM_HANDLER 能力 + 可选的精妙背包升级槽。
     */
    private static double getBackpackContentsWeight(ItemStack backpackStack, int depth) {
        if (depth > MAX_BACKPACK_DEPTH) return 0.0;
        float ratio = ItemWeightManager.getBackpackRatio(backpackStack.getItem());
        boolean countUpgrades = WeightMainConfig.INSTANCE.isCountBackpackUpgradeItems();

        // Traveler's Backpack：储物槽 + 工具槽 [+ 升级槽]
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
            // TB 通道不可用 → 回退到通用 ITEM_HANDLER 读取
        }

        // 通用背包：物品堆 ITEM_HANDLER 能力（潜影盒、精妙背包存储槽、其他模组背包等）
        double weight = calculateBackpackContentWeight(backpackStack, ratio, depth);

        // 精妙背包：补充升级槽（其 ITEM_HANDLER 仅返回存储槽）
        if (countUpgrades) {
            List<ItemStack> upgrades = BackpackCompat.getSophisticatedBackpacksUpgradeStacks(backpackStack);
            if (upgrades != null && !upgrades.isEmpty()) {
                weight += calculateListWeight(upgrades, ratio, depth);
            }
        }
        return weight;
    }

    /**
     * 递归计算背包内容物重量（通用 ITEM_HANDLER 通道）。
     * @param depth 当前递归深度，超过上限直接返回 0，防止异常背包结构导致死循环
     */
    public static double calculateBackpackContentWeight(ItemStack backpackStack, float ratio, int depth) {
        if (depth > MAX_BACKPACK_DEPTH) return 0.0;

        final double[] contentWeight = {0.0};
        backpackStack.getCapability(ForgeCapabilities.ITEM_HANDLER).ifPresent(handler ->
                contentWeight[0] += calculateHandlerWeight(handler, ratio, depth));
        return contentWeight[0];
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
