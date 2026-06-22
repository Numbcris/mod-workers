package com.cris.modworkers.worker.ai;

import com.cris.modworkers.entity.WorkerEntity;
import com.cris.modworkers.worker.WorkerJob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;

import javax.annotation.Nullable;
import java.util.EnumSet;
import java.util.List;

public class FishGoal extends Goal {

    private final WorkerEntity worker;
    private int fishingTimer;
    private int depositCooldown;
    private int pullCooldown;
    private int recheckTimer;

    private enum State { IDLE, WALKING_TO_BANNER, FISHING, WALKING_TO_STORAGE, WALKING_TO_INPUT }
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
        pullCooldown = 0;
        recheckTimer = 0;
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

        if (depositCooldown > 0) depositCooldown--;
        if (pullCooldown > 0) pullCooldown--;

        // Priority 1: deposit if inventory has items and output storage exists
        if (worker.hasItemsInInventory() && worker.getOutputStoragePos() != null && depositCooldown <= 0) {
            handleDeposit(serverLevel);
            return;
        }

        // Priority 2: need a fishing rod - try to pull from input
        ItemStack rod = findFishingRod();
        if (rod.isEmpty()) {
            if (worker.getInputStoragePos() != null && pullCooldown <= 0) {
                handlePullRod(serverLevel);
                return;
            }
            // No rod, no input storage — idle near banner
            walkToBannerIfFar(bannerPos);
            state = State.IDLE;
            return;
        }

        // Priority 3: fish!
        switch (state) {
            case IDLE, WALKING_TO_BANNER -> {
                if (isNear(bannerPos, 9.0)) {
                    state = State.FISHING;
                    worker.getNavigation().stop();
                    fishingTimer = getRandomFishTime();
                } else {
                    state = State.WALKING_TO_BANNER;
                    worker.getNavigation().moveTo(bannerPos.getX() + 0.5, bannerPos.getY(), bannerPos.getZ() + 0.5, 0.6);
                }
            }
            case FISHING -> {
                worker.getLookControl().setLookAt(
                        bannerPos.getX() + 0.5, bannerPos.getY() - 0.5, bannerPos.getZ() + 0.5);

                if (fishingTimer-- <= 0) {
                    catchFish(serverLevel, rod);
                    fishingTimer = getRandomFishTime();
                }
            }
            default -> {
                state = State.IDLE;
            }
        }
    }

    private int getRandomFishTime() {
        return 200 + worker.getRandom().nextInt(400);
    }

    private ItemStack findFishingRod() {
        var inv = worker.getInventory();
        // Check slot 0 (tool slot) first
        ItemStack tool = inv.getStackInSlot(0);
        if (tool.getItem() instanceof FishingRodItem) return tool;
        // Check other slots
        for (int i = 1; i < WorkerEntity.INVENTORY_SIZE; i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (stack.getItem() instanceof FishingRodItem) {
                // Move to slot 0 (tool slot) so it shows in hand
                inv.setStackInSlot(i, inv.getStackInSlot(0));
                inv.setStackInSlot(0, stack);
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    private void catchFish(ServerLevel serverLevel, ItemStack rod) {
        if (!worker.hasInventorySpace()) return;

        List<ItemStack> loot = List.of();
        try {
            LootTable table = serverLevel.getServer().reloadableRegistries()
                    .getLootTable(BuiltInLootTables.FISHING);

            LootParams params = new LootParams.Builder(serverLevel)
                    .withParameter(LootContextParams.ORIGIN, worker.position())
                    .withParameter(LootContextParams.THIS_ENTITY, worker)
                    .withParameter(LootContextParams.TOOL, rod)
                    .create(LootContextParamSets.FISHING);

            loot = table.getRandomItems(params);
        } catch (Exception ignored) {}

        if (loot.isEmpty()) {
            loot = generateFallbackLoot(serverLevel);
        }

        for (ItemStack item : loot) {
            worker.addItemToInventory(item);
        }

        // Damage the rod
        if (rod.isDamageableItem()) {
            rod.setDamageValue(rod.getDamageValue() + 1);
            if (rod.getDamageValue() >= rod.getMaxDamage()) {
                rod.shrink(1);
            }
        }

        // Visual/sound feedback
        worker.swing(worker.getUsedItemHand());
        BlockPos bannerPos = worker.getWorkTargetPos();
        if (bannerPos != null) {
            serverLevel.playSound(null, bannerPos.getX(), bannerPos.getY(), bannerPos.getZ(),
                    SoundEvents.FISHING_BOBBER_SPLASH, SoundSource.NEUTRAL, 1.0f, 1.0f);
            serverLevel.sendParticles(ParticleTypes.FISHING,
                    bannerPos.getX() + 0.5, bannerPos.getY() + 0.5, bannerPos.getZ() + 0.5,
                    8, 0.5, 0.2, 0.5, 0.02);
            serverLevel.sendParticles(ParticleTypes.SPLASH,
                    bannerPos.getX() + 0.5, bannerPos.getY() + 0.5, bannerPos.getZ() + 0.5,
                    15, 0.5, 0.1, 0.5, 0.05);
        }
    }

    private List<ItemStack> generateFallbackLoot(ServerLevel serverLevel) {
        int roll = worker.getRandom().nextInt(100);
        if (roll < 60) return List.of(new ItemStack(Items.COD));
        if (roll < 85) return List.of(new ItemStack(Items.SALMON));
        if (roll < 92) return List.of(new ItemStack(Items.TROPICAL_FISH));
        if (roll < 97) return List.of(new ItemStack(Items.PUFFERFISH));
        return List.of(new ItemStack(Items.BONE));
    }

    private void handleDeposit(ServerLevel serverLevel) {
        BlockPos storagePos = worker.getOutputStoragePos();
        if (storagePos == null || !worker.hasItemsInInventory()) {
            state = State.IDLE;
            return;
        }

        if (!isNear(storagePos, 4.0)) {
            state = State.WALKING_TO_STORAGE;
            worker.getNavigation().moveTo(storagePos.getX() + 0.5, storagePos.getY(), storagePos.getZ() + 0.5, 0.6);
            return;
        }

        worker.getNavigation().stop();

        IItemHandler handler = serverLevel.getCapability(Capabilities.ItemHandler.BLOCK, storagePos, null);
        if (handler == null) {
            depositCooldown = 200;
            state = State.IDLE;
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
        state = State.IDLE;
    }

    private void handlePullRod(ServerLevel serverLevel) {
        BlockPos inputPos = worker.getInputStoragePos();
        if (inputPos == null) {
            pullCooldown = 200;
            state = State.IDLE;
            return;
        }

        if (!isNear(inputPos, 4.0)) {
            state = State.WALKING_TO_INPUT;
            worker.getNavigation().moveTo(inputPos.getX() + 0.5, inputPos.getY(), inputPos.getZ() + 0.5, 0.6);
            return;
        }

        worker.getNavigation().stop();

        IItemHandler handler = serverLevel.getCapability(Capabilities.ItemHandler.BLOCK, inputPos, null);
        if (handler == null) {
            pullCooldown = 200;
            state = State.IDLE;
            return;
        }

        for (int slot = 0; slot < handler.getSlots(); slot++) {
            ItemStack stack = handler.getStackInSlot(slot);
            if (stack.getItem() instanceof FishingRodItem) {
                ItemStack extracted = handler.extractItem(slot, 1, false);
                if (!extracted.isEmpty()) {
                    worker.addItemToInventory(extracted);
                    break;
                }
            }
        }

        pullCooldown = 100;
        state = State.IDLE;
    }

    private boolean isNear(BlockPos pos, double distSq) {
        return worker.distanceToSqr(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5) <= distSq;
    }

    private void walkToBannerIfFar(BlockPos bannerPos) {
        if (!isNear(bannerPos, 9.0)) {
            worker.getNavigation().moveTo(bannerPos.getX() + 0.5, bannerPos.getY(), bannerPos.getZ() + 0.5, 0.6);
        }
    }
}
