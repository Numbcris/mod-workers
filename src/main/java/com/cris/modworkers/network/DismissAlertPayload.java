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

public record DismissAlertPayload(int alertIndex) implements CustomPacketPayload {

    public static final Type<DismissAlertPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ModWorkers.MODID, "dismiss_alert"));

    public static final StreamCodec<FriendlyByteBuf, DismissAlertPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, DismissAlertPayload::alertIndex,
                    DismissAlertPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(DismissAlertPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer serverPlayer)) return;
            if (!(serverPlayer.level() instanceof ServerLevel serverLevel)) return;

            WorkerEventLog log = WorkerEventLog.get(serverLevel);
            int idx = payload.alertIndex();
            if (idx >= 0 && idx < log.getAlerts().size()) {
                log.getAlerts().remove(idx);
                log.setDirty();
            }
        });
    }
}
