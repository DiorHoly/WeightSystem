package weight;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = WeightMod.MOD_ID, value = Dist.CLIENT)
public class WeightTooltipHandler {

    private static final String KEY_WEIGHT = "tooltip.weight.single";
    private static final String KEY_STACK_WEIGHT = "tooltip.weight.stack";
    private static final String KEY_BACKPACK_RATIO = "tooltip.weight.backpack_ratio";
    private static final String KEY_BACKPACK_CONTENT = "tooltip.weight.backpack_content";

    @SubscribeEvent
    @OnlyIn(Dist.CLIENT)
    public static void onItemTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty()) return;

        // TaCZ 枪械/弹药/配件按 NBT 子ID 显示具体重量，其余物品按注册名
        Double specificWeight = WeightCalculator.getTaczSpecificWeight(stack);
        double singleWeight = specificWeight != null ? specificWeight : ItemWeightManager.getWeight(stack.getItem());
        boolean backpack = WeightCalculator.isBackpackStack(stack);
        if (singleWeight <= 0 && !backpack) return;

        if (singleWeight > 0) {
            double totalWeight = singleWeight * stack.getCount();

            event.getToolTip().add(Component.literal(""));
            // 重量: XX kg
            event.getToolTip().add(
                    Component.literal("§7").append(Component.translatable(KEY_WEIGHT)) // 翻译"重量: "
                            .append(Component.literal("§e" + String.format("%.2f", singleWeight) + " kg")) // 数值的黄色
            );

            if (stack.getCount() > 1) {
                // 组重: XX kg
                event.getToolTip().add(
                        Component.literal("§7").append(Component.translatable(KEY_STACK_WEIGHT)) // 翻译"组重: "
                                .append(Component.literal("§a" + String.format("%.2f", totalWeight) + " kg")) // 数值的绿色
                );
            }
        }

        if (backpack) {
            float ratio = ItemWeightManager.getBackpackRatio(stack.getItem());
            double contentWeight = WeightCalculator.getBackpackContentWeight(stack);

            if (singleWeight <= 0) {
                event.getToolTip().add(Component.literal(""));
            }

            String ratioColor = ratio >= 0.8 ? "§a" : ratio >= 0.6 ? "§e" : "§c";
            event.getToolTip().add(
                    Component.literal("§7").append(Component.translatable(KEY_BACKPACK_RATIO))
                            .append(ratioColor + String.format("%.0f%%", ratio * 100))
            );

            if (contentWeight > 0) {
                // 内容物总重: XX kg
                event.getToolTip().add(
                        Component.literal("§7").append(Component.translatable(KEY_BACKPACK_CONTENT)) // 翻译"内容物总重: "
                                .append(Component.literal("§b" + String.format("%.2f", contentWeight) + " kg")) // 数值的浅蓝色
                );
            }
        }
    }
}
