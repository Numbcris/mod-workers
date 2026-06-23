package com.cris.modworkers.network;

import com.cris.modworkers.ModWorkers;
import com.cris.modworkers.entity.WorkerEntity;
import com.cris.modworkers.worker.WorkerJob;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;

public record RequestMinersPayload(BlockPos bannerPos) implements CustomPacketPayload {

    public static final Type<RequestMinersPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ModWorkers.MODID, "request_miners"));

    public static final StreamCodec<FriendlyByteBuf, RequestMinersPayload> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, RequestMinersPayload::bannerPos,
                    RequestMinersPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(RequestMinersPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer serverPlayer)) return;
            if (!(serverPlayer.level() instanceof ServerLevel serverLevel)) return;

            List<WorkerEntity> miners = serverLevel.getEntitiesOfClass(WorkerEntity.class,
                    new AABB(payload.bannerPos()).inflate(512),
                    w -> w.getWorkerJob() == WorkerJob.MINER && w.getWorkTargetPos() == null);

            List<SyncMinersPayload.MinerEntry> entries = new ArrayList<>();
            for (WorkerEntity miner : miners) {
                String name = miner.getCustomName() != null ? miner.getCustomName().getString() : "Miner";
                entries.add(new SyncMinersPayload.MinerEntry(miner.getId(), name));
            }

            context.reply(new SyncMinersPayload(payload.bannerPos(), entries));
        });
    }
}
