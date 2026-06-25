package com.cris.modworkers.worker.ai;

import com.cris.modworkers.entity.WorkerEntity;
import com.cris.modworkers.worker.WorkerJob;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;
import java.util.EnumSet;
import java.util.List;

public class PriestGoal extends Goal {

    private final WorkerEntity worker;
    private int scanCooldown;
    private int healCooldown;
    private int patrolCooldown;
    private int restockCooldown;
    @Nullable private LivingEntity healTarget;

    public PriestGoal(WorkerEntity worker) {
        this.worker = worker;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return worker.getWorkerJob() == WorkerJob.PRIEST;
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void tick() {
        if (!(worker.level() instanceof ServerLevel level)) return;

        scanCooldown--;
        healCooldown--;
        patrolCooldown--;
        restockCooldown--;

        if (healTarget != null && (!healTarget.isAlive() || healTarget.isRemoved()
                || healTarget.getHealth() >= healTarget.getMaxHealth())) {
            healTarget = null;
        }

        if (worker.getGuardMode() == 1) {
            tickBodyguard(level);
        } else {
            tickPatrol(level);
        }
    }

    private void tickPatrol(ServerLevel level) {
        if (healTarget == null && scanCooldown <= 0) {
            scanCooldown = 40;
            healTarget = findInjuredAlly(level);
        }

        if (healTarget != null && hasPotions()) {
            moveAndHeal(level);
        } else if (!hasPotions() && worker.getInputStoragePos() != null && restockCooldown <= 0) {
            handleRestock(level);
        } else if (patrolCooldown <= 0) {
            patrolCooldown = 100;
            patrolArea();
        }
    }

    private void tickBodyguard(ServerLevel level) {
        Entity guarded = resolveGuardTarget(level);
        if (guarded == null) return;

        if (guarded instanceof LivingEntity living
                && living.getHealth() < living.getMaxHealth()) {
            healTarget = living;
        }

        if (healTarget == null && scanCooldown <= 0) {
            scanCooldown = 40;
            healTarget = findInjuredAlly(level);
        }

        if (healTarget != null) {
            moveAndHeal(level);
        } else {
            double dist = worker.distanceToSqr(guarded);
            if (dist > 16.0) {
                worker.getNavigation().moveTo(guarded, 1.0);
            } else if (dist > 9.0 && !worker.getNavigation().isInProgress()) {
                worker.getNavigation().moveTo(guarded, 0.8);
            }
        }
    }

    private void moveAndHeal(ServerLevel level) {
        if (healTarget == null) return;
        double dist = worker.distanceToSqr(healTarget);

        if (dist > 9.0) {
            if (!worker.getNavigation().isInProgress()) {
                worker.getNavigation().moveTo(healTarget, 1.0);
            }
            return;
        }

        worker.getNavigation().stop();
        worker.getLookControl().setLookAt(healTarget);

        if (healCooldown > 0) return;
        healCooldown = 60;

        healTarget.heal(6.0f);

        consumePotion();

        if (healTarget.getHealth() >= healTarget.getMaxHealth()) {
            healTarget = null;
        }
    }

    @Nullable
    private LivingEntity findInjuredAlly(ServerLevel level) {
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

        LivingEntity mostHurt = null;
        float lowestRatio = 1.0f;

        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, searchBox,
                e -> e.isAlive() && !e.isRemoved() && e != worker
                        && e.getHealth() < e.getMaxHealth()
                        && isAlly(e))) {
            float ratio = entity.getHealth() / entity.getMaxHealth();
            if (ratio < lowestRatio) {
                lowestRatio = ratio;
                mostHurt = entity;
            }
        }
        return mostHurt;
    }

    private boolean isAlly(net.minecraft.world.entity.LivingEntity entity) {
        if (entity instanceof WorkerEntity other) {
            var myHome = worker.getHomeHeartPos();
            var theirHome = other.getHomeHeartPos();
            return myHome != null && myHome.equals(theirHome);
        }
        if (entity instanceof net.minecraft.world.entity.player.Player) return true;
        if (entity instanceof AbstractVillager) return true;
        return false;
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

    private void handleRestock(ServerLevel level) {
        net.minecraft.core.BlockPos storagePos = worker.getInputStoragePos();
        if (storagePos == null) return;

        double dist = worker.distanceToSqr(storagePos.getX() + 0.5, storagePos.getY(), storagePos.getZ() + 0.5);
        if (dist > 4.0) {
            if (!worker.getNavigation().isInProgress()) {
                boolean success = worker.getNavigation().moveTo(storagePos.getX() + 0.5, storagePos.getY(), storagePos.getZ() + 0.5, 1.0);
                if (!success) {
                    restockCooldown = 100;
                }
            }
            return;
        }
        worker.getNavigation().stop();
        net.neoforged.neoforge.items.IItemHandler handler = level.getCapability(
                net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, storagePos, null);
        if (handler == null) {
            restockCooldown = 200;
            return;
        }
        var inv = worker.getInventory();
        boolean full = false;
        for (int slot = 0; slot < handler.getSlots() && !full; slot++) {
            ItemStack inSlot = handler.getStackInSlot(slot);
            if (inSlot.isEmpty() || !isHealingPotion(inSlot)) continue;
            ItemStack extracted = handler.extractItem(slot, 1, false);
            if (extracted.isEmpty()) continue;
            boolean placed = false;
            for (int wi = 0; wi < WorkerEntity.ARMOR_HELMET; wi++) {
                if (inv.getStackInSlot(wi).isEmpty()) {
                    inv.setStackInSlot(wi, extracted);
                    placed = true;
                    break;
                }
            }
            if (!placed) {
                handler.insertItem(slot, extracted, false);
                full = true;
            } else {
                slot--;
            }
        }
        restockCooldown = 60;
    }

    private boolean hasPotions() {
        for (int i = 0; i < WorkerEntity.INVENTORY_SIZE; i++) {
            ItemStack stack = worker.getInventory().getStackInSlot(i);
            if (isHealingPotion(stack)) return true;
        }
        return false;
    }

    private void consumePotion() {
        for (int i = 0; i < WorkerEntity.INVENTORY_SIZE; i++) {
            ItemStack stack = worker.getInventory().getStackInSlot(i);
            if (isHealingPotion(stack)) {
                stack.shrink(1);
                return;
            }
        }
    }

    private boolean isHealingPotion(ItemStack stack) {
        if (!stack.is(Items.SPLASH_POTION) && !stack.is(Items.POTION)) return false;
        PotionContents contents = stack.get(net.minecraft.core.component.DataComponents.POTION_CONTENTS);
        if (contents == null) return false;
        return contents.is(Potions.HEALING) || contents.is(Potions.STRONG_HEALING);
    }
}
