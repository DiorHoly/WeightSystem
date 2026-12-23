package weight;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

@Mod.EventBusSubscriber(modid = WeightMod.MOD_ID)
public class WeightCommands {

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(buildCommand());
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildCommand() {
        return Commands.literal("weight")
                // ===== 查询当前负重（玩家查自己，权限2可查他人） =====
                .then(Commands.literal("query")
                        .executes(ctx -> queryPlayer(ctx.getSource(), ctx.getSource().getPlayerOrException()))
                        .then(Commands.argument("player", EntityArgument.player())
                                .requires(source -> source.hasPermission(2))
                                .executes(ctx -> queryPlayer(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"))))
                )
                // ===== 查看模组兼容状态（饰品栏 / 旅行者背包 / 精妙背包 / TaCZ） =====
                .then(Commands.literal("compat")
                        .executes(ctx -> compatStatus(ctx.getSource(), ctx.getSource().getPlayerOrException()))
                )
                // ===== 修改玩家负重上限指令（权限等级4） =====
                .then(Commands.literal("max")
                        .requires(source -> source.hasPermission(4))
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("max_weight", DoubleArgumentType.doubleArg(0.0, 100000.0))
                                        .executes(ctx -> {
                                            Player targetPlayer = EntityArgument.getPlayer(ctx, "player");
                                            double newMaxWeight = DoubleArgumentType.getDouble(ctx, "max_weight");
                                            AttributeInstance weightAttribute = targetPlayer.getAttribute(WeightAttributes.MAX_CARRY_WEIGHT.get());

                                            if (weightAttribute == null) {
                                                ctx.getSource().sendFailure(Component.literal("无法获取玩家 " + targetPlayer.getName().getString() + " 的负重属性"));
                                                return 0;
                                            }

                                            weightAttribute.setBaseValue(newMaxWeight);
                                            String successMsg = "已将玩家 " + targetPlayer.getName().getString() + " 的负重上限设置为 " + String.format("%.1f", newMaxWeight) + " kg";
                                            ctx.getSource().sendSuccess(() -> Component.literal(successMsg), true);
                                            targetPlayer.sendSystemMessage(Component.literal("你的负重上限已被管理员设置为 " + String.format("%.1f", newMaxWeight) + " kg"));
                                            WeightMod.LOGGER.info(successMsg);
                                            return 1;
                                        })
                                )
                        )
                        .then(Commands.literal("reset")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(ctx -> {
                                            Player targetPlayer = EntityArgument.getPlayer(ctx, "player");
                                            AttributeInstance weightAttribute = targetPlayer.getAttribute(WeightAttributes.MAX_CARRY_WEIGHT.get());

                                            if (weightAttribute == null) {
                                                ctx.getSource().sendFailure(Component.literal("无法获取玩家 " + targetPlayer.getName().getString() + " 的负重属性"));
                                                return 0;
                                            }

                                            double defaultWeight = WeightAttributes.MAX_CARRY_WEIGHT.get().getDefaultValue();
                                            weightAttribute.setBaseValue(defaultWeight);
                                            String successMsg = "已将玩家 " + targetPlayer.getName().getString() + " 的负重上限重置为默认值 " + String.format("%.1f", defaultWeight) + " kg";
                                            ctx.getSource().sendSuccess(() -> Component.literal(successMsg), true);
                                            targetPlayer.sendSystemMessage(Component.literal("你的负重上限已被管理员重置为默认值 " + String.format("%.1f", defaultWeight) + " kg"));
                                            WeightMod.LOGGER.info(successMsg);
                                            return 1;
                                        })
                                )
                        )
                )
                // ===== 设置物品重量（支持物品注册名与 TaCZ 枪械/弹药/配件ID） =====
                .then(Commands.literal("set")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("item", ResourceLocationArgument.id())
                                .suggests((ctx, builder) -> {
                                    for (String key : allWeightKeys()) {
                                        builder.suggest(key);
                                    }
                                    return builder.buildFuture();
                                })
                                .then(Commands.argument("weight", DoubleArgumentType.doubleArg(0))
                                        .executes(ctx -> {
                                            ResourceLocation itemId = ResourceLocationArgument.getId(ctx, "item");
                                            double weight = DoubleArgumentType.getDouble(ctx, "weight");

                                            if (!ForgeRegistries.ITEMS.containsKey(itemId)
                                                    && ItemWeightManager.getWeightExact(itemId.toString()) == null) {
                                                ctx.getSource().sendFailure(Component.literal("物品ID或重量键无效：" + itemId));
                                                return 0;
                                            }

                                            ItemWeightManager.setItemWeight(itemId.toString(), weight);
                                            ItemWeightManager.saveCustomWeights();
                                            WeightNetwork.syncToAllPlayers();

                                            ctx.getSource().sendSuccess(() ->
                                                    Component.literal("已设置 " + itemId + " 重量为 " + weight), true);
                                            return 1;
                                        })
                                )
                        )
                )
                // ===== 查询物品当前重量 =====
                .then(Commands.literal("get")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("item", ResourceLocationArgument.id())
                                .suggests((ctx, builder) -> {
                                    for (String key : allWeightKeys()) {
                                        builder.suggest(key);
                                    }
                                    return builder.buildFuture();
                                })
                                .executes(ctx -> {
                                    ResourceLocation itemId = ResourceLocationArgument.getId(ctx, "item");

                                    Double weight = ItemWeightManager.getWeightExact(itemId.toString());
                                    if (weight != null) {
                                        ctx.getSource().sendSuccess(() ->
                                                Component.literal(itemId + " 当前重量: " + weight + " kg"), false);
                                        return 1;
                                    }
                                    if (ForgeRegistries.ITEMS.containsKey(itemId)) {
                                        double fallback = ItemWeightManager.getWeight(ForgeRegistries.ITEMS.getValue(itemId));
                                        ctx.getSource().sendSuccess(() ->
                                                Component.literal(itemId + " 未单独配置，使用兜底重量: " + fallback + " kg"), false);
                                        return 1;
                                    }
                                    ctx.getSource().sendFailure(Component.literal("未找到物品或重量键：" + itemId));
                                    return 0;
                                })
                        )
                )
                .then(Commands.literal("default")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("item", ResourceLocationArgument.id())
                                .suggests((ctx, builder) -> {
                                    for (String key : allWeightKeys()) {
                                        builder.suggest(key);
                                    }
                                    return builder.buildFuture();
                                })
                                .executes(ctx -> {
                                    ResourceLocation itemId = ResourceLocationArgument.getId(ctx, "item");
                                    ItemWeightManager.resetItemWeight(itemId.toString());
                                    ItemWeightManager.saveCustomWeights();
                                    WeightNetwork.syncToAllPlayers();

                                    ctx.getSource().sendSuccess(() ->
                                            Component.literal("已重置 " + itemId + " 重量为默认值"), true);
                                    return 1;
                                })
                        )
                )
                .then(Commands.literal("resetall")
                        .requires(source -> source.hasPermission(2))
                        .executes(ctx -> {
                            ItemWeightManager.resetAllWeights();
                            ItemWeightManager.saveCustomWeights();
                            WeightNetwork.syncToAllPlayers();

                            ctx.getSource().sendSuccess(() ->
                                    Component.literal("已重置所有物品重量为模组内置默认值"), true);
                            return 1;
                        })
                )
                // ===== 背包折算比例管理 =====
                .then(Commands.literal("ratio")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("set")
                                .then(Commands.argument("backpack", ResourceLocationArgument.id())
                                        .suggests((ctx, builder) -> {
                                            for (String key : ratioKeys()) {
                                                builder.suggest(key);
                                            }
                                            return builder.buildFuture();
                                        })
                                        .then(Commands.argument("ratio", DoubleArgumentType.doubleArg(0, 1))
                                                .executes(ctx -> {
                                                    ResourceLocation backpackId = ResourceLocationArgument.getId(ctx, "backpack");
                                                    float ratio = (float) DoubleArgumentType.getDouble(ctx, "ratio");

                                                    if (!ForgeRegistries.ITEMS.containsKey(backpackId)
                                                            && ItemWeightManager.getBackpackRatioExact(backpackId.toString()) == null) {
                                                        ctx.getSource().sendFailure(Component.literal("背包ID无效：" + backpackId));
                                                        return 0;
                                                    }

                                                    ItemWeightManager.setBackpackRatio(backpackId.toString(), ratio);
                                                    ItemWeightManager.saveCustomRatios();

                                                    ctx.getSource().sendSuccess(() ->
                                                            Component.literal("已设置 " + backpackId + " 折算比例为 " + ratio), true);
                                                    return 1;
                                                })
                                        )
                                )
                        )
                        .then(Commands.literal("reset")
                                .then(Commands.argument("backpack", ResourceLocationArgument.id())
                                        .suggests((ctx, builder) -> {
                                            for (String key : ratioKeys()) {
                                                builder.suggest(key);
                                            }
                                            return builder.buildFuture();
                                        })
                                        .executes(ctx -> {
                                            ResourceLocation backpackId = ResourceLocationArgument.getId(ctx, "backpack");
                                            ItemWeightManager.resetBackpackRatio(backpackId.toString());
                                            ItemWeightManager.saveCustomRatios();

                                            ctx.getSource().sendSuccess(() ->
                                                    Component.literal("已重置 " + backpackId + " 折算比例为默认值"), true);
                                            return 1;
                                        })
                                )
                        )
                        .then(Commands.literal("get")
                                .then(Commands.argument("backpack", ResourceLocationArgument.id())
                                        .suggests((ctx, builder) -> {
                                            for (String key : ratioKeys()) {
                                                builder.suggest(key);
                                            }
                                            return builder.buildFuture();
                                        })
                                        .executes(ctx -> {
                                            ResourceLocation backpackId = ResourceLocationArgument.getId(ctx, "backpack");

                                            Float ratio = ItemWeightManager.getBackpackRatioExact(backpackId.toString());
                                            if (ratio == null && ForgeRegistries.ITEMS.containsKey(backpackId)) {
                                                ratio = ItemWeightManager.getBackpackRatio(ForgeRegistries.ITEMS.getValue(backpackId));
                                            }
                                            if (ratio == null) {
                                                ctx.getSource().sendFailure(Component.literal("背包ID无效：" + backpackId));
                                                return 0;
                                            }
                                            float finalRatio = ratio;
                                            ctx.getSource().sendSuccess(() ->
                                                    Component.literal(backpackId + " 的折算比例为 " + finalRatio), false);
                                            return 1;
                                        })
                                )
                        )
                        .then(Commands.literal("list")
                                .executes(ctx -> {
                                    Map<String, Float> ratios = ItemWeightManager.getAllRatios();
                                    ctx.getSource().sendSuccess(() -> Component.literal("=== 当前背包折算比例（共 " + ratios.size() + " 条） ==="), false);
                                    ratios.entrySet().stream()
                                            .sorted(Map.Entry.comparingByKey())
                                            .forEach(entry -> ctx.getSource().sendSuccess(() ->
                                                    Component.literal(entry.getKey() + " → " + entry.getValue()), false));
                                    return 1;
                                })
                        )
                )
                // ===== 移速惩罚管理 =====
                .then(Commands.literal("speed")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("enable")
                                .executes(ctx -> {
                                    SpeedPenaltyConfig.INSTANCE.setEnabled(true);
                                    ctx.getSource().sendSuccess(() -> Component.literal("移速惩罚已启用"), true);
                                    return 1;
                                })
                        )
                        .then(Commands.literal("disable")
                                .executes(ctx -> {
                                    SpeedPenaltyConfig.INSTANCE.setEnabled(false);
                                    ctx.getSource().sendSuccess(() -> Component.literal("移速惩罚已禁用"), true);
                                    return 1;
                                })
                        )
                        .then(Commands.literal("add")
                                .then(Commands.argument("percent", DoubleArgumentType.doubleArg(0, 1))
                                        .then(Commands.argument("multiplier", DoubleArgumentType.doubleArg(0.01, 10))
                                                .executes(ctx -> {
                                                    float percent = (float) DoubleArgumentType.getDouble(ctx, "percent");
                                                    float multiplier = (float) DoubleArgumentType.getDouble(ctx, "multiplier");

                                                    SpeedPenaltyConfig.INSTANCE.addOrUpdateRule(percent, multiplier);
                                                    String msg = String.format("已添加移速惩罚规则：重量百分比>%.0f%% 移速乘数×%.2f",
                                                            percent * 100, multiplier);
                                                    ctx.getSource().sendSuccess(() -> Component.literal(msg), true);
                                                    WeightMod.LOGGER.info(msg);
                                                    return 1;
                                                })
                                        )
                                )
                        )
                        .then(Commands.literal("remove")
                                .then(Commands.argument("percent", DoubleArgumentType.doubleArg(0, 1))
                                        .executes(ctx -> {
                                            float percent = (float) DoubleArgumentType.getDouble(ctx, "percent");
                                            SpeedPenaltyConfig.INSTANCE.removeRule(percent);
                                            String msg = String.format("已删除重量百分比>%.0f%% 的移速惩罚规则", percent * 100);
                                            ctx.getSource().sendSuccess(() -> Component.literal(msg), true);
                                            WeightMod.LOGGER.info(msg);
                                            return 1;
                                        })
                                )
                        )
                        .then(Commands.literal("reset")
                                .executes(ctx -> {
                                    SpeedPenaltyConfig.INSTANCE.resetRules();
                                    String msg = "已重置所有移速惩罚规则为默认值";
                                    ctx.getSource().sendSuccess(() -> Component.literal(msg), true);
                                    WeightMod.LOGGER.info(msg);
                                    return 1;
                                })
                        )
                        .then(Commands.literal("list")
                                .executes(ctx -> {
                                    ctx.getSource().sendSuccess(() ->
                                            Component.literal("=== 当前移速惩罚规则（惩罚" + (SpeedPenaltyConfig.INSTANCE.isEnabled() ? "启用" : "禁用") + "） ==="), false);
                                    for (SpeedPenaltyConfig.SpeedPenaltyRule rule : SpeedPenaltyConfig.INSTANCE.getPenaltyRules()) {
                                        String ruleMsg = String.format("重量>%.0f%% → 移速×%.2f",
                                                rule.getPercent() * 100, rule.getMultiplier());
                                        ctx.getSource().sendSuccess(() -> Component.literal(ruleMsg), false);
                                    }
                                    return 1;
                                })
                        )
                )
                // ===== 重新加载配置 =====
                .then(Commands.literal("reload")
                        .requires(source -> source.hasPermission(4))
                        .executes(ctx -> {
                            WeightMainConfig.INSTANCE.load();
                            ItemWeightManager.reload();
                            SpeedPenaltyConfig.INSTANCE.load();
                            WeightNetwork.syncToAllPlayers();
                            ctx.getSource().sendSuccess(() -> Component.literal("负重配置已重新加载并向所有玩家同步"), true);
                            return 1;
                        })
                );
    }

    private static int queryPlayer(CommandSourceStack source, Player player) {
        WeightCalculator.WeightBreakdown b = WeightCalculator.getWeightBreakdown(player);
        double max = WeightCalculator.getMaxWeight(player);
        double percent = max > 0 ? b.total / max * 100 : 0;
        boolean overweight = b.total > max;
        String head = String.format("%s 负重: %.1f / %.1f kg (%.0f%%)%s",
                player.getName().getString(), b.total, max, percent, overweight ? " §c[超重!]" : " §a[正常]");
        source.sendSuccess(() -> Component.literal(head), false);

        String detail = String.format("  §7物品栏: §f%.1f kg §7| 饰品栏: §f%.1f kg §7(%d 件) | 背包内容: §f%.1f kg",
                b.inventoryWeight, b.curiosWeight, b.curioCount, b.backpackContentWeight);
        if (Math.abs(b.enchantModifier - 1.0) > 1.0E-4) {
            detail += String.format(" | 附魔修正: ×%.2f", b.enchantModifier);
        }
        if (b.travelBackpackWorn) {
            detail += " | 穿戴: 旅行者背包";
        }
        String finalDetail = detail;
        source.sendSuccess(() -> Component.literal(finalDetail), false);
        return 1;
    }

    /** /weight compat：输出各兼容通道的启用状态，便于游戏内自检 */
    private static int compatStatus(CommandSourceStack source, Player player) {
        source.sendSuccess(() -> Component.literal("=== 负重模组兼容状态 ==="), false);

        String curiosStatus;
        if (!BackpackCompat.isCuriosLoaded()) {
            curiosStatus = "未安装";
        } else if (BackpackCompat.isCuriosCompatActive()) {
            curiosStatus = "已启用（饰品栏 " + BackpackCompat.getCuriosEquippedStacks(player).size() + " 件）";
        } else {
            curiosStatus = "已安装但读取失败（已回退为不计入）";
        }
        String c1 = curiosStatus;
        source.sendSuccess(() -> Component.literal("Curios 饰品栏: " + c1), false);

        WeightCalculator.WeightBreakdown b = WeightCalculator.getWeightBreakdown(player);
        String tbStatus;
        if (!BackpackCompat.isTravelersBackpackLoaded()) {
            tbStatus = "未安装";
        } else {
            tbStatus = "已启用（储物/工具/升级槽" + (b.travelBackpackWorn ? "，当前穿戴中" : "，当前未穿戴") + "）";
        }
        String c2 = tbStatus;
        source.sendSuccess(() -> Component.literal("Traveler's Backpack 旅行者背包: " + c2), false);

        String sbStatus = BackpackCompat.isSophisticatedBackpacksLoaded()
                ? "已启用（存储槽 + 升级槽）" : "未安装";
        source.sendSuccess(() -> Component.literal("Sophisticated Backpacks 精妙背包: " + sbStatus), false);

        boolean tacz = net.minecraftforge.fml.ModList.get().isLoaded(WeightCalculator.TACZ_MOD_ID);
        source.sendSuccess(() -> Component.literal("TaCZ 枪械工坊: " + (tacz ? "已启用（枪械/弹药/配件按 NBT 子ID 查表）" : "未安装")), false);

        int backpackCount = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (WeightCalculator.isBackpackStack(player.getInventory().getItem(i))) backpackCount++;
        }
        backpackCount += (int) BackpackCompat.getCuriosEquippedStacks(player).stream()
                .filter(WeightCalculator::isBackpackStack).count();
        int finalBackpackCount = backpackCount;
        source.sendSuccess(() -> Component.literal("当前携带背包数量（物品栏+饰品栏）: " + finalBackpackCount), false);
        return 1;
    }

    /** 所有可用的重量键：注册物品ID + 配置中的自定义键（TaCZ 子ID 等） */
    private static Set<String> allWeightKeys() {
        LinkedHashSet<String> keys = new LinkedHashSet<>(ItemWeightManager.getAllWeights().keySet());
        for (ResourceLocation id : ForgeRegistries.ITEMS.getKeys()) {
            keys.add(id.toString());
        }
        return keys;
    }

    /** 背包比例相关键：注册物品中名称含 backpack/bag 的 + 配置中已有的键 */
    private static Set<String> ratioKeys() {
        LinkedHashSet<String> keys = new LinkedHashSet<>(ItemWeightManager.getAllRatios().keySet());
        for (ResourceLocation id : ForgeRegistries.ITEMS.getKeys()) {
            if (id.toString().contains("backpack") || id.toString().contains("bag")) {
                keys.add(id.toString());
            }
        }
        return keys;
    }
}
