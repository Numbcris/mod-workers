package com.cris.modworkers.block;

import com.cris.modworkers.network.RotateDirectionPayload;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.Set;

public class CorralGateBlock extends Block {

    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final MapCodec<CorralGateBlock> CODEC = simpleCodec(CorralGateBlock::new);

    private static final VoxelShape Z_SHAPE = Block.box(0, 0, 6, 16, 16, 10);
    private static final VoxelShape X_SHAPE = Block.box(6, 0, 0, 10, 16, 16);
    private static final VoxelShape Z_COLLISION_TALL = Block.box(0, 0, 6, 16, 24, 10);
    private static final VoxelShape X_COLLISION_TALL = Block.box(6, 0, 0, 10, 24, 16);

    private static final Set<Long> recentlyTeleported = new HashSet<>();

    public CorralGateBlock(Properties props) {
        super(props);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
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
        return this.defaultBlockState().setValue(FACING, facing);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(FACING).getAxis() == Direction.Axis.Z ? Z_SHAPE : X_SHAPE;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (context instanceof net.minecraft.world.phys.shapes.EntityCollisionContext ecc && ecc.getEntity() != null) {
            if (!(ecc.getEntity() instanceof Animal)) {
                return Shapes.empty();
            }
        }
        return state.getValue(FACING).getAxis() == Direction.Axis.Z ? Z_COLLISION_TALL : X_COLLISION_TALL;
    }

    @Override
    protected boolean isPathfindable(BlockState state, net.minecraft.world.level.pathfinder.PathComputationType type) {
        return false;
    }

    @Override
    protected VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Shapes.empty();
    }

    @Override
    public @Nullable PathType getBlockPathType(BlockState state, BlockGetter level, BlockPos pos, @Nullable net.minecraft.world.entity.Mob mob) {
        if (mob instanceof com.cris.modworkers.entity.WorkerEntity) return PathType.OPEN;
        return null;
    }

    @Override
    public @Nullable PathType getAdjacentBlockPathType(BlockState state, BlockGetter level, BlockPos pos, @Nullable net.minecraft.world.entity.Mob mob, PathType originalType) {
        if (mob instanceof com.cris.modworkers.entity.WorkerEntity) return originalType;
        return null;
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (level.isClientSide) return;
        if (!(level instanceof ServerLevel serverLevel)) return;

        long entityId = entity.getId();
        if (recentlyTeleported.contains(entityId)) return;

        Direction facing = state.getValue(FACING);
        BlockPos entrance = pos.relative(facing.getOpposite());
        BlockPos exit = pos.relative(facing);

        double entityX = entity.getX();
        double entityZ = entity.getZ();
        double blockCenterX = pos.getX() + 0.5;
        double blockCenterZ = pos.getZ() + 0.5;

        boolean fromEntrance;
        if (facing.getAxis() == Direction.Axis.Z) {
            fromEntrance = (entityZ - blockCenterZ) * facing.getStepZ() < 0;
        } else {
            fromEntrance = (entityX - blockCenterX) * facing.getStepX() < 0;
        }

        if (entity instanceof Animal && !fromEntrance) {
            return;
        }

        BlockPos target = fromEntrance ? exit : entrance;
        recentlyTeleported.add(entityId);
        entity.teleportTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5);

        serverLevel.getServer().tell(new net.minecraft.server.TickTask(
                serverLevel.getServer().getTickCount() + 10,
                () -> recentlyTeleported.remove(entityId)));
    }
}
