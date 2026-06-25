package com.cris.modworkers.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.entity.animal.Animal;

import javax.annotation.Nullable;

public class CorralGateBlock extends Block {

    public static final MapCodec<CorralGateBlock> CODEC = simpleCodec(CorralGateBlock::new);
    private static final VoxelShape FENCE_SHAPE = Block.box(0, 0, 0, 16, 24, 16);

    public CorralGateBlock(Properties props) {
        super(props);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (context instanceof EntityCollisionContext ecc) {
            var entity = ecc.getEntity();
            if (entity != null && entity instanceof Animal) {
                return FENCE_SHAPE;
            }
        }
        return Shapes.empty();
    }

    @Override
    public @Nullable PathType getBlockPathType(BlockState state, BlockGetter level, BlockPos pos, @Nullable net.minecraft.world.entity.Mob mob) {
        if (mob instanceof com.cris.modworkers.entity.WorkerEntity) {
            return PathType.OPEN;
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
