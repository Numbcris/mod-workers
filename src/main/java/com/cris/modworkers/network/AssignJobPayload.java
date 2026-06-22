package com.cris.modworkers.network;

import com.cris.modworkers.ModWorkers;
import com.cris.modworkers.blockentity.FishingBannerBlockEntity;
import com.cris.modworkers.entity.WorkerEntity;
import com.cris.modworkers.worker.WorkerJob;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record AssignJobPayload(int entityId, int jobOrdinal) implements CustomPacketPayload {

    public static final Type<AssignJobPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ModWorkers.MODID, "assign_job"));

    public static final StreamCodec<FriendlyByteBuf, AssignJobPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, AssignJobPayload::entityId,
                    ByteBufCodecs.VAR_INT, AssignJobPayload::jobOrdinal,
                    AssignJobPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(AssignJobPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer serverPlayer)) return;

            Entity entity = serverPlayer.level().getEntity(payload.entityId());
            if (!(entity instanceof WorkerEntity worker)) return;

            if (serverPlayer.distanceToSqr(worker) > 64) return;

            WorkerJob job = WorkerJob.fromOrdinal(payload.jobOrdinal());

            // Clear old banner assignment if changing from fisher
            if (worker.getWorkerJob() == WorkerJob.FISHER && worker.getWorkTargetPos() != null) {
                BlockPos oldBanner = worker.getWorkTargetPos();
                BlockEntity be = serverPlayer.level().getBlockEntity(oldBanner);
                if (be instanceof FishingBannerBlockEntity banner) {
                    if (worker.getUUID().equals(banner.getAssignedWorker())) {
                        banner.setAssignedWorker(null);
                    }
                }
                worker.setWorkTargetPos(null);
            }

            worker.setWorkerJob(job);
        });
    }
}
