package weight;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangeGameModeEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Weight-based movement speed penalty (NeoForge 1.21.1).
 * <ul>
 *   <li>Remembers the currently applied speed multiplier per player and only touches the
 *       attribute when it actually changes (no per-tick attribute churn / client sync).</li>
 *   <li>Uses a transient modifier ({@code addTransientModifier}) — never saved to player data.</li>
 *   <li>Periodically (every 10 ticks) sends the authoritative weight status to the client for the HUD.</li>
 * </ul>
 */
public class WeightSpeedEvent {
    private static final ResourceLocation SPEED_MODIFIER_ID = ResourceLocation.fromNamespaceAndPath(WeightMod.MOD_ID, "speed_penalty");
    private static final String SPEED_MODIFIER_NAME = "Weight speed penalty";
    private static final int STATUS_SYNC_INTERVAL = 10;

    /** Currently applied speed multiplier per player; null/absent = not applied yet */
    private final Map<UUID, Float> appliedMultiplier = new HashMap<>();

    @SubscribeEvent
    public void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.level().isClientSide()) return;

        // Periodically send authoritative weight data to the client (HUD prefers it)
        if (player.tickCount % STATUS_SYNC_INTERVAL == 0) {
            WeightNetwork.sendStatusTo(player);
        }

        GameType gameMode = player.gameMode.getGameModeForPlayer();
        if (gameMode == GameType.CREATIVE || gameMode == GameType.SPECTATOR
                || !SpeedPenaltyConfig.INSTANCE.isEnabled()) {
            // Creative/spectator or penalty disabled: ensure no penalty remains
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

    // Game mode change: update penalty immediately
    @SubscribeEvent
    public void onGameModeChange(PlayerChangeGameModeEvent event) {
        ServerPlayer player = event.getEntity() instanceof ServerPlayer ? (ServerPlayer) event.getEntity() : null;
        if (player == null || player.level().isClientSide()) return;
        appliedMultiplier.remove(player.getUUID());
        applyCurrent(player);
    }

    // Login: initialise and sync status immediately
    @SubscribeEvent
    public void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.level().isClientSide()) return;
        appliedMultiplier.remove(player.getUUID());
        applyCurrent(player);
        WeightNetwork.sendStatusTo(player);
    }

    // Respawn: recompute (guards against leftover modifiers across respawn)
    @SubscribeEvent
    public void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.level().isClientSide()) return;
        appliedMultiplier.remove(player.getUUID());
        applyCurrent(player);
    }

    // Logout: clean up the record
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

    /** Speed multiplier from current weight, 1.0 when no penalty applies */
    private float computeSpeedMultiplier(ServerPlayer player) {
        double current = WeightCalculator.getCurrentWeight(player);
        double max = WeightCalculator.getMaxWeight(player);

        if (max <= 0 || current <= 0) return 1.0f;

        float weightPercent = (float) (current / max);
        return SpeedPenaltyConfig.INSTANCE.getSpeedMultiplier(weightPercent);
    }

    /** Apply the speed multiplier; 1.0 only removes the modifier and leaves the attribute untouched */
    private void applySpeedModifier(ServerPlayer player, float multiplier) {
        AttributeInstance speedAttr = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speedAttr == null) return;

        speedAttr.removeModifier(SPEED_MODIFIER_ID);
        if (Math.abs(multiplier - 1.0f) > 1.0E-4f) {
            speedAttr.addTransientModifier(new AttributeModifier(
                    SPEED_MODIFIER_ID,
                    multiplier - 1.0, // ADD_MULTIPLIED_TOTAL: final = base * (1 + amount)
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL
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
