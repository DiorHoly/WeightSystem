package weight;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(WeightMod.MOD_ID)
public class WeightMod {
    public static final String MOD_ID = "weight";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public WeightMod(IEventBus modEventBus, ModContainer modContainer) {
        WeightMainConfig.INSTANCE.load();

        modEventBus.addListener(this::commonSetup);
        WeightAttributes.registerAttributes(modEventBus);
        WeightNetwork.init(modEventBus);

        NeoForge.EVENT_BUS.register(this);
        NeoForge.EVENT_BUS.register(new WeightSpeedEvent());

        if (FMLEnvironment.dist == Dist.CLIENT) {
            NeoForge.EVENT_BUS.register(WeightHud.INSTANCE);
        }

        ItemWeightManager.loadAll();
        SpeedPenaltyConfig.INSTANCE.load();

        if (FMLEnvironment.dist == Dist.CLIENT) {
            WeightHudConfig.load();
        }

        LOGGER.info("Weight System initialized");
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            LOGGER.info("=== Weight System common setup complete ===");
        });
    }

    @SubscribeEvent
    public void onPlayerJoin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer serverPlayer) {
            WeightNetwork.syncToPlayer(serverPlayer);
            WeightNetwork.sendStatusTo(serverPlayer);
        }
    }

    @SubscribeEvent
    public void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        // Clean up the cached weight for the leaving player
        WeightCalculator.clearCache(event.getEntity().getUUID());
    }
}
