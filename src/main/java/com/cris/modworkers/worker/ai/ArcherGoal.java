package com.cris.modworkers.worker.ai;

import com.cris.modworkers.entity.WorkerEntity;
import com.cris.modworkers.worker.WorkerJob;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.EnumSet;
import java.util.List;

public class ArcherGoal extends Goal {

    private final WorkerEntity worker;
    private int scanCooldown;
    private int shootCooldown;
    private int patrolCooldown;
    @Nullable private LivingEntity attackTarget;

    public ArcherGoal(WorkerEntity worker) {
        this.worker = worker;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return worker.getWorkerJob() == WorkerJob.ARCHER && findBow() != null;
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void tick() {
        if (!(worker.level() instanceof ServerLevel level)) return;

        scanCooldown--;
        shootCooldown--;
        patrolCooldown--;

        if (attackTarget != null && (!attackTarget.isAlive() || attackTarget.isRemoved())) {
            attackTarget = null;
        }

        if (worker.getLastHurtByMob() != null && worker.getLastHurtByMob().isAlive()) {
            attackTarget = worker.getLastHurtByMob();
        }

        if (worker.getGuardMode() == 1) {
            tickBodyguard(level);
        } else {
            tickPatrol(level);
        }
    }

    private void tickPatrol(ServerLevel level) {
        if (attackTarget == null && scanCooldown <= 0) {
            scanCooldown = 40;
            List<Monster> hostiles = findHostilesInRange(level);
            if (!hostiles.isEmpty()) {
                attackTarget = hostiles.getFirst();
            }
        }

        if (attackTarget != null) {
            engageRanged(level);
        } else if (patrolCooldown <= 0) {
            patrolCooldown = 100;
            patrolArea();
        }
    }

    private void tickBodyguard(ServerLevel level) {
        Entity guarded = resolveGuardTarget(level);
        if (guarded == null) return;

        if (guarded instanceof LivingEntity living && living.getLastHurtByMob() != null
                && living.getLastHurtByMob().isAlive()) {
            attackTarget = living.getLastHurtByMob();
        }

        if (attackTarget != null) {
            engageRanged(level);
        } else {
            double dist = worker.distanceToSqr(guarded);
            if (dist > 16.0) {
                worker.getNavigation().moveTo(guarded, 1.0);
            } else if (dist > 9.0 && !worker.getNavigation().isInProgress()) {
                worker.getNavigation().moveTo(guarded, 0.8);
            }
        }
    }

    private void engageRanged(ServerLevel level) {
        if (attackTarget == null) return;
        double dist = worker.distanceToSqr(attackTarget);

        worker.getLookControl().setLookAt(attackTarget);

        if (dist < 9.0) {
            Vec3 away = worker.position().subtract(attackTarget.position()).normalize();
            worker.getNavigation().moveTo(
                    worker.getX() + away.x * 5, worker.getY(), worker.getZ() + away.z * 5, 1.0);
            return;
        }

        if (dist > 225.0) {
            worker.getNavigation().moveTo(attackTarget, 1.0);
            return;
        }

        worker.getNavigation().stop();

        if (shootCooldown > 0) return;
        if (!worker.hasLineOfSight(attackTarget)) return;
        if (!hasArrows()) return;

        shootCooldown = 30;

        Arrow arrow = new Arrow(level, worker, new ItemStack(Items.ARROW), null);
        double dx = attackTarget.getX() - worker.getX();
        double dy = attackTarget.getEyeY() - arrow.getY();
        double dz = attackTarget.getZ() - worker.getZ();
        double horizontalDist = Math.sqrt(dx * dx + dz * dz);
        arrow.shoot(dx, dy + horizontalDist * 0.2, dz, 1.6f, 2.0f);
        arrow.setBaseDamage(2.5);
        level.addFreshEntity(arrow);

        consumeArrow();

        ItemStack bow = findBow();
        if (bow != null) {
            bow.hurtAndBreak(1, worker, net.minecraft.world.entity.EquipmentSlot.MAINHAND);
            if (bow.isEmpty()) {
                worker.getInventory().setStackInSlot(WorkerEntity.TOOL_SLOT, ItemStack.EMPTY);
                worker.logAlert("tool_broke", "bow");
            }
        }

        if (!attackTarget.isAlive()) {
            attackTarget = null;
        }
    }

    private List<Monster> findHostilesInRange(ServerLevel level) {
        AABB searchBox;
        if (worker.hasWorkArea()) {
            int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
            int maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
            for (long cell : worker.getWorkArea()) {
                int x = WorkerEntity.decodeColumnX(cell);
                int z = WorkerEntity.decodeColumnZ(cell);
                if (x < minX) minX = x;
                if (x > maxX) maxX = x;
                if (z < minZ) minZ = z;
                if (z > maxZ) maxZ = z;
            }
            searchBox = new AABB(minX, worker.getY() - 10, minZ, maxX + 1, worker.getY() + 10, maxZ + 1);
        } else {
            searchBox = worker.getBoundingBox().inflate(20, 10, 20);
        }
        return level.getEntitiesOfClass(Monster.class, searchBox, m -> m.isAlive() && !m.isRemoved());
    }

    @Nullable
    private Entity resolveGuardTarget(ServerLevel level) {
        java.util.UUID targetId = worker.getGuardTarget();
        if (targetId == null) return null;
        return level.getEntity(targetId);
    }

    private void patrolArea() {
        if (worker.hasWorkArea()) {
            var cells = worker.getWorkArea().toArray(new Long[0]);
            if (cells.length > 0) {
                long cell = cells[worker.getRandom().nextInt(cells.length)];
                int x = WorkerEntity.decodeColumnX(cell);
                int z = WorkerEntity.decodeColumnZ(cell);
                worker.getNavigation().moveTo(x + 0.5, worker.getY(), z + 0.5, 0.8);
            }
        } else if (worker.getHomeHeartPos() != null) {
            net.minecraft.core.BlockPos home = worker.getHomeHeartPos();
            int rx = home.getX() + worker.getRandom().nextIntBetweenInclusive(-8, 8);
            int rz = home.getZ() + worker.getRandom().nextIntBetweenInclusive(-8, 8);
            worker.getNavigation().moveTo(rx + 0.5, worker.getY(), rz + 0.5, 0.8);
        }
    }

    @Nullable
    private ItemStack findBow() {
        ItemStack tool = worker.getInventory().getStackInSlot(WorkerEntity.TOOL_SLOT);
        return tool.getItem() instanceof BowItem ? tool : null;
    }

    private boolean hasArrows() {
        for (int i = 1; i < WorkerEntity.INVENTORY_SIZE; i++) {
            if (worker.getInventory().getStackInSlot(i).is(Items.ARROW)) return true;
        }
        return false;
    }

    private void consumeArrow() {
        for (int i = 1; i < WorkerEntity.INVENTORY_SIZE; i++) {
            ItemStack stack = worker.getInventory().getStackInSlot(i);
            if (stack.is(Items.ARROW)) {
                stack.shrink(1);
                return;
            }
        }
    }
}
