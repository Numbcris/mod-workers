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
import java.util.UUID;

public record SyncWorkerAreasPayload(BlockPos heartPos,
                                     List<WorkerAreaEntry> entries) implements CustomPacketPayload {

    public record WorkerAreaEntry(UUID uuid, String name, int jobOrdinal, int colorIndex, List<Long> cells) {}

    public static final Type<SyncWorkerAreasPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ModWorkers.MODID, "sync_worker_areas"));

    public static final StreamCodec<FriendlyByteBuf, SyncWorkerAreasPayload> STREAM_CODEC =
            StreamCodec.of(SyncWorkerAreasPayload::write, SyncWorkerAreasPayload::read);

    private static void write(FriendlyByteBuf buf, SyncWorkerAreasPayload payload) {
        BlockPos.STREAM_CODEC.encode(buf, payload.heartPos());
        buf.writeVarInt(payload.entries().size());
        for (WorkerAreaEntry entry : payload.entries()) {
            buf.writeUUID(entry.uuid());
            buf.writeUtf(entry.name());
            buf.writeVarInt(entry.jobOrdinal());
            buf.writeVarInt(entry.colorIndex());
            buf.writeVarInt(entry.cells().size());
            for (long cell : entry.cells()) {
                buf.writeLong(cell);
            }
        }
    }

    private static SyncWorkerAreasPayload read(FriendlyByteBuf buf) {
        BlockPos pos = BlockPos.STREAM_CODEC.decode(buf);
        int entryCount = buf.readVarInt();
        List<WorkerAreaEntry> entries = new ArrayList<>(entryCount);
        for (int i = 0; i < entryCount; i++) {
            UUID uuid = buf.readUUID();
            String name = buf.readUtf();
            int jobOrdinal = buf.readVarInt();
            int colorIndex = buf.readVarInt();
            int cellCount = buf.readVarInt();
            List<Long> cells = new ArrayList<>(cellCount);
            for (int j = 0; j < cellCount; j++) {
                cells.add(buf.readLong());
            }
            entries.add(new WorkerAreaEntry(uuid, name, jobOrdinal, colorIndex, cells));
        }
        return new SyncWorkerAreasPayload(pos, entries);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleClient(SyncWorkerAreasPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
            if (mc.screen instanceof com.cris.modworkers.client.PanoramicViewScreen screen) {
                screen.receiveWorkerData(payload.heartPos(), payload.entries());
            }
        });
    }
}
