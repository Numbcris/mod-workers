package com.cris.modworkers.network;

import com.cris.modworkers.ModWorkers;
import com.cris.modworkers.city.CityManager;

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

public record TeleportToWorkerPayload(String workerUUID) implements CustomPacketPayload {

    public static final Type<TeleportToWorkerPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ModWorkers.MODID, "teleport_to_worker"));

    public static final StreamCodec<FriendlyByteBuf, TeleportToWorkerPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8, TeleportToWorkerPayload::workerUUID,
                    TeleportToWorkerPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(TeleportToWorkerPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer sp)) return;
            if (!(sp.level() instanceof ServerLevel serverLevel)) return;
            if (payload.workerUUID().isEmpty()) return;
            try {
                UUID uuid = UUID.fromString(payload.workerUUID());
                Entity entity = serverLevel.getEntity(uuid);
                if (entity != null) {
                    // Store position so OpenWorkerMenuPayload can load the chunk later
                    CityManager.get(serverLevel).updateWorkerPos(uuid, entity.blockPosition());
                    sp.connection.teleport(entity.getX(), entity.getY(), entity.getZ(),
                            sp.getYRot(), sp.getXRot());
                }
            } catch (IllegalArgumentException ignored) {}
        });
    }
}
