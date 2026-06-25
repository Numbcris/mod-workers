package com.cris.modworkers.network;

import com.cris.modworkers.ModWorkers;
import com.cris.modworkers.city.CityManager;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record UnlinkStoragePayload(BlockPos storagePos) implements CustomPacketPayload {

    public static final Type<UnlinkStoragePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ModWorkers.MODID, "unlink_storage"));

    public static final StreamCodec<FriendlyByteBuf, UnlinkStoragePayload> STREAM_CODEC =
            StreamCodec.of(
                    (buf, p) -> buf.writeBlockPos(p.storagePos()),
                    buf -> new UnlinkStoragePayload(buf.readBlockPos())
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(UnlinkStoragePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer sp)) return;
            if (!(sp.level() instanceof ServerLevel serverLevel)) return;
            CityManager.get(serverLevel).removeLinkedStorage(payload.storagePos());
        });
    }
}
