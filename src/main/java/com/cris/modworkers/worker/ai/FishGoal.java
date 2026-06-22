package com.cris.modworkers.worker.ai;

import com.cris.modworkers.block.FishingBannerBlock;
import com.cris.modworkers.entity.WorkerEntity;
import com.cris.modworkers.worker.WorkerJob;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;

import java.util.EnumSet;
import java.util.List;

public class FishGoal extends Goal {

    private final WorkerEntity worker;
    private int fishingTimer;
    private int depositCooldown;

    private enum State { IDLE, WALKING_TO_BANNER, FISHING, WALKING_TO_STORAGE, DEPOSITING }
    private State state = State.IDLE;

    public FishGoal(WorkerEntity worker) {
        this.worker = worker;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return worker.getWorkerJob() == WorkerJob.FISHER && worker.getWorkTargetPos() != null;
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void start() {
        state = State.IDLE;
        fishingTimer = 0;
        depositCooldown = 0;
    }

    @Override
    public void stop() {
        state = State.IDLE;
        worker.getNavigation().stop();
    }

    @Override
    public void tick() {
        if (!(worker.level() instanceof ServerLevel serverLevel)) return;
        BlockPos bannerPos = worker.getWorkTargetPos();
        if (bannerPos == null) return;

        // If inventory has items and we have output storage, prioritize depositing
        if (worker.hasItemsInInventory() && worker.getOutputStoragePos() != null && depositCooldown <= 0) {
            handleDeposit(serverLevel);
            return;
        }

        if (depositCooldown > 0) depositCooldown--;

        switch (state) {
            case IDLE, WALKING_TO_BANNER -> {
                double dist = worker.distanceToSqr(bannerPos.getX() + 0.5, bannerPos.getY(), bannerPos.getZ() + 0.5);
                if (dist > 9.0) { // > 3 blocks
                    state = State.WALKING_TO_BANNER;
                    worker.getNavigation().moveTo(bannerPos.getX() + 0.5, bannerPos.getY(), bannerPos.getZ() + 0.5, 0.6);
                } else {
                    state = State.FISHING;
                    worker.getNavigation().stop();
                    fishingTimer = 200 + worker.getRandom().nextInt(400); // 10-30 seconds
                }
            }
            case FISHING -> {
                // Look toward water
                worker.getLookControl().setLookAt(
                        bannerPos.getX() + 0.5, bannerPos.getY(), bannerPos.getZ() + 0.5);

                if (fishingTimer-- <= 0) {
                    catchFish(serverLevel);
                    fishingTimer = 200 + worker.getRandom().nextInt(400);
                }
            }
            case WALKING_TO_STORAGE, DEPOSITING -> handleDeposit(serverLevel);
        }
    }

    private void catchFish(ServerLevel serverLevel) {
        if (!worker.hasInventorySpace()) return;

        LootTable table = serverLevel.getServer().reloadableRegistries()
                .getLootTable(BuiltInLootTables.FISHING);

        LootParams params = new LootParams.Builder(serverLevel)
                .withParameter(LootContextParams.ORIGIN, worker.position())
                .withParameter(LootContextParams.THIS_ENTITY, worker)
                .withParameter(LootContextParams.TOOL, ItemStack.EMPTY)
                .create(LootContextParamSets.FISHING);

        List<ItemStack> loot = table.getRandomItems(params);
        for (ItemStack item : loot) {
            worker.addItemToInventory(item);
        }
    }

    private void handleDeposit(ServerLevel serverLevel) {
        BlockPos storagePos = worker.getOutputStoragePos();
        if (storagePos == null || !worker.hasItemsInInventory()) {
            state = State.IDLE;
            return;
        }

        double dist = worker.distanceToSqr(storagePos.getX() + 0.5, storagePos.getY(), storagePos.getZ() + 0.5);
        if (dist > 4.0) { // > 2 blocks
            state = State.WALKING_TO_STORAGE;
            worker.getNavigation().moveTo(storagePos.getX() + 0.5, storagePos.getY(), storagePos.getZ() + 0.5, 0.6);
            return;
        }

        // Close enough, deposit
        state = State.DEPOSITING;
        worker.getNavigation().stop();

        IItemHandler handler = serverLevel.getCapability(
                Capabilities.ItemHandler.BLOCK, storagePos, null);
        if (handler == null) {
            state = State.IDLE;
            depositCooldown = 200; // retry in 10 seconds
            return;
        }

        var inv = worker.getInventory();
        for (int i = 0; i < WorkerEntity.INVENTORY_SIZE; i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (stack.isEmpty()) continue;

            ItemStack remaining = stack.copy();
            for (int slot = 0; slot < handler.getSlots() && !remaining.isEmpty(); slot++) {
                remaining = handler.insertItem(slot, remaining, false);
            }
            inv.setStackInSlot(i, remaining);
        }

        state = State.IDLE;
        depositCooldown = 100; // 5 second cooldown before next deposit trip
    }
}
