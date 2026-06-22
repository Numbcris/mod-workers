package com.cris.modworkers.network;

import com.cris.modworkers.ModWorkers;
import com.cris.modworkers.entity.WorkerEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

public record AssignStoragePayload(long workerUUIDMost, long workerUUIDLeast,
                                   BlockPos storagePos, int mode) implements CustomPacketPayload {

    public static final int MODE_INPUT = 0;
    public static final int MODE_OUTPUT = 1;
    public static final int MODE_BOTH = 2;
    public static final int MODE_CLEAR = 3;

    public static final Type<AssignStoragePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ModWorkers.MODID, "assign_storage"));

    public static final StreamCodec<FriendlyByteBuf, AssignStoragePayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_LONG, AssignStoragePayload::workerUUIDMost,
                    ByteBufCodecs.VAR_LONG, AssignStoragePayload::workerUUIDLeast,
                    BlockPos.STREAM_CODEC, AssignStoragePayload::storagePos,
                    ByteBufCodecs.VAR_INT, AssignStoragePayload::mode,
                    AssignStoragePayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(AssignStoragePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer serverPlayer)) return;
            if (!(serverPlayer.level() instanceof ServerLevel serverLevel)) return;

            UUID workerUUID = new UUID(payload.workerUUIDMost(), payload.workerUUIDLeast());
            Entity entity = serverLevel.getEntity(workerUUID);
            if (!(entity instanceof WorkerEntity worker)) return;

            if (serverPlayer.distanceToSqr(
                    payload.storagePos().getX() + 0.5,
                    payload.storagePos().getY() + 0.5,
                    payload.storagePos().getZ() + 0.5) > 64) return;

            // Verify the block has item handler capability
            if (serverLevel.getCapability(Capabilities.ItemHandler.BLOCK, payload.storagePos(), null) == null) return;

            switch (payload.mode()) {
                case MODE_INPUT -> worker.setInputStoragePos(payload.storagePos());
                case MODE_OUTPUT -> worker.setOutputStoragePos(payload.storagePos());
                case MODE_BOTH -> {
                    worker.setInputStoragePos(payload.storagePos());
                    worker.setOutputStoragePos(payload.storagePos());
                }
                case MODE_CLEAR -> {
                    worker.setInputStoragePos(null);
                    worker.setOutputStoragePos(null);
                }
            }
        });
    }
}
