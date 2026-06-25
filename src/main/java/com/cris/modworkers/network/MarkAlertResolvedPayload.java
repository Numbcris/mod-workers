package com.cris.modworkers.network;

import com.cris.modworkers.ModWorkers;
import com.cris.modworkers.city.WorkerEventLog;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

public record MarkAlertResolvedPayload(int alertIndex, boolean resolved) implements CustomPacketPayload {

    public static final Type<MarkAlertResolvedPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ModWorkers.MODID, "mark_alert_resolved"));

    public static final StreamCodec<FriendlyByteBuf, MarkAlertResolvedPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, MarkAlertResolvedPayload::alertIndex,
                    ByteBufCodecs.BOOL, MarkAlertResolvedPayload::resolved,
                    MarkAlertResolvedPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(MarkAlertResolvedPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer sp)) return;
            if (!(sp.level() instanceof ServerLevel serverLevel)) return;

            WorkerEventLog log = WorkerEventLog.get(serverLevel);
            List<WorkerEventLog.AlertEntry> alerts = log.getAlerts();
            int idx = payload.alertIndex();
            if (idx >= 0 && idx < alerts.size()) {
                WorkerEventLog.AlertEntry old = alerts.get(idx);
                alerts.set(idx, new WorkerEventLog.AlertEntry(
                        old.gameTime(), old.workerName(), old.alertKey(), old.detail(),
                        old.workerUUID(), payload.resolved()));
                log.setDirty();
            }
        });
    }
}
