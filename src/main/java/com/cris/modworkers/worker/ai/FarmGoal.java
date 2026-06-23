package com.cris.modworkers.worker.ai;

import com.cris.modworkers.entity.WorkerEntity;
import com.cris.modworkers.worker.WorkerJob;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.util.EnumSet;
import java.util.List;

public class FarmGoal extends Goal {

    private static final Logger LOGGER = LogUtils.getLogger();

    private final WorkerEntity worker;
    private int scanCooldown;
    private int depositCooldown;
    private int restockCooldown;
    private int idleCooldown;
    @Nullable private BlockPos targetPos;
    private TargetAction targetAction;
    private boolean depositingTrip;

    private enum TargetAction { TILL, PLANT, HARVEST }

    public FarmGoal(WorkerEntity worker) {
        this.worker = worker;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (worker.getWorkerJob() != WorkerJob.FARMER) return false;
        if (worker.getHomeHeartPos() == null) return false;
        if (worker.getCropItem().isEmpty()) return false;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void start() {
        scanCooldown = 0;
        depositCooldown = 0;
        restockCooldown = 0;
        idleCooldown = 0;
        targetPos = null;
        depositingTrip = false;
        worker.stopResting();
    }

    @Override
    public void stop() {
        worker.getNavigation().stop();
        targetPos = null;
    }

    @Override
    public void tick() {
        if (!(worker.level() instanceof ServerLevel serverLevel)) return;

        if (depositCooldown > 0) depositCooldown--;
        if (scanCooldown > 0) scanCooldown--;
        if (restockCooldown > 0) restockCooldown--;
        if (idleCooldown > 0) idleCooldown--;

        // When resting, only scan periodically
        if (worker.isResting()) {
            if (scanCooldown <= 0) {
                scanCooldown = 60;
                if (findWork(serverLevel)) {
                    worker.stopResting();
                } else if (!hasSeeds() && worker.getInputStoragePos() != null && restockCooldown <= 0) {
                    worker.stopResting();
                }
            }
            return;
        }

        // Priority 1: Deposit when inventory full
        if (depositingTrip) {
            handleDeposit(serverLevel);
            return;
        }
        if (!worker.hasInventorySpace() && worker.getOutputStoragePos() != null && depositCooldown <= 0) {
            depositingTrip = true;
            handleDeposit(serverLevel);
            return;
        }

        // Priority 2: Pick up nearby items from the ground
        if (worker.hasInventorySpace()) {
            if (pickupNearbyItems(serverLevel)) return;
            // Walk toward items within work area
            net.minecraft.world.entity.item.ItemEntity nearItem = findNearestItemInArea(serverLevel);
            if (nearItem != null) {
                if (!worker.getNavigation().isInProgress()) {
                    worker.getNavigation().moveTo(nearItem.getX(), nearItem.getY(), nearItem.getZ(), 1.0);
                }
                return;
            }
        }

        // Priority 3: Restock seeds from input chest
        if (!hasSeeds() && worker.getInputStoragePos() != null && restockCooldown <= 0) {
            handleRestock(serverLevel);
            return;
        }

        // Priority 3: Go to target and perform action
        if (targetPos != null) {
            handleTarget(serverLevel);
            return;
        }

        // Priority 4: Scan for work
        if (scanCooldown <= 0) {
            scanCooldown = 40;
            if (findWork(serverLevel)) {
                return;
            }
        }

        // Priority 5: Rest
        if (idleCooldown <= 0 && !worker.getNavigation().isInProgress()) {
            goToRestPosition(serverLevel);
            idleCooldown = 100;
        }
    }

    // --- Work finding ---

    private boolean findWork(ServerLevel level) {
        if (!worker.hasWorkArea()) return false;

        BlockPos workerPos = worker.blockPosition();
        BlockPos closest = null;
        TargetAction closestAction = null;
        double closestDist = Double.MAX_VALUE;

        Item seedItem = getSeedItem();

        for (long cell : worker.getWorkArea()) {
            int worldX = WorkerEntity.decodeColumnX(cell);
            int worldZ = WorkerEntity.decodeColumnZ(cell);
            int surfaceY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, worldX, worldZ);
            BlockPos surfacePos = new BlockPos(worldX, surfaceY, worldZ);
            BlockPos groundPos = surfacePos.below();

            BlockState surfaceState = level.getBlockState(surfacePos);
            BlockState groundState = level.getBlockState(groundPos);

            TargetAction action = null;

            // Check for harvestable crop (highest priority)
            if (surfaceState.getBlock() instanceof CropBlock crop && crop.isMaxAge(surfaceState)) {
                action = TargetAction.HARVEST;
            }
            // Check for plantable farmland (empty farmland + has seeds)
            else if (groundState.getBlock() instanceof FarmBlock && surfaceState.isAir() && hasSeeds() && seedItem != null) {
                action = TargetAction.PLANT;
            }
            // Check for tillable ground (dirt/grass, not already farmland)
            else if (surfaceState.isAir() && canTill(groundState) && findHoe() != null) {
                action = TargetAction.TILL;
            }

            if (action != null) {
                double dist = workerPos.distSqr(surfacePos);
                // Prioritize harvest > plant > till by adding distance penalty
                double adjustedDist = dist + (action == TargetAction.HARVEST ? 0 : (action == TargetAction.PLANT ? 1000 : 2000));
                if (adjustedDist < closestDist) {
                    closestDist = adjustedDist;
                    closest = action == TargetAction.TILL ? groundPos : surfacePos;
                    closestAction = action;
                }
            }
        }

        if (closest != null) {
            targetPos = closest;
            targetAction = closestAction;
            return true;
        }
        return false;
    }

    // --- Target handling ---

    private void handleTarget(ServerLevel level) {
        if (targetPos == null) return;

        double dist = worker.distanceToSqr(targetPos.getX() + 0.5, targetPos.getY(), targetPos.getZ() + 0.5);
        if (dist > 6.0) {
            if (!worker.getNavigation().isInProgress()) {
                worker.getNavigation().moveTo(targetPos.getX() + 0.5, targetPos.getY(), targetPos.getZ() + 0.5, 1.0);
            }
            return;
        }

        worker.getNavigation().stop();
        worker.getLookControl().setLookAt(targetPos.getX() + 0.5, targetPos.getY() + 0.5, targetPos.getZ() + 0.5);
        worker.swing(InteractionHand.MAIN_HAND);

        switch (targetAction) {
            case HARVEST -> doHarvest(level, targetPos);
            case PLANT -> doPlant(level, targetPos);
            case TILL -> doTill(level, targetPos);
        }

        targetPos = null;
        scanCooldown = 10;
    }

    private void doHarvest(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof CropBlock crop) || !crop.isMaxAge(state)) return;

        // Don't harvest if inventory is full
        if (!worker.hasInventorySpace()) return;

        // Collect drops directly into inventory
        List<ItemStack> drops = Block.getDrops(state, level, pos, null);
        for (ItemStack drop : drops) {
            worker.addItemToInventory(drop);
        }
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);

        // Try to replant immediately
        Item seedItem = getSeedItem();
        if (seedItem != null && hasSeeds()) {
            Block cropBlock = getCropBlock(seedItem);
            if (cropBlock != null) {
                BlockState below = level.getBlockState(pos.below());
                if (below.getBlock() instanceof FarmBlock) {
                    level.setBlock(pos, cropBlock.defaultBlockState(), 3);
                    consumeSeed();
                }
            }
        }

        LOGGER.info("{} harvested crop at {}", worker.getCustomName(), pos);
    }

    private void doPlant(ServerLevel level, BlockPos pos) {
        Item seedItem = getSeedItem();
        if (seedItem == null || !hasSeeds()) return;

        BlockState below = level.getBlockState(pos.below());
        if (!(below.getBlock() instanceof FarmBlock)) return;
        if (!level.getBlockState(pos).isAir()) return;

        Block cropBlock = getCropBlock(seedItem);
        if (cropBlock == null) return;

        level.setBlock(pos, cropBlock.defaultBlockState(), 3);
        consumeSeed();
    }

    private void doTill(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!canTill(state)) return;

        ItemStack hoe = findHoe();
        if (hoe == null) return;

        level.setBlock(pos, Blocks.FARMLAND.defaultBlockState(), 3);
        level.playSound(null, pos, net.minecraft.sounds.SoundEvents.HOE_TILL, net.minecraft.sounds.SoundSource.BLOCKS, 1.0f, 1.0f);

        if (hoe.isDamageableItem()) {
            hoe.setDamageValue(hoe.getDamageValue() + 1);
            if (hoe.getDamageValue() >= hoe.getMaxDamage()) {
                worker.getInventory().setStackInSlot(0, ItemStack.EMPTY);
            }
        }
    }

    // --- Deposit & Restock ---

    private void handleDeposit(ServerLevel level) {
        BlockPos storagePos = worker.getOutputStoragePos();
        if (storagePos == null || !worker.hasItemsInInventory()) {
            depositingTrip = false;
            return;
        }

        double dist = worker.distanceToSqr(storagePos.getX() + 0.5, storagePos.getY(), storagePos.getZ() + 0.5);
        if (dist > 4.0) {
            if (!worker.getNavigation().isInProgress()) {
                worker.getNavigation().moveTo(storagePos.getX() + 0.5, storagePos.getY(), storagePos.getZ() + 0.5, 1.0);
            }
            return;
        }

        worker.getNavigation().stop();
        IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, storagePos, null);
        if (handler == null) {
            depositCooldown = 200;
            depositingTrip = false;
            return;
        }

        var inv = worker.getInventory();
        // Skip slot 0 (hoe) and slot 1 (seed slot). Deposit everything else including extra seeds.
        for (int i = 2; i < WorkerEntity.INVENTORY_SIZE; i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (stack.isEmpty()) continue;
            ItemStack remaining = stack.copy();
            for (int slot = 0; slot < handler.getSlots() && !remaining.isEmpty(); slot++) {
                remaining = handler.insertItem(slot, remaining, false);
            }
            inv.setStackInSlot(i, remaining);
        }
        depositCooldown = 60;
        depositingTrip = false;
    }

    private void handleRestock(ServerLevel level) {
        BlockPos storagePos = worker.getInputStoragePos();
        if (storagePos == null) return;

        double dist = worker.distanceToSqr(storagePos.getX() + 0.5, storagePos.getY(), storagePos.getZ() + 0.5);
        if (dist > 4.0) {
            if (!worker.getNavigation().isInProgress()) {
                worker.getNavigation().moveTo(storagePos.getX() + 0.5, storagePos.getY(), storagePos.getZ() + 0.5, 1.0);
            }
            return;
        }

        worker.getNavigation().stop();
        IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, storagePos, null);
        if (handler == null) {
            restockCooldown = 200;
            return;
        }

        Item seedItem = getSeedItem();
        if (seedItem == null) {
            restockCooldown = 200;
            return;
        }

        // Fill seed slot (slot 1) first, then overflow to inventory
        var inv = worker.getInventory();
        int taken = 0;
        for (int slot = 0; slot < handler.getSlots() && taken < 64; slot++) {
            ItemStack inSlot = handler.getStackInSlot(slot);
            if (inSlot.getItem() == seedItem) {
                // Try seed slot first
                ItemStack seedSlot = inv.getStackInSlot(SEED_SLOT);
                if (seedSlot.isEmpty() || (seedSlot.getItem() == seedItem && seedSlot.getCount() < seedSlot.getMaxStackSize())) {
                    int canFit = seedSlot.isEmpty() ? inSlot.getMaxStackSize() : seedSlot.getMaxStackSize() - seedSlot.getCount();
                    int toTake = Math.min(inSlot.getCount(), canFit);
                    if (toTake > 0) {
                        ItemStack extracted = handler.extractItem(slot, toTake, false);
                        if (seedSlot.isEmpty()) {
                            inv.setStackInSlot(SEED_SLOT, extracted);
                        } else {
                            seedSlot.grow(extracted.getCount());
                        }
                        taken += extracted.getCount();
                        continue;
                    }
                }
                // Overflow to regular inventory
                int toTake = Math.min(inSlot.getCount(), 64 - taken);
                ItemStack extracted = handler.extractItem(slot, toTake, false);
                ItemStack remaining = worker.addItemToInventory(extracted);
                taken += extracted.getCount() - remaining.getCount();
                if (!remaining.isEmpty()) {
                    handler.insertItem(slot, remaining, false);
                }
            }
        }

        restockCooldown = taken > 0 ? 60 : 200;
    }

    // --- Rest ---

    private void goToRestPosition(ServerLevel level) {
        if (worker.isResting()) return;

        BlockPos restPos = worker.getRestPosition();
        int standY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                restPos.getX(), restPos.getZ());

        double dist = worker.distanceToSqr(restPos.getX() + 0.5, standY, restPos.getZ() + 0.5);
        if (dist > 4.0) {
            if (!worker.getNavigation().isInProgress()) {
                worker.getNavigation().moveTo(restPos.getX() + 0.5, standY, restPos.getZ() + 0.5, 1.0);
            }
        } else {
            worker.startResting();
        }
    }

    // --- Pickup ---

    private boolean pickupNearbyItems(ServerLevel level) {
        List<net.minecraft.world.entity.item.ItemEntity> items = level.getEntitiesOfClass(
                net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(worker.blockPosition()).inflate(3));
        boolean pickedAny = false;
        for (net.minecraft.world.entity.item.ItemEntity itemEntity : items) {
            if (!worker.hasInventorySpace()) break;
            ItemStack remaining = worker.addItemToInventory(itemEntity.getItem().copy());
            if (remaining.isEmpty()) {
                itemEntity.discard();
                pickedAny = true;
            } else if (remaining.getCount() < itemEntity.getItem().getCount()) {
                itemEntity.setItem(remaining);
                pickedAny = true;
            }
        }
        return pickedAny;
    }

    @Nullable
    private net.minecraft.world.entity.item.ItemEntity findNearestItemInArea(ServerLevel level) {
        // Search in a wide radius but only accept items within the work area
        List<net.minecraft.world.entity.item.ItemEntity> items = level.getEntitiesOfClass(
                net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(worker.blockPosition()).inflate(64));
        net.minecraft.world.entity.item.ItemEntity nearest = null;
        double nearestDist = Double.MAX_VALUE;
        for (net.minecraft.world.entity.item.ItemEntity item : items) {
            int ix = (int) Math.floor(item.getX());
            int iz = (int) Math.floor(item.getZ());
            if (worker.hasWorkArea() && !worker.isInWorkArea(ix, iz)) continue;
            double dist = worker.distanceToSqr(item);
            if (dist < nearestDist) {
                nearestDist = dist;
                nearest = item;
            }
        }
        return nearest;
    }

    // --- Helpers ---

    private boolean canTill(BlockState state) {
        Block block = state.getBlock();
        return block == Blocks.DIRT || block == Blocks.GRASS_BLOCK || block == Blocks.DIRT_PATH;
    }

    @Nullable
    private ItemStack findHoe() {
        var inv = worker.getInventory();
        ItemStack tool = inv.getStackInSlot(WorkerEntity.TOOL_SLOT);
        if (tool.getItem() instanceof HoeItem) return tool;
        for (int i = 2; i < WorkerEntity.INVENTORY_SIZE; i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (stack.getItem() instanceof HoeItem) {
                inv.setStackInSlot(i, inv.getStackInSlot(WorkerEntity.TOOL_SLOT));
                inv.setStackInSlot(WorkerEntity.TOOL_SLOT, stack);
                return stack;
            }
        }
        return null;
    }

    private static final int SEED_SLOT = 1;

    private boolean hasSeeds() {
        Item seedItem = getSeedItem();
        if (seedItem == null) return false;
        var inv = worker.getInventory();
        // Check seed slot first, then inventory
        if (inv.getStackInSlot(SEED_SLOT).getItem() == seedItem) return true;
        for (int i = 2; i < WorkerEntity.INVENTORY_SIZE; i++) {
            if (inv.getStackInSlot(i).getItem() == seedItem) return true;
        }
        return false;
    }

    private void consumeSeed() {
        Item seedItem = getSeedItem();
        if (seedItem == null) return;
        var inv = worker.getInventory();
        // Use from seed slot first
        if (inv.getStackInSlot(SEED_SLOT).getItem() == seedItem) {
            inv.getStackInSlot(SEED_SLOT).shrink(1);
            // Refill seed slot from inventory if empty
            if (inv.getStackInSlot(SEED_SLOT).isEmpty()) {
                refillSeedSlot();
            }
            return;
        }
        // Fallback: use from inventory
        for (int i = 2; i < WorkerEntity.INVENTORY_SIZE; i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (stack.getItem() == seedItem) {
                stack.shrink(1);
                return;
            }
        }
    }

    private void refillSeedSlot() {
        Item seedItem = getSeedItem();
        if (seedItem == null) return;
        var inv = worker.getInventory();
        for (int i = 2; i < WorkerEntity.INVENTORY_SIZE; i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (stack.getItem() == seedItem) {
                inv.setStackInSlot(SEED_SLOT, stack.copy());
                inv.setStackInSlot(i, ItemStack.EMPTY);
                return;
            }
        }
    }

    @Nullable
    private Item getSeedItem() {
        String itemId = worker.getCropItem();
        if (itemId.isEmpty()) return null;
        return BuiltInRegistries.ITEM.get(ResourceLocation.parse(itemId));
    }

    @Nullable
    private Block getCropBlock(Item seedItem) {
        if (seedItem == Items.WHEAT_SEEDS) return Blocks.WHEAT;
        if (seedItem == Items.CARROT) return Blocks.CARROTS;
        if (seedItem == Items.POTATO) return Blocks.POTATOES;
        if (seedItem == Items.BEETROOT_SEEDS) return Blocks.BEETROOTS;
        if (seedItem == Items.MELON_SEEDS) return Blocks.MELON_STEM;
        if (seedItem == Items.PUMPKIN_SEEDS) return Blocks.PUMPKIN_STEM;
        return null;
    }
}
