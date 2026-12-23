package weight;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.items.IItemHandler;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Compatibility layer for backpack mods & the Curios accessory slots (NeoForge 1.21.1).
 * Everything is accessed through reflection, so there is no compile-time or runtime hard dependency.
 *
 * <p>Adapted for 1.21.1:</p>
 * <ul>
 *   <li><b>Curios (accessory slots)</b>: reads all equipped curios (including backpacks worn in the
 *       back slot). {@code CuriosApi.getCuriosInventory(LivingEntity)} now returns
 *       {@code Optional<ICuriosItemHandler>}; {@code getEquippedCurios()} returns a NeoForge
 *       {@code IItemHandlerModifiable}. Falls back to {@code getCurios()} → {@code getStacks()}.</li>
 *   <li><b>Traveler's Backpack</b>: official {@code BackpackWrapper.fromStack(stack)} gives the
 *       storage / tools / upgrades {@code ItemStackHandler}s (covers worn and inventory backpacks).</li>
 *   <li><b>Sophisticated Backpacks</b>: storage goes through the generic ITEM_HANDLER capability;
 *       installed upgrades are read via {@code BackpackWrapper.fromStack(stack)} →
 *       {@code IStorageWrapper.getUpgradeHandler()} (1.21.1 has no CapabilityBackpackWrapper any more).</li>
 * </ul>
 * When a mod is absent the corresponding method simply returns an empty list / null; if reflection
 * fails the channel is disabled and the generic logic is used instead.
 */
public final class BackpackCompat {
    private static final String CURIOS_MOD_ID = "curios";
    private static final String TB_MOD_ID = "travelersbackpack";
    private static final String SB_MOD_ID = "sophisticatedbackpacks";

    private static final String CURIOS_API_CLASS = "top.theillusivec4.curios.api.CuriosApi";
    private static final String CURIOS_HANDLER_CLASS = "top.theillusivec4.curios.api.type.capability.ICuriosItemHandler";
    private static final String CURIOS_STACKS_HANDLER_CLASS = "top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler";
    private static final String TB_WRAPPER_CLASS = "com.tiviacz.travelersbackpack.inventory.BackpackWrapper";
    private static final String SB_WRAPPER_CLASS = "net.p3pp3rf1y.sophisticatedbackpacks.backpack.wrapper.BackpackWrapper";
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
    private static Method sbFromStackMethod;
    private static Method sbGetUpgradeHandlerMethod;
    private static boolean sbUnavailable = false;

    private BackpackCompat() {}

    // ==================== Curios accessory slots ====================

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

    public static boolean isCuriosCompatActive() {
        return isCuriosLoaded() && !curiosUnavailable;
    }

    /**
     * All equipped curios of the player (hidden slots included).
     * Empty list when Curios is missing or reading failed.
     */
    public static List<ItemStack> getCuriosEquippedStacks(Player player) {
        if (player == null || !isCuriosLoaded() || curiosUnavailable) {
            return Collections.emptyList();
        }
        try {
            Object handler = getCuriosHandler(player);
            if (handler == null) return Collections.emptyList();

            List<ItemStack> stacks = new ArrayList<>();

            // Preferred: getEquippedCurios() (Curios 9.x returns IItemHandlerModifiable)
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
                    curiosEquippedApiUnavailable = true;
                }
            }

            // Fallback: getCurios() → Map<String, ICurioStacksHandler> → getStacks()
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
            WeightMod.LOGGER.warn("Curios compat read failed, disabling accessory scan: {}", t.toString());
            return Collections.emptyList();
        }
    }

    private static Object getCuriosHandler(Player player) throws Exception {
        if (getCuriosInventoryMethod == null) {
            Class<?> apiClass = Class.forName(CURIOS_API_CLASS);
            getCuriosInventoryMethod = apiClass.getMethod("getCuriosInventory", LivingEntity.class);
        }
        Object result = getCuriosInventoryMethod.invoke(null, player);
        // Curios 9.x (1.21.1): Optional<ICuriosItemHandler>
        if (result instanceof java.util.Optional<?> opt) {
            return opt.orElse(null);
        }
        // Tolerate a direct handler return (future / other versions)
        return result;
    }

    // ==================== Traveler's Backpack ====================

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

    public static boolean isTravelersBackpackItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id != null && id.getNamespace().equals(TB_MOD_ID);
    }

    /**
     * Storage + tool slots of a Traveler's Backpack.
     * Returns null when the TB channel is unavailable (caller falls back to the generic capability).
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
            WeightMod.LOGGER.warn("Traveler's Backpack storage read failed, falling back to item handler: {}", t.toString());
            return null;
        }
    }

    /** Upgrade slots of a Traveler's Backpack; null on failure */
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
            WeightMod.LOGGER.warn("Traveler's Backpack upgrade slot read failed: {}", t.toString());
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
            WeightMod.LOGGER.warn("Traveler's Backpack compat channel unavailable, falling back to item handler: {}", t.toString());
            return null;
        }
    }

    // ==================== Sophisticated Backpacks ====================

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
     * Installed upgrade items of a Sophisticated Backpack.
     * Storage is read via the generic ITEM_HANDLER capability; in 1.21.1 the wrapper is obtained via
     * {@code BackpackWrapper.fromStack(stack)} → {@code IStorageWrapper.getUpgradeHandler()}.
     * Returns null when unavailable / no backpack wrapper.
     */
    public static List<ItemStack> getSophisticatedBackpacksUpgradeStacks(ItemStack backpackStack) {
        if (backpackStack == null || backpackStack.isEmpty() || !isSophisticatedBackpacksLoaded() || sbUnavailable) {
            return null;
        }
        try {
            if (sbFromStackMethod == null) {
                Class<?> wrapperClass = Class.forName(SB_WRAPPER_CLASS);
                sbFromStackMethod = wrapperClass.getMethod("fromStack", ItemStack.class);
                Class<?> storageWrapperClass = Class.forName(SB_STORAGE_WRAPPER_CLASS);
                sbGetUpgradeHandlerMethod = storageWrapperClass.getMethod("getUpgradeHandler");
            }
            Object wrapper = sbFromStackMethod.invoke(null, backpackStack);
            if (wrapper == null) return null;
            Object handlerObj = sbGetUpgradeHandlerMethod.invoke(wrapper);
            if (!(handlerObj instanceof IItemHandler handler)) return null;

            List<ItemStack> result = new ArrayList<>();
            collectStacks(handler, result);
            return result;
        } catch (Throwable t) {
            sbUnavailable = true;
            WeightMod.LOGGER.warn("Sophisticated Backpacks upgrade slot read failed, disabling upgrade counting: {}", t.toString());
            return null;
        }
    }

    // ==================== Helpers ====================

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
