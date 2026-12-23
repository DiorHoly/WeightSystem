package weight;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;

/**
 * Weight-related enchantments (1.21.1).
 * <p>
 * In 1.21.1 enchantments are data-driven: they are defined by JSON files in
 * {@code data/weight/enchantment/*.json} (see {@code weight_lifting.json},
 * {@code powerless.json}, {@code overwhelming_strength.json}) and their
 * treasure / curse / enchanting-table behaviour comes from the enchantment tag files
 * in {@code data/minecraft/tags/enchantment/}.
 * <p>
 * This class only resolves the enchantment holders from the level's registry access and
 * computes the resulting weight modifier for the player's chest armor.
 */
public final class WeightEnchantments {
    public static final ResourceKey<Enchantment> WEIGHT_LIFTING = key("weight_lifting");
    public static final ResourceKey<Enchantment> POWERLESS = key("powerless");
    public static final ResourceKey<Enchantment> OVERWHELMING_STRENGTH = key("overwhelming_strength");

    private WeightEnchantments() {}

    private static ResourceKey<Enchantment> key(String name) {
        return ResourceKey.create(Registries.ENCHANTMENT, ResourceLocation.fromNamespaceAndPath(WeightMod.MOD_ID, name));
    }

    private static Holder<Enchantment> holder(LivingEntity entity, ResourceKey<Enchantment> key) {
        try {
            return entity.level().registryAccess()
                    .registryOrThrow(Registries.ENCHANTMENT)
                    .getHolder(key)
                    .orElse(null);
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * Weight modifier from the enchantments on the player's chest armor:
     * <ul>
     *   <li>Weight Lifting: -10% per level (max level 5)</li>
     *   <li>Powerless: +20% per level (max level 3)</li>
     *   <li>Overwhelming Strength: total weight becomes 0</li>
     * </ul>
     */
    public static double calculateWeightModifier(LivingEntity entity) {
        double modifier = 1.0;

        ItemStack chest = entity.getItemBySlot(EquipmentSlot.CHEST);
        if (chest.isEmpty()) {
            return modifier;
        }

        Holder<Enchantment> overwhelming = holder(entity, OVERWHELMING_STRENGTH);
        if (overwhelming != null && chest.getEnchantmentLevel(overwhelming) > 0) {
            return 0.0;
        }

        Holder<Enchantment> lifting = holder(entity, WEIGHT_LIFTING);
        if (lifting != null) {
            int level = chest.getEnchantmentLevel(lifting);
            if (level > 0) {
                modifier -= level * 0.1;
            }
        }

        Holder<Enchantment> powerless = holder(entity, POWERLESS);
        if (powerless != null) {
            int level = chest.getEnchantmentLevel(powerless);
            if (level > 0) {
                modifier += level * 0.2;
            }
        }

        return Math.max(0.1, Math.min(3.0, modifier));
    }
}
