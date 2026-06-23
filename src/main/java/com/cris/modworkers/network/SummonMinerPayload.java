package com.cris.modworkers.network;

import com.cris.modworkers.ModWorkers;
import com.cris.modworkers.blockentity.MiningBannerBlockEntity;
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
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record SummonMinerPayload(int entityId, BlockPos bannerPos) implements CustomPacketPayload {

    public static final Type<SummonMinerPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ModWorkers.MODID, "summon_miner"));

    public static final StreamCodec<FriendlyByteBuf, SummonMinerPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, SummonMinerPayload::entityId,
                    BlockPos.STREAM_CODEC, SummonMinerPayload::bannerPos,
                    SummonMinerPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(SummonMinerPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer serverPlayer)) return;
            if (!(serverPlayer.level() instanceof ServerLevel serverLevel)) return;

            Entity entity = serverLevel.getEntity(payload.entityId());
            if (!(entity instanceof WorkerEntity miner)) return;

            BlockEntity be = serverLevel.getBlockEntity(payload.bannerPos());
            if (!(be instanceof MiningBannerBlockEntity banner)) return;

            banner.setAssignedWorker(miner.getUUID());
            miner.setWorkTargetPos(payload.bannerPos());
            miner.stopResting();
            miner.moveTo(payload.bannerPos().getX() + 0.5, payload.bannerPos().getY(), payload.bannerPos().getZ() + 0.5);
        });
    }
}
