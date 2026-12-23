package weight;

import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.registries.ForgeRegistries;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 背包类模组 & 饰品栏兼容层（全部通过反射按需访问，不产生编译期/运行期硬依赖）。
 *
 * <p>已适配：</p>
 * <ul>
 *   <li><b>Curios（饰品栏）</b>：读取全部已装备饰品（包含背槽 back 中的背包）。
 *       首选 {@code ICuriosItemHandler.getEquippedCurios()}，旧版本缺少该方法时自动回退
 *       到 {@code getCurios()} → {@code ICurioStacksHandler.getStacks()} 逐个槽位读取。</li>
 *   <li><b>Traveler's Backpack（旅行者背包）</b>：通过其官方
 *       {@code BackpackWrapper.fromStack(stack)} 读取储物槽 + 工具槽 + 升级槽，
 *       覆盖穿戴在饰品栏背槽以及放在物品栏里的背包。</li>
 *   <li><b>Sophisticated Backpacks（精妙背包）</b>：背包本体与存储槽走通用
 *       ITEM_HANDLER 能力；额外通过 {@code CapabilityBackpackWrapper} 读取升级槽，
 *       把已安装的升级件也计入背包内容物。</li>
 * </ul>
 * 未安装对应模组时相关方法直接返回空/null，对原逻辑零影响；反射失败会自动停用对应通道并回退到通用逻辑。
 */
public final class BackpackCompat {
    private static final String CURIOS_MOD_ID = "curios";
    private static final String TB_MOD_ID = "travelersbackpack";
    private static final String SB_MOD_ID = "sophisticatedbackpacks";

    private static final String CURIOS_API_CLASS = "top.theillusivec4.curios.api.CuriosApi";
    private static final String CURIOS_HANDLER_CLASS = "top.theillusivec4.curios.api.type.capability.ICuriosItemHandler";
    private static final String CURIOS_STACKS_HANDLER_CLASS = "top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler";
    private static final String TB_WRAPPER_CLASS = "com.tiviacz.travelersbackpack.inventory.BackpackWrapper";
    private static final String SB_CAPABILITY_CLASS = "net.p3pp3rf1y.sophisticatedbackpacks.api.CapabilityBackpackWrapper";
    private static final String SB_STORAGE_WRAPPER_CLASS = "net.p3pp3rf1y.sophisticatedcore.api.IStorageWrapper";

    // ---------- Curios ----------
    private static Boolean curiosLoaded;
    private static Method getCuriosInventoryMethod;
    private static Method getEquippedCuriosMethod;
    private static Method getCuriosMethod;
    private static Method getStacksMethod;
    private static boolean curiosUnavailable = false;
    private static boolean curiosEquippedApiUnavailable = false;

    // ---------- Traveler's Backpack ----------
    private static Boolean tbLoaded;
    private static Method tbFromStackMethod;
    private static Method tbGetStorageMethod;
    private static Method tbGetToolsMethod;
    private static Method tbGetUpgradesMethod;
    private static boolean tbUnavailable = false;

    // ---------- Sophisticated Backpacks ----------
    private static Boolean sbLoaded;
    private static Object sbCapability;
    private static Method sbGetCapabilityInstanceMethod;
    private static Method stackGetCapabilityMethod;
    private static Method sbGetUpgradeHandlerMethod;
    private static boolean sbUnavailable = false;

    private BackpackCompat() {}

    // ==================== Curios 饰品栏 ====================

    /** Curios 模组是否已加载（仅判断一次） */
    public static boolean isCuriosLoaded() {
        if (curiosLoaded == null) {
            try {
                curiosLoaded = ModList.get().isLoaded(CURIOS_MOD_ID);
            } catch (Throwable t) {
                curiosLoaded = false;
            }
        }
        return curiosLoaded;
    }

    /** Curios 扫描通道是否可用（已加载且反射未失败） */
    public static boolean isCuriosCompatActive() {
        return isCuriosLoaded() && !curiosUnavailable;
    }

    /**
     * 获取玩家 Curios 饰品栏中所有已装备的物品（包含隐藏槽位）。
     * 未安装 Curios 或读取失败时返回空列表（失败后自动停用，避免反复异常）。
     */
    public static List<ItemStack> getCuriosEquippedStacks(Player player) {
        if (player == null || !isCuriosLoaded() || curiosUnavailable) {
            return Collections.emptyList();
        }
        try {
            Object handler = getCuriosHandler(player);
            if (handler == null) return Collections.emptyList();

            List<ItemStack> stacks = new ArrayList<>();

            // 首选 getEquippedCurios()（Curios 5.x 合并视图）
            if (!curiosEquippedApiUnavailable) {
                try {
                    if (getEquippedCuriosMethod == null) {
                        Class<?> handlerClass = Class.forName(CURIOS_HANDLER_CLASS);
                        getEquippedCuriosMethod = handlerClass.getMethod("getEquippedCurios");
                    }
                    Object equipped = getEquippedCuriosMethod.invoke(handler);
                    if (equipped instanceof IItemHandler inv) {
                        collectStacks(inv, stacks);
                        return stacks;
                    }
                } catch (Throwable ignored) {
                    // 旧版 Curios 可能没有 getEquippedCurios → 回退到 getCurios() 逐槽读取
                    curiosEquippedApiUnavailable = true;
                }
            }

            // 回退：getCurios() → Map<String, ICurioStacksHandler> → getStacks()
            if (getCuriosMethod == null || getStacksMethod == null) {
                Class<?> handlerClass = Class.forName(CURIOS_HANDLER_CLASS);
                getCuriosMethod = handlerClass.getMethod("getCurios");
                Class<?> stacksHandlerClass = Class.forName(CURIOS_STACKS_HANDLER_CLASS);
                getStacksMethod = stacksHandlerClass.getMethod("getStacks");
            }
            Object mapObj = getCuriosMethod.invoke(handler);
            if (mapObj instanceof Map<?, ?> map) {
                for (Object stacksHandler : map.values()) {
                    if (stacksHandler == null) continue;
                    Object stacksObj = getStacksMethod.invoke(stacksHandler);
                    if (stacksObj instanceof IItemHandler inv) {
                        collectStacks(inv, stacks);
                    }
                }
            }
            return stacks;
        } catch (Throwable t) {
            curiosUnavailable = true;
            WeightMod.LOGGER.warn("Curios 兼容读取失败，已停用饰品栏扫描：{}", t.toString());
            return Collections.emptyList();
        }
    }

    private static Object getCuriosHandler(Player player) throws Exception {
        if (getCuriosInventoryMethod == null) {
            Class<?> apiClass = Class.forName(CURIOS_API_CLASS);
            getCuriosInventoryMethod = apiClass.getMethod("getCuriosInventory", LivingEntity.class);
        }
        Object lazyOptional = getCuriosInventoryMethod.invoke(null, player);
        if (!(lazyOptional instanceof LazyOptional<?> lazy)) return null;
        return lazy.resolve().orElse(null);
    }

    // ==================== Traveler's Backpack 旅行者背包 ====================

    /** Traveler's Backpack 模组是否已加载 */
    public static boolean isTravelersBackpackLoaded() {
        if (tbLoaded == null) {
            try {
                tbLoaded = ModList.get().isLoaded(TB_MOD_ID);
            } catch (Throwable t) {
                tbLoaded = false;
            }
        }
        return tbLoaded;
    }

    /** 物品是否属于 Traveler's Backpack 命名空间 */
    public static boolean isTravelersBackpackItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return id != null && id.getNamespace().equals(TB_MOD_ID);
    }

    /**
     * TB 背包储物槽 + 工具槽中的物品（穿戴/放在物品栏均适用）。
     * 返回 null 表示 TB 通道不可用（调用方应回退通用能力读取）；返回空列表表示通道可用但无物品。
     */
    public static List<ItemStack> getTravelersBackpackStoredContents(ItemStack backpackStack) {
        Object wrapper = getTravelersBackpackWrapper(backpackStack);
        if (wrapper == null) return null;
        List<ItemStack> result = new ArrayList<>();
        try {
            Object storage = tbGetStorageMethod.invoke(wrapper);
            if (storage instanceof IItemHandler inv) collectStacks(inv, result);
            Object tools = tbGetToolsMethod.invoke(wrapper);
            if (tools instanceof IItemHandler inv) collectStacks(inv, result);
            return result;
        } catch (Throwable t) {
            tbUnavailable = true;
            WeightMod.LOGGER.warn("Traveler's Backpack 储物读取失败，回退通用能力读取：{}", t.toString());
            return null;
        }
    }

    /** TB 背包升级槽中的物品（可配置是否计入）；失败返回 null */
    public static List<ItemStack> getTravelersBackpackUpgradeStacks(ItemStack backpackStack) {
        Object wrapper = getTravelersBackpackWrapper(backpackStack);
        if (wrapper == null) return null;
        List<ItemStack> result = new ArrayList<>();
        try {
            Object upgrades = tbGetUpgradesMethod.invoke(wrapper);
            if (upgrades instanceof IItemHandler inv) collectStacks(inv, result);
            return result;
        } catch (Throwable t) {
            tbUnavailable = true;
            WeightMod.LOGGER.warn("Traveler's Backpack 升级槽读取失败：{}", t.toString());
            return null;
        }
    }

    private static Object getTravelersBackpackWrapper(ItemStack backpackStack) {
        if (backpackStack == null || backpackStack.isEmpty() || !isTravelersBackpackLoaded() || tbUnavailable) {
            return null;
        }
        try {
            if (tbFromStackMethod == null) {
                Class<?> wrapperClass = Class.forName(TB_WRAPPER_CLASS);
                tbFromStackMethod = wrapperClass.getMethod("fromStack", ItemStack.class);
                tbGetStorageMethod = wrapperClass.getMethod("getStorage");
                tbGetToolsMethod = wrapperClass.getMethod("getTools");
                tbGetUpgradesMethod = wrapperClass.getMethod("getUpgrades");
            }
            return tbFromStackMethod.invoke(null, backpackStack);
        } catch (Throwable t) {
            tbUnavailable = true;
            WeightMod.LOGGER.warn("Traveler's Backpack 兼容通道不可用，回退通用能力读取：{}", t.toString());
            return null;
        }
    }

    // ==================== Sophisticated Backpacks 精妙背包 ====================

    /** Sophisticated Backpacks 模组是否已加载 */
    public static boolean isSophisticatedBackpacksLoaded() {
        if (sbLoaded == null) {
            try {
                sbLoaded = ModList.get().isLoaded(SB_MOD_ID);
            } catch (Throwable t) {
                sbLoaded = false;
            }
        }
        return sbLoaded;
    }

    /**
     * 读取精妙背包「已安装的升级件」物品列表。
     * 背包存储槽由通用 ITEM_HANDLER 能力读取（已验证 SB 的 ITEM_HANDLER 仅返回存储槽，
     * 不含升级槽），这里通过 CapabilityBackpackWrapper → getUpgradeHandler() 补齐升级槽。
     * 返回 null 表示不可用或无背包能力。
     */
    public static List<ItemStack> getSophisticatedBackpacksUpgradeStacks(ItemStack backpackStack) {
        if (backpackStack == null || backpackStack.isEmpty() || !isSophisticatedBackpacksLoaded() || sbUnavailable) {
            return null;
        }
        try {
            if (sbCapability == null) {
                Class<?> capClass = Class.forName(SB_CAPABILITY_CLASS);
                sbGetCapabilityInstanceMethod = capClass.getMethod("getCapabilityInstance");
                sbCapability = sbGetCapabilityInstanceMethod.invoke(null);
                stackGetCapabilityMethod = ItemStack.class.getMethod("getCapability", Capability.class, Direction.class);
            }
            Object lazy = stackGetCapabilityMethod.invoke(backpackStack, sbCapability, null);
            if (!(lazy instanceof LazyOptional<?> lo)) return null;
            Object wrapper = lo.resolve().orElse(null);
            if (wrapper == null) return null;

            if (sbGetUpgradeHandlerMethod == null) {
                try {
                    Class<?> storageWrapperClass = Class.forName(SB_STORAGE_WRAPPER_CLASS);
                    sbGetUpgradeHandlerMethod = storageWrapperClass.getMethod("getUpgradeHandler");
                } catch (Throwable ignored) {
                    sbGetUpgradeHandlerMethod = wrapper.getClass().getMethod("getUpgradeHandler");
                }
            }
            Object handlerObj = sbGetUpgradeHandlerMethod.invoke(wrapper);
            if (!(handlerObj instanceof IItemHandler handler)) return null;

            List<ItemStack> result = new ArrayList<>();
            collectStacks(handler, result);
            return result;
        } catch (Throwable t) {
            sbUnavailable = true;
            WeightMod.LOGGER.warn("Sophisticated Backpacks 升级槽读取失败，已停用升级件计重：{}", t.toString());
            return null;
        }
    }

    // ==================== 通用工具 ====================

    private static void collectStacks(IItemHandler handler, List<ItemStack> out) {
        int slots = handler.getSlots();
        for (int i = 0; i < slots; i++) {
            ItemStack stack = handler.getStackInSlot(i);
            if (stack != null && !stack.isEmpty()) {
                out.add(stack);
            }
        }
    }
}
