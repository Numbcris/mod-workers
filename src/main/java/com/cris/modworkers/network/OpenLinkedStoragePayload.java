package com.cris.modworkers.network;

import com.cris.modworkers.ModWorkers;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record OpenLinkedStoragePayload(BlockPos storagePos) implements CustomPacketPayload {

    public static final Type<OpenLinkedStoragePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ModWorkers.MODID, "open_linked_storage"));

    public static final StreamCodec<FriendlyByteBuf, OpenLinkedStoragePayload> STREAM_CODEC =
            StreamCodec.of(
                    (buf, p) -> buf.writeBlockPos(p.storagePos()),
                    buf -> new OpenLinkedStoragePayload(buf.readBlockPos())
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(OpenLinkedStoragePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer sp)) return;
            if (!(sp.level() instanceof ServerLevel serverLevel)) return;
            BlockEntity be = serverLevel.getBlockEntity(payload.storagePos());
            if (be instanceof MenuProvider mp) {
                sp.openMenu(mp);
            }
        });
    }
}
