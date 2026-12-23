package weight;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

@EventBusSubscriber(modid = WeightMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public class WeightAttributes {
    public static final DeferredRegister<Attribute> ATTRIBUTES = DeferredRegister.create(
            Registries.ATTRIBUTE, WeightMod.MOD_ID
    );

    public static final DeferredHolder<Attribute, Attribute> MAX_CARRY_WEIGHT = ATTRIBUTES.register(
            "max_carry_weight",
            () -> new RangedAttribute(
                    "attribute.name.weight.max_carry_weight",
                    WeightMainConfig.INSTANCE.getBaseMaxWeight(), // default value (from main config)
                    0.0,      // min value
                    100000.0  // max value (matches /weight max argument range)
            ).setSyncable(true)
    );

    @SubscribeEvent
    public static void onEntityAttributeModification(EntityAttributeModificationEvent event) {
        event.add(EntityType.PLAYER, MAX_CARRY_WEIGHT);
        WeightMod.LOGGER.info("Attached max_carry_weight attribute to player entity");
    }

    public static void registerAttributes(IEventBus modEventBus) {
        ATTRIBUTES.register(modEventBus);
        WeightMod.LOGGER.info("Registered custom attribute: max_carry_weight");
    }
}
