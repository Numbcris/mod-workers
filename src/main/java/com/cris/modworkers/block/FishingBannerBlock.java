package com.cris.modworkers.block;

import com.cris.modworkers.blockentity.FishingBannerBlockEntity;
import com.cris.modworkers.entity.WorkerEntity;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.material.Fluids;

import javax.annotation.Nullable;

public class FishingBannerBlock extends BaseEntityBlock {

    public static final MapCodec<FishingBannerBlock> CODEC = simpleCodec(FishingBannerBlock::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;

    public FishingBannerBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        // Face toward the nearest water, or face where the player is looking
        BlockPos pos = context.getClickedPos();
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            if (context.getLevel().getFluidState(pos.relative(dir)).is(Fluids.WATER) ||
                    context.getLevel().getFluidState(pos.relative(dir)).is(Fluids.FLOWING_WATER)) {
                return this.defaultBlockState().setValue(FACING, dir);
            }
        }
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection());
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
                    worker.stopRiding();
                }
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
