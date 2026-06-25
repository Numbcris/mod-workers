package com.cris.modworkers.block;

import com.mojang.serialization.MapCodec;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import org.slf4j.Logger;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.core.Direction;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.entity.animal.Animal;

import javax.annotation.Nullable;

public class CorralGateBlock extends Block {

    private static final Logger LOGGER = LogUtils.getLogger();
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final MapCodec<CorralGateBlock> CODEC = simpleCodec(CorralGateBlock::new);
    private static final VoxelShape FENCE_SHAPE = Block.box(0, 0, 0, 16, 24, 16);

    public CorralGateBlock(Properties props) {
        super(props);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection());
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Shapes.block();
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (context instanceof EntityCollisionContext ecc && ecc.getEntity() != null) {
            if (!(ecc.getEntity() instanceof Animal)) {
                return Shapes.empty();
            }
        }
        return FENCE_SHAPE;
    }

    private static int logTimer = 0;

    @Override
    public @Nullable PathType getBlockPathType(BlockState state, BlockGetter level, BlockPos pos, @Nullable net.minecraft.world.entity.Mob mob) {
        if (mob instanceof com.cris.modworkers.entity.WorkerEntity) {
            return PathType.OPEN;
        }
        if (mob != null && logTimer++ % 200 == 0) {
            LOGGER.info("[CorralGate] getBlockPathType called for mob={}, returning BLOCKED", mob.getType().getDescriptionId());
        }
        return PathType.BLOCKED;
    }

    @Override
    public @Nullable PathType getAdjacentBlockPathType(BlockState state, BlockGetter level, BlockPos pos, @Nullable net.minecraft.world.entity.Mob mob, PathType originalType) {
        if (mob instanceof com.cris.modworkers.entity.WorkerEntity) {
            return originalType;
        }
        return PathType.BLOCKED;
    }
}
