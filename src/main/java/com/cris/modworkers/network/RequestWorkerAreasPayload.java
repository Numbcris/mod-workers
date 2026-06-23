package com.cris.modworkers.network;

import com.cris.modworkers.ModWorkers;
import com.cris.modworkers.blockentity.CityHeartBlockEntity;
import com.cris.modworkers.entity.WorkerEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public record RequestWorkerAreasPayload(BlockPos heartPos) implements CustomPacketPayload {

    public static final Type<RequestWorkerAreasPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ModWorkers.MODID, "request_worker_areas"));

    public static final StreamCodec<FriendlyByteBuf, RequestWorkerAreasPayload> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, RequestWorkerAreasPayload::heartPos,
                    RequestWorkerAreasPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(RequestWorkerAreasPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer serverPlayer)) return;
            if (!(serverPlayer.level() instanceof ServerLevel serverLevel)) return;

            if (serverPlayer.distanceToSqr(
                    payload.heartPos().getX() + 0.5,
                    payload.heartPos().getY() + 0.5,
                    payload.heartPos().getZ() + 0.5) > 128) return;

            BlockEntity be = serverLevel.getBlockEntity(payload.heartPos());
            if (!(be instanceof CityHeartBlockEntity heart)) return;

            List<SyncWorkerAreasPayload.WorkerAreaEntry> entries = new ArrayList<>();
            for (UUID uuid : heart.getHiredWorkers()) {
                Entity entity = serverLevel.getEntity(uuid);
                if (entity instanceof WorkerEntity worker) {
                    String name = worker.getCustomName() != null ? worker.getCustomName().getString() : "Worker";
                    List<Long> cells = new ArrayList<>(worker.getWorkArea());
                    entries.add(new SyncWorkerAreasPayload.WorkerAreaEntry(
                            uuid, name, worker.getWorkerJob().ordinal(), worker.getAreaColorIndex(), cells));
                }
            }

            context.reply(new SyncWorkerAreasPayload(payload.heartPos(), entries));
        });
    }
}
