package com.cris.modworkers.block;

import com.cris.modworkers.blockentity.FishingBannerBlockEntity;
import com.cris.modworkers.entity.WorkerEntity;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

import javax.annotation.Nullable;
import java.util.UUID;

public class FishingBannerBlock extends BaseEntityBlock {

    public static final MapCodec<FishingBannerBlock> CODEC = simpleCodec(FishingBannerBlock::new);

    public FishingBannerBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FishingBannerBlockEntity(pos, state);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    public static boolean hasAdjacentWater(BlockGetter level, BlockPos pos) {
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            if (level.getFluidState(pos.relative(dir)).is(Fluids.WATER) ||
                    level.getFluidState(pos.relative(dir)).is(Fluids.FLOWING_WATER)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean canSurvive(BlockState state, net.minecraft.world.level.LevelReader level, BlockPos pos) {
        return hasAdjacentWater(level, pos);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel serverLevel) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof FishingBannerBlockEntity banner && banner.getAssignedWorker() != null) {
                Entity entity = serverLevel.getEntity(banner.getAssignedWorker());
                if (entity instanceof WorkerEntity worker) {
                    worker.setWorkTargetPos(null);
                }
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
