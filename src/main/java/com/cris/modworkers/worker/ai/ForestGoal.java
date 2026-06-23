package com.cris.modworkers.worker.ai;

import com.cris.modworkers.blockentity.CityHeartBlockEntity;
import com.cris.modworkers.entity.WorkerEntity;
import com.cris.modworkers.worker.WorkerJob;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

public class ForestGoal extends Goal {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int MIN_SPACING = 4;

    private final WorkerEntity worker;
    private int scanCooldown;
    private int restockCooldown;
    private int idleCooldown;
    @Nullable private BlockPos targetPlantPos;

    public ForestGoal(WorkerEntity worker) {
        this.worker = worker;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (worker.getWorkerJob() != WorkerJob.FORESTER) return false;
        if (worker.getHomeHeartPos() == null) return false;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void start() {
        scanCooldown = 0;
        restockCooldown = 0;
        idleCooldown = 0;
        targetPlantPos = null;
        worker.stopResting();
    }

    @Override
    public void stop() {
        worker.getNavigation().stop();
        targetPlantPos = null;
    }

    @Override
    public void tick() {
        if (!(worker.level() instanceof ServerLevel serverLevel)) return;

        if (scanCooldown > 0) scanCooldown--;
        if (restockCooldown > 0) restockCooldown--;
        if (idleCooldown > 0) idleCooldown--;

        // When resting, only scan periodically for planting spots or restock needs
        if (worker.isResting()) {
            if (scanCooldown <= 0) {
                scanCooldown = 60;
                if (!hasSaplings() && worker.getInputStoragePos() != null && restockCooldown <= 0) {
                    worker.stopResting();
                    return;
                }
                if (hasSaplings()) {
                    targetPlantPos = findPlantingSpot(serverLevel);
                    if (targetPlantPos != null) {
                        worker.stopResting();
                    }
                }
            }
            return;
        }

        // Priority 1: Restock saplings from input chest if inventory empty
        if (!hasSaplings() && worker.getInputStoragePos() != null && restockCooldown <= 0) {
            handleRestock(serverLevel);
            return;
        }

        // Priority 2: Go to target planting position
        if (targetPlantPos != null && hasSaplings()) {
            handlePlanting(serverLevel);
            return;
        }

        // Priority 3: Scan for planting spots
        if (hasSaplings() && scanCooldown <= 0) {
            targetPlantPos = findPlantingSpot(serverLevel);
            scanCooldown = 40;
            if (targetPlantPos != null) {
                LOGGER.debug("{} found planting spot at {}", worker.getCustomName(), targetPlantPos);
                return;
            }
        }

        // Priority 4: No work to do — go rest
        if (idleCooldown <= 0 && !worker.getNavigation().isInProgress()) {
            goToRestPosition(serverLevel);
            idleCooldown = 100;
        }
    }

    // --- Planting ---

    private void handlePlanting(ServerLevel level) {
        BlockPos pos = targetPlantPos;
        if (pos == null) return;

        // Validate the spot is still valid
        if (!isValidPlantingSpot(level, pos)) {
            targetPlantPos = null;
            return;
        }

        double dist = worker.distanceToSqr(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        if (dist > 4.0) {
            if (!worker.getNavigation().isInProgress()) {
                worker.getNavigation().moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 1.0);
            }
            return;
        }

        // Plant the sapling
        worker.getNavigation().stop();
        worker.getLookControl().setLookAt(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);

        ItemStack sapling = findSapling();
        if (sapling.isEmpty()) {
            targetPlantPos = null;
            return;
        }

        if (sapling.getItem() instanceof BlockItem blockItem) {
            Block block = blockItem.getBlock();
            if (block instanceof SaplingBlock) {
                level.setBlock(pos, block.defaultBlockState(), 3);
                sapling.shrink(1);
                LOGGER.debug("{} planted sapling at {}", worker.getCustomName(), pos);
            }
        }

        targetPlantPos = null;
        scanCooldown = 20;
    }

    // --- Scanning for planting spots ---

    @Nullable
    private BlockPos findPlantingSpot(ServerLevel level) {
        BlockPos heartPos = worker.getHomeHeartPos();
        if (heartPos == null) return null;

        BlockPos workerPos = worker.blockPosition();
        BlockPos closest = null;
        double closestDist = Double.MAX_VALUE;

        if (worker.hasWorkArea()) {
            for (long cell : worker.getWorkArea()) {
                int worldX = WorkerEntity.decodeColumnX(cell);
                int worldZ = WorkerEntity.decodeColumnZ(cell);
                int surfaceY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, worldX, worldZ);
                BlockPos pos = new BlockPos(worldX, surfaceY, worldZ);

                if (isValidPlantingSpot(level, pos)) {
                    double dist = workerPos.distSqr(pos);
                    if (dist < closestDist) {
                        closestDist = dist;
                        closest = pos;
                    }
                }
            }
        } else {
            BlockEntity hbe = level.getBlockEntity(heartPos);
            if (!(hbe instanceof CityHeartBlockEntity heart)) return null;

            int minX = heart.getRangeMinX();
            int minZ = heart.getRangeMinZ();
            int maxX = heart.getRangeMaxX();
            int maxZ = heart.getRangeMaxZ();

            for (int worldX = minX; worldX < maxX; worldX++) {
                for (int worldZ = minZ; worldZ < maxZ; worldZ++) {
                    int surfaceY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, worldX, worldZ);
                    BlockPos pos = new BlockPos(worldX, surfaceY, worldZ);

                    if (isValidPlantingSpot(level, pos)) {
                        double dist = workerPos.distSqr(pos);
                        if (dist < closestDist) {
                            closestDist = dist;
                            closest = pos;
                        }
                    }
                }
            }
        }

        return closest;
    }

    private boolean isValidPlantingSpot(ServerLevel level, BlockPos pos) {
        // Must be air at pos
        if (!level.getBlockState(pos).isAir()) return false;

        // Must have plantable ground below (dirt/grass)
        BlockState below = level.getBlockState(pos.below());
        if (!below.is(BlockTags.DIRT)) return false;

        // Must maintain minimum spacing from existing saplings and trees
        for (int dx = -MIN_SPACING; dx <= MIN_SPACING; dx++) {
            for (int dz = -MIN_SPACING; dz <= MIN_SPACING; dz++) {
                if (dx == 0 && dz == 0) continue;
                if (Math.abs(dx) + Math.abs(dz) > MIN_SPACING + 1) continue;

                BlockPos check = new BlockPos(pos.getX() + dx, pos.getY(), pos.getZ() + dz);
                // Check at surface level and a few blocks up/down
                for (int dy = -2; dy <= 2; dy++) {
                    BlockState state = level.getBlockState(check.offset(0, dy, 0));
                    if (state.is(BlockTags.LOGS) || state.is(BlockTags.SAPLINGS)) {
                        return false;
                    }
                }
            }
        }

        return true;
    }

    // --- Restocking from input chest ---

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

        // Take saplings from the chest
        var inv = worker.getInventory();
        int taken = 0;
        for (int slot = 0; slot < handler.getSlots() && taken < 16; slot++) {
            ItemStack inSlot = handler.getStackInSlot(slot);
            if (isSapling(inSlot)) {
                int toTake = Math.min(inSlot.getCount(), 16 - taken);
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

    // --- Rest position (same pattern as LogGoal) ---

    private void goToRestPosition(ServerLevel level) {
        if (worker.isResting()) return;

        BlockPos restPos = worker.getRestPosition();
        int standY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                restPos.getX(), restPos.getZ());

        double dist = worker.distanceToSqr(restPos.getX() + 0.5, standY, restPos.getZ() + 0.5);
        if (dist > 4.0) {
            worker.getNavigation().moveTo(restPos.getX() + 0.5, standY, restPos.getZ() + 0.5, 1.0);
        } else {
            worker.startResting();
        }
    }

    // --- Helpers ---

    private boolean hasSaplings() {
        var inv = worker.getInventory();
        for (int i = 0; i < WorkerEntity.INVENTORY_SIZE; i++) {
            if (isSapling(inv.getStackInSlot(i))) return true;
        }
        return false;
    }

    private ItemStack findSapling() {
        var inv = worker.getInventory();
        for (int i = 0; i < WorkerEntity.INVENTORY_SIZE; i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (isSapling(stack)) return stack;
        }
        return ItemStack.EMPTY;
    }

    private static boolean isSapling(ItemStack stack) {
        if (stack.isEmpty()) return false;
        return stack.getItem() instanceof BlockItem bi && bi.getBlock() instanceof SaplingBlock;
    }

}
