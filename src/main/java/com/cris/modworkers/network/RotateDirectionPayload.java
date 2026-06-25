package com.cris.modworkers.network;

import com.cris.modworkers.ModWorkers;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public record RotateDirectionPayload(int directionIndex) implements CustomPacketPayload {

    public static final Type<RotateDirectionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ModWorkers.MODID, "rotate_direction"));

    public static final StreamCodec<FriendlyByteBuf, RotateDirectionPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.INT, RotateDirectionPayload::directionIndex,
                    RotateDirectionPayload::new
            );

    private static final Map<UUID, Integer> playerDirections = new ConcurrentHashMap<>();

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(RotateDirectionPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            playerDirections.put(player.getUUID(), payload.directionIndex());
        });
    }

    public static int getDirection(ServerPlayer player) {
        return playerDirections.getOrDefault(player.getUUID(), -1);
    }

    public static void removePlayer(UUID uuid) {
        playerDirections.remove(uuid);
    }
}
