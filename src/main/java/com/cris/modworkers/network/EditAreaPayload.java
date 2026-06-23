package com.cris.modworkers.network;

import com.cris.modworkers.ModWorkers;
import com.cris.modworkers.blockentity.CityHeartBlockEntity;
import com.cris.modworkers.entity.WorkerEntity;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public record EditAreaPayload(long workerUUIDMost, long workerUUIDLeast,
                              boolean paint, List<Long> cells) implements CustomPacketPayload {

    public static final Type<EditAreaPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ModWorkers.MODID, "edit_area"));

    public static final StreamCodec<FriendlyByteBuf, EditAreaPayload> STREAM_CODEC =
            StreamCodec.of(EditAreaPayload::write, EditAreaPayload::read);

    private static void write(FriendlyByteBuf buf, EditAreaPayload payload) {
        buf.writeLong(payload.workerUUIDMost());
        buf.writeLong(payload.workerUUIDLeast());
        buf.writeBoolean(payload.paint());
        buf.writeVarInt(payload.cells().size());
        for (long cell : payload.cells()) {
            buf.writeLong(cell);
        }
    }

    private static EditAreaPayload read(FriendlyByteBuf buf) {
        long most = buf.readLong();
        long least = buf.readLong();
        boolean paint = buf.readBoolean();
        int count = buf.readVarInt();
        List<Long> cells = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            cells.add(buf.readLong());
        }
        return new EditAreaPayload(most, least, paint, cells);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(EditAreaPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer serverPlayer)) return;
            if (!(serverPlayer.level() instanceof ServerLevel serverLevel)) return;

            UUID workerUUID = new UUID(payload.workerUUIDMost(), payload.workerUUIDLeast());
            Entity entity = serverLevel.getEntity(workerUUID);
            if (!(entity instanceof WorkerEntity worker)) return;

            // Validate worker belongs to a City Heart within range
            if (worker.getHomeHeartPos() == null) return;
            if (serverPlayer.distanceToSqr(
                    worker.getHomeHeartPos().getX() + 0.5,
                    worker.getHomeHeartPos().getY() + 0.5,
                    worker.getHomeHeartPos().getZ() + 0.5) > 128) return;

            var be = serverLevel.getBlockEntity(worker.getHomeHeartPos());
            if (!(be instanceof CityHeartBlockEntity heart)) return;

            // Collect same-profession workers for overlap removal
            java.util.List<WorkerEntity> sameJobWorkers = new java.util.ArrayList<>();
            if (payload.paint()) {
                for (java.util.UUID uid : heart.getHiredWorkers()) {
                    if (uid.equals(workerUUID)) continue;
                    Entity other = serverLevel.getEntity(uid);
                    if (other instanceof WorkerEntity otherWorker
                            && otherWorker.getWorkerJob() == worker.getWorkerJob()) {
                        sameJobWorkers.add(otherWorker);
                    }
                }
            }

            for (long cell : payload.cells()) {
                int cx = WorkerEntity.decodeColumnX(cell);
                int cz = WorkerEntity.decodeColumnZ(cell);

                // Validate within heart chunk range
                if (!heart.isBlockInRange(cx, cz)) continue;

                if (payload.paint()) {
                    worker.addAreaCell(cell);
                    // Remove from same-profession workers (no overlap same job)
                    for (WorkerEntity other : sameJobWorkers) {
                        other.removeAreaCell(cell);
                    }
                } else {
                    worker.removeAreaCell(cell);
                }
            }
        });
    }
}
