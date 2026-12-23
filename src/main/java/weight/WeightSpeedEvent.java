package weight;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerChangeGameModeEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 负重移速惩罚。
 * 优化点：
 *  - 记录每个玩家当前生效的移速乘数，仅在实际变化时增删修饰符，
 *    避免每 tick 无意义地 remove/add 导致属性反复同步客户端；
 *  - 使用瞬时修饰符（addTransientModifier），不会写入玩家存档；
 *  - 周期性（每 10 tick）向客户端同步服务器权威负重数据，供 HUD 显示。
 */
public class WeightSpeedEvent {
    private static final UUID SPEED_MODIFIER_ID = UUID.fromString("88888888-8888-8888-8888-888888888888");
    private static final int STATUS_SYNC_INTERVAL = 10;

    /** 每个玩家当前生效的移速乘数，null 表示尚未应用过 */
    private final Map<UUID, Float> appliedMultiplier = new HashMap<>();

    @SubscribeEvent
    public void onPlayerTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.level().isClientSide()) return;

        // 周期性向客户端同步权威负重数据（HUD 优先使用）
        if (player.tickCount % STATUS_SYNC_INTERVAL == 0) {
            WeightNetwork.sendStatusTo(player);
        }

        GameType gameMode = player.gameMode.getGameModeForPlayer();
        if (gameMode == GameType.CREATIVE || gameMode == GameType.SPECTATOR
                || !SpeedPenaltyConfig.INSTANCE.isEnabled()) {
            // 创造/旁观或惩罚关闭：确保无惩罚，且只有之前存在时才清理
            if (appliedMultiplier.remove(player.getUUID()) != null) {
                removeSpeedModifier(player);
            }
            return;
        }

        float multiplier = computeSpeedMultiplier(player);
        Float last = appliedMultiplier.get(player.getUUID());
        if (last == null || Float.compare(last, multiplier) != 0) {
            applySpeedModifier(player, multiplier);
            appliedMultiplier.put(player.getUUID(), multiplier);
        }
    }

    // 游戏模式切换时立即更新惩罚
    @SubscribeEvent
    public void onGameModeChange(PlayerChangeGameModeEvent event) {
        ServerPlayer player = event.getEntity() instanceof ServerPlayer ? (ServerPlayer) event.getEntity() : null;
        if (player == null || player.level().isClientSide()) return;
        appliedMultiplier.remove(player.getUUID());
        applyCurrent(player);
    }

    // 玩家登录时初始化并立即同步状态
    @SubscribeEvent
    public void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.level().isClientSide()) return;
        appliedMultiplier.remove(player.getUUID());
        applyCurrent(player);
        WeightNetwork.sendStatusTo(player);
    }

    // 玩家重生时重新计算（防止跨重生残留修饰符）
    @SubscribeEvent
    public void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.level().isClientSide()) return;
        appliedMultiplier.remove(player.getUUID());
        applyCurrent(player);
    }

    // 玩家退出时清理记录
    @SubscribeEvent
    public void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            appliedMultiplier.remove(player.getUUID());
        }
    }

    private void applyCurrent(ServerPlayer player) {
        GameType gameMode = player.gameMode.getGameModeForPlayer();
        if (gameMode == GameType.CREATIVE || gameMode == GameType.SPECTATOR
                || !SpeedPenaltyConfig.INSTANCE.isEnabled()) {
            removeSpeedModifier(player);
            return;
        }
        float multiplier = computeSpeedMultiplier(player);
        applySpeedModifier(player, multiplier);
        appliedMultiplier.put(player.getUUID(), multiplier);
    }

    /** 根据当前负重计算移速乘数，无惩罚时返回 1.0 */
    private float computeSpeedMultiplier(ServerPlayer player) {
        double current = WeightCalculator.getCurrentWeight(player);
        double max = WeightCalculator.getMaxWeight(player);

        if (max <= 0 || current <= 0) return 1.0f;

        float weightPercent = (float) (current / max);
        return SpeedPenaltyConfig.INSTANCE.getSpeedMultiplier(weightPercent);
    }

    /** 应用移速乘数：乘数为 1 时仅移除修饰符，不修改属性 */
    private void applySpeedModifier(ServerPlayer player, float multiplier) {
        AttributeInstance speedAttr = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speedAttr == null) return;

        speedAttr.removeModifier(SPEED_MODIFIER_ID);
        if (Math.abs(multiplier - 1.0f) > 1.0E-4f) {
            speedAttr.addTransientModifier(new AttributeModifier(
                    SPEED_MODIFIER_ID,
                    "Weight speed penalty",
                    multiplier - 1.0, // MULTIPLY_TOTAL：最终值 = 基础值 * (1 + 修饰值)
                    AttributeModifier.Operation.MULTIPLY_TOTAL
            ));
        }
    }

    private void removeSpeedModifier(ServerPlayer player) {
        AttributeInstance speedAttr = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speedAttr != null) {
            speedAttr.removeModifier(SPEED_MODIFIER_ID);
        }
    }
}
