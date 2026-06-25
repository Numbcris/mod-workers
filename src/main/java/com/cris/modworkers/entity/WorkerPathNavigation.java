package com.cris.modworkers.entity;

import com.cris.modworkers.block.CorralGateBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

public class WorkerPathNavigation extends GroundPathNavigation {

    public WorkerPathNavigation(Mob mob, Level level) {
        super(mob, level);
    }

    @Override
    protected PathFinder createPathFinder(int maxVisitedNodes) {
        this.nodeEvaluator = new WorkerNodeEvaluator();
        this.nodeEvaluator.setCanPassDoors(true);
        return new PathFinder(this.nodeEvaluator, maxVisitedNodes);
    }

    private static class WorkerNodeEvaluator extends WalkNodeEvaluator {

        private boolean hasNearbyGate(PathfindingContext context, int x, int y, int z) {
            BlockPos.MutableBlockPos check = new BlockPos.MutableBlockPos();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        check.set(x + dx, y + dy, z + dz);
                        if (context.level().getBlockState(check).getBlock() instanceof CorralGateBlock) {
                            return true;
                        }
                    }
                }
            }
            return false;
        }

        @Override
        public PathType getPathTypeOfMob(PathfindingContext context, int x, int y, int z, Mob mob) {
            PathType result = super.getPathTypeOfMob(context, x, y, z, mob);

            if (result == PathType.FENCE && mob instanceof WorkerEntity) {
                if (hasNearbyGate(context, x, y, z)) {
                    return PathType.WALKABLE;
                }
            }

            return result;
        }
    }
}
