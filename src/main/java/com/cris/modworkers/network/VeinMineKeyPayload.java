package com.cris.modworkers.network;

import com.cris.modworkers.ModWorkers;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public record VeinMineKeyPayload(boolean held) implements CustomPacketPayload {

    public static final Type<VeinMineKeyPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ModWorkers.MODID, "vein_mine_key"));

    public static final StreamCodec<FriendlyByteBuf, VeinMineKeyPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.BOOL, VeinMineKeyPayload::held,
                    VeinMineKeyPayload::new
            );

    private static final Set<UUID> holdingPlayers = new HashSet<>();

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(VeinMineKeyPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            if (payload.held()) {
                holdingPlayers.add(player.getUUID());
            } else {
                holdingPlayers.remove(player.getUUID());
            }
        });
    }

    public static boolean isHolding(ServerPlayer player) {
        return holdingPlayers.contains(player.getUUID());
    }

    public static void removePlayer(UUID uuid) {
        holdingPlayers.remove(uuid);
    }
}
