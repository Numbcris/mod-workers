package com.cris.modworkers.network;

import com.cris.modworkers.ModWorkers;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;

public record SyncEventsPayload(List<AlertData> alerts,
                                List<WorkerStatus> workers) implements CustomPacketPayload {

    public record AlertData(long gameTime, String workerName, String alertKey, String detail) {}
    public record WorkerStatus(String name, String job, String status, String problem) {}

    public static final Type<SyncEventsPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ModWorkers.MODID, "sync_events"));

    public static final StreamCodec<FriendlyByteBuf, SyncEventsPayload> STREAM_CODEC =
            StreamCodec.of(SyncEventsPayload::write, SyncEventsPayload::read);

    private static void write(FriendlyByteBuf buf, SyncEventsPayload payload) {
        buf.writeVarInt(payload.alerts().size());
        for (AlertData a : payload.alerts()) {
            buf.writeLong(a.gameTime());
            buf.writeUtf(a.workerName());
            buf.writeUtf(a.alertKey());
            buf.writeUtf(a.detail());
        }
        buf.writeVarInt(payload.workers().size());
        for (WorkerStatus w : payload.workers()) {
            buf.writeUtf(w.name());
            buf.writeUtf(w.job());
            buf.writeUtf(w.status());
            buf.writeUtf(w.problem());
        }
    }

    private static SyncEventsPayload read(FriendlyByteBuf buf) {
        int alertCount = buf.readVarInt();
        List<AlertData> alerts = new ArrayList<>(alertCount);
        for (int i = 0; i < alertCount; i++) {
            alerts.add(new AlertData(buf.readLong(), buf.readUtf(), buf.readUtf(), buf.readUtf()));
        }
        int workerCount = buf.readVarInt();
        List<WorkerStatus> workers = new ArrayList<>(workerCount);
        for (int i = 0; i < workerCount; i++) {
            workers.add(new WorkerStatus(buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readUtf()));
        }
        return new SyncEventsPayload(alerts, workers);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleClient(SyncEventsPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
            mc.setScreen(new com.cris.modworkers.client.NotebookScreen(payload.alerts(), payload.workers()));
        });
    }
}
