package com.cris.modworkers.worker.ai;

import com.cris.modworkers.entity.WorkerEntity;
import com.cris.modworkers.worker.WorkerJob;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;
import java.util.EnumSet;
import java.util.List;

public class WarriorGoal extends Goal {

    private final WorkerEntity worker;
    private int scanCooldown;
    private int attackCooldown;
    private int patrolCooldown;
    @Nullable private LivingEntity attackTarget;

    public WarriorGoal(WorkerEntity worker) {
        this.worker = worker;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return worker.getWorkerJob() == WorkerJob.WARRIOR && findSword() != null;
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void tick() {
        if (!(worker.level() instanceof ServerLevel level)) return;

        scanCooldown--;
        attackCooldown--;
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
            engageMelee(level);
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
            engageMelee(level);
        } else {
            double dist = worker.distanceToSqr(guarded);
            if (dist > 16.0) {
                worker.getNavigation().moveTo(guarded, 1.0);
            } else if (dist > 9.0 && !worker.getNavigation().isInProgress()) {
                worker.getNavigation().moveTo(guarded, 0.8);
            }
        }
    }

    private void engageMelee(ServerLevel level) {
        if (attackTarget == null) return;
        double dist = worker.distanceToSqr(attackTarget);

        if (dist > 4.0) {
            if (!worker.getNavigation().isInProgress()) {
                worker.getNavigation().moveTo(attackTarget, 1.2);
            }
            return;
        }

        worker.getNavigation().stop();
        worker.getLookControl().setLookAt(attackTarget);

        if (attackCooldown > 0) return;
        attackCooldown = 15;

        ItemStack sword = findSword();
        if (sword == null) return;

        float damage = (float) worker.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
        if (sword.getItem() instanceof SwordItem swordItem) {
            damage += swordItem.getDamage(sword);
        }

        worker.swing(InteractionHand.MAIN_HAND);
        attackTarget.hurt(level.damageSources().mobAttack(worker), damage);

        sword.hurtAndBreak(1, worker, net.minecraft.world.entity.EquipmentSlot.MAINHAND);
        if (sword.isEmpty()) {
            worker.getInventory().setStackInSlot(WorkerEntity.TOOL_SLOT, ItemStack.EMPTY);
            worker.logAlert("tool_broke", "sword");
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
            searchBox = worker.getBoundingBox().inflate(16, 10, 16);
        }

        return level.getEntitiesOfClass(Monster.class, searchBox, m ->
                m.isAlive() && !m.isRemoved());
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
    private ItemStack findSword() {
        ItemStack tool = worker.getInventory().getStackInSlot(WorkerEntity.TOOL_SLOT);
        return tool.getItem() instanceof SwordItem ? tool : null;
    }
}
