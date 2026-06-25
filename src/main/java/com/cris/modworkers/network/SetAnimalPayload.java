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

public record SetAnimalPayload(int workerId, String animalType) implements CustomPacketPayload {

    public static final Type<SetAnimalPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ModWorkers.MODID, "set_animal"));

    public static final StreamCodec<FriendlyByteBuf, SetAnimalPayload> STREAM_CODEC =
            StreamCodec.of(SetAnimalPayload::write, SetAnimalPayload::read);

    private static void write(FriendlyByteBuf buf, SetAnimalPayload payload) {
        buf.writeVarInt(payload.workerId());
        buf.writeUtf(payload.animalType());
    }

    private static SetAnimalPayload read(FriendlyByteBuf buf) {
        return new SetAnimalPayload(buf.readVarInt(), buf.readUtf());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(SetAnimalPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer serverPlayer)) return;
            if (!(serverPlayer.level() instanceof ServerLevel serverLevel)) return;

            Entity entity = serverLevel.getEntity(payload.workerId());
            if (!(entity instanceof WorkerEntity worker)) return;
            if (serverPlayer.distanceToSqr(worker) > 64) return;

            worker.setAnimalType(payload.animalType());
        });
    }
}
