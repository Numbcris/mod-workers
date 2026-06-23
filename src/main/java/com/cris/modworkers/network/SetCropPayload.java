package com.cris.modworkers.network;

import com.cris.modworkers.ModWorkers;
import com.cris.modworkers.entity.WorkerEntity;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record SetCropPayload(int workerId, String cropItem) implements CustomPacketPayload {

    public static final Type<SetCropPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ModWorkers.MODID, "set_crop"));

    public static final StreamCodec<FriendlyByteBuf, SetCropPayload> STREAM_CODEC =
            StreamCodec.of(SetCropPayload::write, SetCropPayload::read);

    private static void write(FriendlyByteBuf buf, SetCropPayload payload) {
        buf.writeVarInt(payload.workerId());
        buf.writeUtf(payload.cropItem());
    }

    private static SetCropPayload read(FriendlyByteBuf buf) {
        return new SetCropPayload(buf.readVarInt(), buf.readUtf());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(SetCropPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer serverPlayer)) return;
            if (!(serverPlayer.level() instanceof ServerLevel serverLevel)) return;

            Entity entity = serverLevel.getEntity(payload.workerId());
            if (!(entity instanceof WorkerEntity worker)) return;
            if (serverPlayer.distanceToSqr(worker) > 64) return;

            worker.setCropItem(payload.cropItem());
        });
    }
}
