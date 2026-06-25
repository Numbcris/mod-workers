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

import java.util.UUID;

public record SetGuardModePayload(int workerId, int mode, long targetMost, long targetLeast) implements CustomPacketPayload {

    public static final Type<SetGuardModePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ModWorkers.MODID, "set_guard_mode"));

    public static final StreamCodec<FriendlyByteBuf, SetGuardModePayload> STREAM_CODEC =
            StreamCodec.of(SetGuardModePayload::write, SetGuardModePayload::read);

    private static void write(FriendlyByteBuf buf, SetGuardModePayload payload) {
        buf.writeVarInt(payload.workerId());
        buf.writeVarInt(payload.mode());
        buf.writeLong(payload.targetMost());
        buf.writeLong(payload.targetLeast());
    }

    private static SetGuardModePayload read(FriendlyByteBuf buf) {
        return new SetGuardModePayload(buf.readVarInt(), buf.readVarInt(), buf.readLong(), buf.readLong());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(SetGuardModePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer serverPlayer)) return;
            if (!(serverPlayer.level() instanceof ServerLevel serverLevel)) return;
            Entity entity = serverLevel.getEntity(payload.workerId());
            if (!(entity instanceof WorkerEntity worker)) return;
            if (serverPlayer.distanceToSqr(worker) > 64) return;

            worker.setGuardMode(payload.mode());
            if (payload.mode() == 1 && (payload.targetMost() != 0 || payload.targetLeast() != 0)) {
                worker.setGuardTarget(new UUID(payload.targetMost(), payload.targetLeast()));
            } else {
                worker.setGuardTarget(null);
            }
        });
    }
}
