package com.cris.modworkers.network;

import com.cris.modworkers.ModWorkers;
import com.cris.modworkers.blockentity.CityHeartBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record ToggleChunkLoadPayload(BlockPos heartPos, int chunkX, int chunkZ) implements CustomPacketPayload {

    public static final Type<ToggleChunkLoadPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ModWorkers.MODID, "toggle_chunk_load"));

    public static final StreamCodec<FriendlyByteBuf, ToggleChunkLoadPayload> STREAM_CODEC =
            StreamCodec.of(ToggleChunkLoadPayload::write, ToggleChunkLoadPayload::read);

    private static void write(FriendlyByteBuf buf, ToggleChunkLoadPayload payload) {
        buf.writeBlockPos(payload.heartPos());
        buf.writeVarInt(payload.chunkX());
        buf.writeVarInt(payload.chunkZ());
    }

    private static ToggleChunkLoadPayload read(FriendlyByteBuf buf) {
        return new ToggleChunkLoadPayload(buf.readBlockPos(), buf.readVarInt(), buf.readVarInt());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ToggleChunkLoadPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            if (!(player.level() instanceof ServerLevel level)) return;
            if (player.distanceToSqr(payload.heartPos().getX(), payload.heartPos().getY(), payload.heartPos().getZ()) > 256) return;

            if (level.getBlockEntity(payload.heartPos()) instanceof CityHeartBlockEntity heart) {
                heart.toggleChunk(level, payload.chunkX(), payload.chunkZ());
            }
        });
    }
}
