package com.cris.modworkers.network;

import com.cris.modworkers.ModWorkers;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;

public record SyncMinersPayload(BlockPos bannerPos, List<MinerEntry> miners) implements CustomPacketPayload {

    public record MinerEntry(int entityId, String name) {}

    public static final Type<SyncMinersPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ModWorkers.MODID, "sync_miners"));

    public static final StreamCodec<FriendlyByteBuf, SyncMinersPayload> STREAM_CODEC =
            StreamCodec.of(SyncMinersPayload::write, SyncMinersPayload::read);

    private static void write(FriendlyByteBuf buf, SyncMinersPayload payload) {
        BlockPos.STREAM_CODEC.encode(buf, payload.bannerPos());
        buf.writeVarInt(payload.miners().size());
        for (MinerEntry entry : payload.miners()) {
            buf.writeVarInt(entry.entityId());
            buf.writeUtf(entry.name());
        }
    }

    private static SyncMinersPayload read(FriendlyByteBuf buf) {
        BlockPos pos = BlockPos.STREAM_CODEC.decode(buf);
        int count = buf.readVarInt();
        List<MinerEntry> miners = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            miners.add(new MinerEntry(buf.readVarInt(), buf.readUtf()));
        }
        return new SyncMinersPayload(pos, miners);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleClient(SyncMinersPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
            mc.setScreen(new com.cris.modworkers.client.SummonMinerScreen(payload.bannerPos(), payload.miners()));
        });
    }
}
