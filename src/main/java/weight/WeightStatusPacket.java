package weight;

import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 服务器 → 客户端 的负重状态同步包。
 * 服务器周期性把权威的当前负重/最大负重发给客户端，HUD 优先使用该数据，
 * 避免客户端与服务器因背包内容差异导致显示不一致。
 */
public class WeightStatusPacket {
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

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> {
            if (context.getDirection().getReceptionSide().isClient()) {
                Minecraft mc = Minecraft.getInstance();
                if (mc.level != null) {
                    WeightHud.INSTANCE.setServerStatus(currentWeight, maxWeight, mc.level.getGameTime());
                }
            }
        });
        context.setPacketHandled(true);
    }
}
