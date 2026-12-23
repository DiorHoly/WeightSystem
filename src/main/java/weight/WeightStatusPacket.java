package weight;

import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.lang.reflect.Type;

/**
 * Server → client authoritative weight status (current / max weight), used by the HUD so
 * that what the player sees always matches the server-side speed penalty calculation.
 */
public class WeightStatusPacket implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<WeightStatusPacket> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(WeightMod.MOD_ID, "weight_status"));
    public static final StreamCodec<FriendlyByteBuf, WeightStatusPacket> STREAM_CODEC =
            StreamCodec.ofMember(WeightStatusPacket::encode, WeightStatusPacket::decode);

    private final double currentWeight;
    private final double maxWeight;

    public WeightStatusPacket(double currentWeight, double maxWeight) {
        this.currentWeight = currentWeight;
        this.maxWeight = maxWeight;
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeDouble(currentWeight);
        buf.writeDouble(maxWeight);
    }

    public static WeightStatusPacket decode(FriendlyByteBuf buf) {
        return new WeightStatusPacket(buf.readDouble(), buf.readDouble());
    }

    public static void handle(WeightStatusPacket payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null) {
                WeightHud.INSTANCE.setServerStatus(payload.currentWeight, payload.maxWeight, mc.level.getGameTime());
            }
        });
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
