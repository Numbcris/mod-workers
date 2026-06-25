package com.cris.modworkers.block;

import com.cris.modworkers.network.RotateDirectionPayload;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.WoodType;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

public class CorralGateBlock extends FenceGateBlock {

    public static final MapCodec<CorralGateBlock> CODEC = simpleCodec(p -> new CorralGateBlock(WoodType.OAK, p));

    private static final VoxelShape Z_VISUAL = Block.box(0, 0, 7, 16, 16, 9);
    private static final VoxelShape X_VISUAL = Block.box(7, 0, 0, 9, 16, 16);
    private static final VoxelShape FENCE_COLLISION = Block.box(0, 0, 0, 16, 24, 16);

    public CorralGateBlock(WoodType type, Properties props) {
        super(type, props);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(FACING, net.minecraft.core.Direction.NORTH)
                .setValue(OPEN, true)
                .setValue(POWERED, false)
                .setValue(IN_WALL, false));
    }

    @SuppressWarnings("unchecked")
    @Override
    public MapCodec<FenceGateBlock> codec() {
        return (MapCodec<FenceGateBlock>) (MapCodec<?>) CODEC;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(FACING).getAxis() == Direction.Axis.Z ? Z_VISUAL : X_VISUAL;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (!(context instanceof EntityCollisionContext ecc) || ecc.getEntity() == null) {
            return Shapes.empty();
        }
        if (!(ecc.getEntity() instanceof Animal)) {
            return Shapes.empty();
        }
        Direction facing = state.getValue(FACING);
        double entityPos = facing.getAxis() == Direction.Axis.Z
                ? ecc.getEntity().getZ() - (pos.getZ() + 0.5)
                : ecc.getEntity().getX() - (pos.getX() + 0.5);
        double facingSign = facing.getAxis() == Direction.Axis.Z
                ? facing.getStepZ()
                : facing.getStepX();
        double rel = entityPos * facingSign;
        if (rel < 0) {
            return Shapes.empty();
        }
        return FENCE_COLLISION;
    }

    @Override
    protected VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Shapes.empty();
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        return InteractionResult.PASS;
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock, BlockPos neighborPos, boolean movedByPiston) {
    }

    private static final Direction[] DIRECTIONS = {
            Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST
    };

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = context.getHorizontalDirection();
        if (context.getPlayer() instanceof ServerPlayer sp) {
            int idx = RotateDirectionPayload.getDirection(sp);
            if (idx >= 0 && idx < DIRECTIONS.length) {
                facing = DIRECTIONS[idx];
            }
        }
        return this.defaultBlockState().setValue(FACING, facing).setValue(OPEN, true);
    }

    @Override
    protected boolean isPathfindable(BlockState state, net.minecraft.world.level.pathfinder.PathComputationType type) {
        return true;
    }

    @Override
    public @Nullable PathType getBlockPathType(BlockState state, BlockGetter level, BlockPos pos, @Nullable net.minecraft.world.entity.Mob mob) {
        if (mob instanceof com.cris.modworkers.entity.WorkerEntity) {
            return PathType.OPEN;
        }
        if (mob != null) {
            return PathType.BLOCKED;
        }
        return null;
    }

    @Override
    public @Nullable PathType getAdjacentBlockPathType(BlockState state, BlockGetter level, BlockPos pos, @Nullable net.minecraft.world.entity.Mob mob, PathType originalType) {
        if (mob instanceof com.cris.modworkers.entity.WorkerEntity) {
            return originalType;
        }
        if (mob != null) {
            return PathType.BLOCKED;
        }
        return null;
    }
}
