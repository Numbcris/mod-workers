package com.cris.modworkers.worker.ai;

import com.cris.modworkers.entity.WorkerEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.EnumSet;

public class RestAtBaseGoal extends Goal {

    private final WorkerEntity worker;
    private int recheckCooldown;

    public RestAtBaseGoal(WorkerEntity worker) {
        this.worker = worker;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        if (worker.getHomeHeartPos() == null) return false;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void start() {
        recheckCooldown = 0;
    }

    @Override
    public void stop() {
    }

    @Override
    public void tick() {
        if (!(worker.level() instanceof ServerLevel serverLevel)) return;

        if (worker.isResting()) return;

        if (recheckCooldown > 0) {
            recheckCooldown--;
            return;
        }

        BlockPos restPos = worker.getRestPosition();
        int standY = serverLevel.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                restPos.getX(), restPos.getZ());

        double dist = worker.distanceToSqr(restPos.getX() + 0.5, standY, restPos.getZ() + 0.5);

        if (dist > 4.0) {
            worker.getNavigation().moveTo(
                    restPos.getX() + 0.5, standY, restPos.getZ() + 0.5, 1.0);
            recheckCooldown = 20;
        } else {
            worker.startResting();
        }
    }
}
