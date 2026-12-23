package weight;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;

@EventBusSubscriber(modid = WeightMod.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
@OnlyIn(Dist.CLIENT)
public class WeightKeyBindings {
    public static final KeyMapping OPEN_HUD_SETTINGS = new KeyMapping(
            "key.weight.open_hud_settings",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            InputConstants.KEY_H,
            "category.weight.general"
    );

    @SubscribeEvent
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(OPEN_HUD_SETTINGS);
        WeightMod.LOGGER.info("Registered HUD settings key: H");
    }

    @EventBusSubscriber(modid = WeightMod.MOD_ID, value = Dist.CLIENT)
    public static class KeyPressHandler {
        @SubscribeEvent
        public static void onClientTick(ClientTickEvent.Post event) {
            if (OPEN_HUD_SETTINGS.consumeClick() && Minecraft.getInstance().screen == null) {
                Minecraft.getInstance().setScreen(new WeightHudConfigScreen(null));
            }
        }
    }
}
