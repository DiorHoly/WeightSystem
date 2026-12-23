package weight;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;


import java.util.HashMap;
import java.util.Map;

/**
 * Server → client: full item weight map (sent on login and whenever weights change).
 */
public class WeightPacket implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<WeightPacket> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(WeightMod.MOD_ID, "weight_sync"));
    public static final StreamCodec<FriendlyByteBuf, WeightPacket> STREAM_CODEC =
            StreamCodec.ofMember(WeightPacket::encode, WeightPacket::decode);

    private final Map<String, Double> weightMap;
    private static final Gson GSON = new Gson();
    private static final java.lang.reflect.Type MAP_TYPE = new TypeToken<Map<String, Double>>() {}.getType();

    public WeightPacket(Map<String, Double> weightMap) {
        this.weightMap = new HashMap<>(weightMap);
    }

    public void encode(FriendlyByteBuf buf) {
        // NOTE: the weight map JSON is ~50 KB (1394 entries) — far above FriendlyByteBuf's
        // writeUtf limit (32767 chars), so it is sent as a length-prefixed UTF-8 byte array.
        buf.writeByteArray(GSON.toJson(weightMap).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    public static WeightPacket decode(FriendlyByteBuf buf) {
        String json = new String(buf.readByteArray(), java.nio.charset.StandardCharsets.UTF_8);
        Map<String, Double> map = GSON.fromJson(json, MAP_TYPE);
        return new WeightPacket(map == null ? new HashMap<>() : map);
    }

    public static void handle(WeightPacket payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            ItemWeightManager.setAllWeights(payload.weightMap);
            WeightMod.LOGGER.info("Client synced item weight config: {} entries", payload.weightMap.size());
        });
    }

    public Map<String, Double> getWeightMap() {
        return new HashMap<>(weightMap);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
