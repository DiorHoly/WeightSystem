package weight;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public class WeightNetwork {
    private static final String PROTOCOL = "2.0";

    public static void init(IEventBus modEventBus) {
        modEventBus.addListener(WeightNetwork::registerPayloads);
        WeightMod.LOGGER.info("Network channel ready: {} (protocol {})", WeightMod.MOD_ID, PROTOCOL);
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(PROTOCOL);
        registrar.playToClient(WeightPacket.TYPE, WeightPacket.STREAM_CODEC, WeightPacket::handle);
        registrar.playToClient(WeightStatusPacket.TYPE, WeightStatusPacket.STREAM_CODEC, WeightStatusPacket::handle);
    }

    public static void syncToPlayer(ServerPlayer player) {
        if (player == null) return;
        PacketDistributor.sendToPlayer(player, new WeightPacket(ItemWeightManager.getAllWeights()));
    }

    public static void syncToAllPlayers() {
        PacketDistributor.sendToAllPlayers(new WeightPacket(ItemWeightManager.getAllWeights()));
        WeightMod.LOGGER.info("Synced item weight config to all online players");
    }

    /** Send authoritative weight status to a single player (HUD data) */
    public static void sendStatusTo(ServerPlayer player) {
        if (player == null) return;
        double current = WeightCalculator.getCurrentWeight(player);
        double max = WeightCalculator.getMaxWeight(player);
        PacketDistributor.sendToPlayer(player, new WeightStatusPacket(current, max));
    }
}
