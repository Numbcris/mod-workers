package com.cris.modworkers.network;

import com.cris.modworkers.ModWorkers;
import com.cris.modworkers.entity.WorkerEntity;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

public record SetAreaColorPayload(long workerUUIDMost, long workerUUIDLeast,
                                  int colorIndex) implements CustomPacketPayload {

    public static final Type<SetAreaColorPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ModWorkers.MODID, "set_area_color"));

    public static final StreamCodec<FriendlyByteBuf, SetAreaColorPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_LONG, SetAreaColorPayload::workerUUIDMost,
                    ByteBufCodecs.VAR_LONG, SetAreaColorPayload::workerUUIDLeast,
                    ByteBufCodecs.VAR_INT, SetAreaColorPayload::colorIndex,
                    SetAreaColorPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(SetAreaColorPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer serverPlayer)) return;
            if (!(serverPlayer.level() instanceof ServerLevel serverLevel)) return;

            UUID workerUUID = new UUID(payload.workerUUIDMost(), payload.workerUUIDLeast());
            Entity entity = serverLevel.getEntity(workerUUID);
            if (!(entity instanceof WorkerEntity worker)) return;

            if (worker.getHomeHeartPos() == null) return;
            if (serverPlayer.distanceToSqr(
                    worker.getHomeHeartPos().getX() + 0.5,
                    worker.getHomeHeartPos().getY() + 0.5,
                    worker.getHomeHeartPos().getZ() + 0.5) > 128) return;

            worker.setAreaColorIndex(payload.colorIndex());
        });
    }
}
