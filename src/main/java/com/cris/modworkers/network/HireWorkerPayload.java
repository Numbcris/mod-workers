package com.cris.modworkers.network;

import com.cris.modworkers.ModWorkers;
import com.cris.modworkers.blockentity.CityHeartBlockEntity;
import com.cris.modworkers.worker.WorkerJob;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record HireWorkerPayload(BlockPos heartPos, String workerName, int jobOrdinal) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<HireWorkerPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(ModWorkers.MODID, "hire_worker"));

    public static final StreamCodec<FriendlyByteBuf, HireWorkerPayload> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, HireWorkerPayload::heartPos,
                    ByteBufCodecs.STRING_UTF8, HireWorkerPayload::workerName,
                    ByteBufCodecs.VAR_INT, HireWorkerPayload::jobOrdinal,
                    HireWorkerPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(HireWorkerPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer serverPlayer)) return;

            BlockEntity be = serverPlayer.level().getBlockEntity(payload.heartPos());
            if (!(be instanceof CityHeartBlockEntity cityHeart)) return;

            // Validate player is close enough
            if (serverPlayer.distanceToSqr(payload.heartPos().getX() + 0.5,
                    payload.heartPos().getY() + 0.5,
                    payload.heartPos().getZ() + 0.5) > 64) return;

            String name = payload.workerName().trim();
            if (name.isEmpty() || name.length() > 32) return;

            WorkerJob job = WorkerJob.fromOrdinal(payload.jobOrdinal());
            cityHeart.hireWorker(name, job, serverPlayer);
        });
    }
}
