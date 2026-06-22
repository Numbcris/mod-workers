package com.cris.modworkers.worker.ai;

import com.cris.modworkers.entity.WorkerEntity;
import com.cris.modworkers.worker.WorkerJob;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import org.slf4j.Logger;

import java.util.EnumSet;
import java.util.List;

public class FishGoal extends Goal {

    private static final Logger LOGGER = LogUtils.getLogger();
    private final WorkerEntity worker;
    private int fishingTimer;
    private int depositCooldown;
    private BlockPos waterPos;
    private boolean isAtBanner;

    public FishGoal(WorkerEntity worker) {
        this.worker = worker;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (worker.getWorkerJob() != WorkerJob.FISHER) return false;
        if (worker.getWorkTargetPos() == null) return false;
        if (findFishingRod().isEmpty()) return false;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void start() {
        fishingTimer = 100 + worker.getRandom().nextInt(200);
        depositCooldown = 0;
        isAtBanner = false;
        waterPos = findWaterNearBanner();
        LOGGER.debug("FishGoal started for {}", worker.getCustomName());
    }

    @Override
    public void stop() {
        worker.getNavigation().stop();
        isAtBanner = false;
    }

    @Override
    public void tick() {
        if (!(worker.level() instanceof ServerLevel serverLevel)) return;
        BlockPos bannerPos = worker.getWorkTargetPos();
        if (bannerPos == null) return;

        if (depositCooldown > 0) depositCooldown--;

        // Step 1: Deposit only when inventory is full
        if (!worker.hasInventorySpace() && worker.getOutputStoragePos() != null && depositCooldown <= 0) {
            handleDeposit(serverLevel);
            isAtBanner = false;
            return;
        }

        // Step 2: Walk toward the banner
        double distToBanner = worker.distanceToSqr(bannerPos.getX() + 0.5, bannerPos.getY() + 1.0, bannerPos.getZ() + 0.5);
        if (distToBanner > 4.0) {
            worker.getNavigation().moveTo(bannerPos.getX() + 0.5, bannerPos.getY() + 1.0, bannerPos.getZ() + 0.5, 0.6);
            isAtBanner = false;
            return;
        }

        // Step 3: Snap to exact position on top of banner
        if (!isAtBanner) {
            isAtBanner = true;
            waterPos = findWaterNearBanner();
            worker.getNavigation().stop();
        }

        // Force position on top of the banner every tick
        worker.moveTo(bannerPos.getX() + 0.5, bannerPos.getY() + 1.0, bannerPos.getZ() + 0.5,
                worker.getYRot(), worker.getXRot());

        // Force body + head to face the water
        if (waterPos != null) {
            double dx = waterPos.getX() + 0.5 - worker.getX();
            double dz = waterPos.getZ() + 0.5 - worker.getZ();
            float yaw = (float)(Math.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0f;
            worker.setYRot(yaw);
            worker.yBodyRot = yaw;
            worker.yHeadRot = yaw;
            worker.setXRot(0);
        }

        // Count down and fish
        fishingTimer--;
        if (fishingTimer <= 0) {
            catchFish(serverLevel);
            fishingTimer = 100 + worker.getRandom().nextInt(200);
        }
    }

    private void catchFish(ServerLevel serverLevel) {
        if (!worker.hasInventorySpace()) return;

        ItemStack rod = findFishingRod();
        if (rod.isEmpty()) return;

        // Generate loot (simple weighted table)
        ItemStack caught = generateCatch();
        worker.addItemToInventory(caught);
        LOGGER.debug("{} caught {}", worker.getCustomName(), caught.getItem());

        // Damage the rod
        if (rod.isDamageableItem()) {
            rod.setDamageValue(rod.getDamageValue() + 1);
            if (rod.getDamageValue() >= rod.getMaxDamage()) {
                worker.getInventory().setStackInSlot(0, ItemStack.EMPTY);
            }
        }

        // Visual feedback — swing arm + splash particles
        worker.swing(worker.getUsedItemHand());
        if (waterPos != null) {
            serverLevel.sendParticles(ParticleTypes.SPLASH,
                    waterPos.getX() + 0.5, waterPos.getY() + 1.0, waterPos.getZ() + 0.5,
                    20, 0.3, 0.1, 0.3, 0.1);
            serverLevel.sendParticles(ParticleTypes.FISHING,
                    waterPos.getX() + 0.5, waterPos.getY() + 1.0, waterPos.getZ() + 0.5,
                    5, 0.2, 0.05, 0.2, 0.01);
        }
    }

    private ItemStack generateCatch() {
        int roll = worker.getRandom().nextInt(100);
        if (roll < 55) return new ItemStack(Items.COD);
        if (roll < 80) return new ItemStack(Items.SALMON);
        if (roll < 90) return new ItemStack(Items.TROPICAL_FISH);
        if (roll < 95) return new ItemStack(Items.PUFFERFISH);
        if (roll < 98) return new ItemStack(Items.BONE);
        return new ItemStack(Items.LILY_PAD);
    }

    private ItemStack findFishingRod() {
        var inv = worker.getInventory();
        ItemStack tool = inv.getStackInSlot(0);
        if (tool.getItem() instanceof FishingRodItem) return tool;
        for (int i = 1; i < WorkerEntity.INVENTORY_SIZE; i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (stack.getItem() instanceof FishingRodItem) {
                inv.setStackInSlot(i, inv.getStackInSlot(0));
                inv.setStackInSlot(0, stack);
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    private BlockPos findWaterNearBanner() {
        BlockPos bannerPos = worker.getWorkTargetPos();
        if (bannerPos == null) return null;
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            BlockPos check = bannerPos.relative(dir);
            if (worker.level().getFluidState(check).is(Fluids.WATER) ||
                    worker.level().getFluidState(check).is(Fluids.FLOWING_WATER)) {
                return check;
            }
        }
        return bannerPos;
    }

    private void handleDeposit(ServerLevel serverLevel) {
        BlockPos storagePos = worker.getOutputStoragePos();
        if (storagePos == null || !worker.hasItemsInInventory()) return;

        double dist = worker.distanceToSqr(storagePos.getX() + 0.5, storagePos.getY(), storagePos.getZ() + 0.5);
        if (dist > 4.0) {
            worker.getNavigation().moveTo(storagePos.getX() + 0.5, storagePos.getY(), storagePos.getZ() + 0.5, 0.6);
            return;
        }

        worker.getNavigation().stop();
        IItemHandler handler = serverLevel.getCapability(Capabilities.ItemHandler.BLOCK, storagePos, null);
        if (handler == null) {
            depositCooldown = 200;
            return;
        }

        var inv = worker.getInventory();
        for (int i = 0; i < WorkerEntity.INVENTORY_SIZE; i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (stack.isEmpty() || stack.getItem() instanceof FishingRodItem) continue;
            ItemStack remaining = stack.copy();
            for (int slot = 0; slot < handler.getSlots() && !remaining.isEmpty(); slot++) {
                remaining = handler.insertItem(slot, remaining, false);
            }
            inv.setStackInSlot(i, remaining);
        }
        depositCooldown = 100;
    }
}
