package com.cris.modworkers.worker.ai;

import com.cris.modworkers.blockentity.CityHeartBlockEntity;
import com.cris.modworkers.entity.WorkerEntity;
import com.cris.modworkers.worker.WorkerJob;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

public class LogGoal extends Goal {

    private static final Logger LOGGER = LogUtils.getLogger();
    // Chop time calculated dynamically based on tool

    private final WorkerEntity worker;
    private int scanCooldown;
    private int depositCooldown;
    private int pickupCooldown;
    private int idleCooldown;
    private int approachTimer;
    private double approachLastX, approachLastZ;
    private int stuckTimer;
    private final java.util.Set<BlockPos> skippedTrees = new java.util.HashSet<>();
    @Nullable private BlockPos targetTree;
    @Nullable private BlockPos lastChopPos;
    private int pickupPhaseTimer;
    private boolean depositingTrip;
    private int chopTimer;
    private boolean chopping;

    public LogGoal(WorkerEntity worker) {
        this.worker = worker;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (worker.getWorkerJob() != WorkerJob.LOGGER) return false;
        if (worker.getHomeHeartPos() == null) return false;
        if (findAxe().isEmpty()) return false;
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
        pickupCooldown = 0;
        idleCooldown = 0;
        targetTree = null;
        worker.stopResting();
    }

    @Override
    public void stop() {
        worker.getNavigation().stop();
        targetTree = null;
    }

    @Override
    public void tick() {
        if (!(worker.level() instanceof ServerLevel serverLevel)) return;

        if (depositCooldown > 0) depositCooldown--;
        if (scanCooldown > 0) scanCooldown--;
        if (pickupCooldown > 0) pickupCooldown--;
        if (idleCooldown > 0) idleCooldown--;


        // When resting, only scan periodically for new trees
        if (worker.isResting()) {
            if (scanCooldown <= 0) {
                scanCooldown = 60;
                targetTree = findNearestTreeInRange(serverLevel);
                if (targetTree != null) {
                    worker.stopResting();
                }
            }
            return;
        }

        // Priority 0.5: Pickup phase after chopping — walk around collecting drops
        if (lastChopPos != null && pickupPhaseTimer > 0) {
            pickupPhaseTimer--;
            collectDropsAroundPos(serverLevel, lastChopPos);
            if (pickupPhaseTimer <= 0) {
                lastChopPos = null;
                scanCooldown = 0;
            }
            return;
        }

        // Priority 1: Committed deposit trip — keep going until done
        if (depositingTrip) {
            handleDeposit(serverLevel);
            return;
        }

        // Priority 2: Deposit when inventory full
        if (!worker.hasInventorySpace() && worker.getOutputStoragePos() != null && depositCooldown <= 0) {
            depositingTrip = true;
            handleDeposit(serverLevel);
            return;
        }

        // Priority 3: Pick up nearby items OR walk to distant items
        if (pickupCooldown <= 0) {
            int pickedUp = tryPickupNearbyItems(serverLevel);
            if (pickedUp > 0) {
                pickupCooldown = 5;
                return;
            }
            if (pickedUp == -1 && worker.getOutputStoragePos() != null && depositCooldown <= 0) {
                depositingTrip = true;
                handleDeposit(serverLevel);
                return;
            }
            ItemEntity nearestItem = findNearestItem(serverLevel, 16);
            if (nearestItem != null) {
                worker.getNavigation().moveTo(nearestItem.getX(), nearestItem.getY(), nearestItem.getZ(), 1.0);
                pickupCooldown = 20;
                return;
            }
        }

        // Priority 3: Go to target tree
        if (targetTree != null) {
            approachTimer++;
            if (!isValidTreeBase(serverLevel, targetTree) || approachTimer > 200) {
                if (approachTimer > 200 && targetTree != null) {
                    skippedTrees.add(targetTree);
                }
                targetTree = null;
                approachTimer = 0;
                goToRestPosition(serverLevel);
                idleCooldown = 200;
            } else {
                handleApproachTree(serverLevel);
                return;
            }
        }

        // Priority 4: Scan for trees within City Heart range
        if (scanCooldown <= 0) {
            targetTree = findNearestTreeInRange(serverLevel);
            scanCooldown = 60;
            if (targetTree != null) {
                approachTimer = 0;
                stuckTimer = 0;
                approachLastX = worker.getX();
                approachLastZ = worker.getZ();
                return;
            }
        }

        // Priority 5: No trees found — go rest at base
        if (idleCooldown <= 0 && !worker.getNavigation().isInProgress()) {
            goToRestPosition(serverLevel);
            idleCooldown = 100;
        }
    }

    // --- Chopping (BFS flood-fill like FallingTree) ---

    private void handleApproachTree(ServerLevel serverLevel) {
        BlockPos basePos = targetTree;

        // Distance to the TREE itself (XZ only)
        double distToTree = Math.sqrt(
                Math.pow(worker.getX() - (basePos.getX() + 0.5), 2) +
                Math.pow(worker.getZ() - (basePos.getZ() + 0.5), 2));

        // Close enough to chop
        if (distToTree <= 6.0) {
            worker.getNavigation().stop();
            worker.getLookControl().setLookAt(basePos.getX() + 0.5, basePos.getY() + 1, basePos.getZ() + 0.5);

            // Start chopping the base block (real break time)
            if (!chopping) {
                chopping = true;
                chopTimer = calculateBreakTime(serverLevel, basePos);
                serverLevel.destroyBlockProgress(worker.getId(), basePos, 0);
            }

            chopTimer--;

            // Show break progress (0-9 stages)
            int progress = (int) ((1.0 - (double) chopTimer / Math.max(1, calculateBreakTime(serverLevel, basePos))) * 9);
            serverLevel.destroyBlockProgress(worker.getId(), basePos, Math.min(progress, 9));

            // Swing arm periodically
            if (chopTimer % 5 == 0) {
                worker.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            }

            if (chopTimer > 0) return;

            // Base broken — fell the rest instantly
            serverLevel.destroyBlockProgress(worker.getId(), basePos, -1);
            chopping = false;

            List<BlockPos> allLogs = floodFillLogs(serverLevel, basePos);
            chopAllLogs(serverLevel, allLogs);
            destroyConnectedLeaves(serverLevel, allLogs);
            
            targetTree = null;
            approachTimer = 0;
            stuckTimer = 0;
            skippedTrees.clear();
            lastChopPos = basePos;
            pickupPhaseTimer = 100;
            scanCooldown = 20;
            return;
        }

        // Reset chopping state if moved away
        if (chopping) {
            chopping = false;
            chopTimer = 0;
        }

        // Not close enough — navigate directly to tree
        double moveDist = worker.getX() - approachLastX;
        double moveDistZ = worker.getZ() - approachLastZ;
        if (moveDist * moveDist + moveDistZ * moveDistZ < 0.25) {
            stuckTimer++;
        } else {
            stuckTimer = 0;
            approachLastX = worker.getX();
            approachLastZ = worker.getZ();
        }

        if (stuckTimer > 60) {
            skippedTrees.add(targetTree);
            targetTree = null;
            approachTimer = 0;
            stuckTimer = 0;
            return;
        }

        if (approachTimer % 10 == 0) {
            breakLeavesInPath(serverLevel);
        }
        if (!worker.getNavigation().isInProgress()) {
            worker.getNavigation().moveTo(basePos.getX() + 0.5, basePos.getY(), basePos.getZ() + 0.5, 1.0);
        }
    }

    private static final int MAX_TREE_BLOCKS = 300;

    private List<BlockPos> floodFillLogs(ServerLevel level, BlockPos start) {
        List<BlockPos> logs = new ArrayList<>();
        java.util.Set<BlockPos> visited = new java.util.HashSet<>();
        java.util.Queue<BlockPos> queue = new java.util.LinkedList<>();

        queue.add(start);
        visited.add(start);

        while (!queue.isEmpty() && logs.size() < MAX_TREE_BLOCKS) {
            BlockPos current = queue.poll();
            if (level.getBlockState(current).is(BlockTags.LOGS)) {
                logs.add(current);
                // Check all 26 neighbors (cardinal + diagonal)
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            if (dx == 0 && dy == 0 && dz == 0) continue;
                            BlockPos neighbor = current.offset(dx, dy, dz);
                            if (!visited.contains(neighbor) && level.getBlockState(neighbor).is(BlockTags.LOGS)) {
                                visited.add(neighbor);
                                queue.add(neighbor);
                            }
                        }
                    }
                }
            }
        }
        return logs;
    }

    private void chopAllLogs(ServerLevel level, List<BlockPos> logs) {
        ItemStack axe = findAxe();
        for (BlockPos logPos : logs) {
            BlockState state = level.getBlockState(logPos);
            if (!state.is(BlockTags.LOGS)) continue;

            Block.dropResources(state, level, logPos);
            level.destroyBlock(logPos, false);

            if (axe.isDamageableItem()) {
                axe.setDamageValue(axe.getDamageValue() + 1);
                if (axe.getDamageValue() >= axe.getMaxDamage()) {
                    worker.getInventory().setStackInSlot(0, ItemStack.EMPTY);
                    worker.logAlert("tool_broke", "axe");
                    return;
                }
            }
        }
    }

    private void destroyConnectedLeaves(ServerLevel level, List<BlockPos> logPositions) {
        java.util.Set<BlockPos> visited = new java.util.HashSet<>(logPositions);
        java.util.Queue<BlockPos> queue = new java.util.LinkedList<>();

        // Seed: all leaf blocks adjacent to any broken log
        for (BlockPos log : logPositions) {
            for (Direction dir : Direction.values()) {
                BlockPos neighbor = log.relative(dir);
                if (visited.add(neighbor)) {
                    BlockState state = level.getBlockState(neighbor);
                    if (state.getBlock() instanceof LeavesBlock && !state.getValue(LeavesBlock.PERSISTENT)) {
                        queue.add(neighbor);
                    }
                }
            }
        }

        // BFS: destroy leaves and spread to adjacent leaves
        // Stop spreading if a leaf is adjacent to a REMAINING log (another tree)
        int destroyed = 0;
        while (!queue.isEmpty() && destroyed < 2000) {
            BlockPos current = queue.poll();
            BlockState state = level.getBlockState(current);
            if (!(state.getBlock() instanceof LeavesBlock)) continue;
            if (state.getValue(LeavesBlock.PERSISTENT)) continue;

            // Check if this leaf is still connected to a living log (not one we broke)
            if (hasAdjacentLivingLog(level, current, logPositions)) continue;

            Block.dropResources(state, level, current);
            level.destroyBlock(current, false);
            destroyed++;

            // Spread to adjacent leaves
            for (Direction dir : Direction.values()) {
                BlockPos neighbor = current.relative(dir);
                if (visited.add(neighbor)) {
                    BlockState nState = level.getBlockState(neighbor);
                    if (nState.getBlock() instanceof LeavesBlock && !nState.getValue(LeavesBlock.PERSISTENT)) {
                        queue.add(neighbor);
                    }
                }
            }
        }
    }

    private boolean hasAdjacentLivingLog(ServerLevel level, BlockPos leafPos, List<BlockPos> brokenLogs) {
        for (Direction dir : Direction.values()) {
            BlockPos neighbor = leafPos.relative(dir);
            if (level.getBlockState(neighbor).is(BlockTags.LOGS) && !brokenLogs.contains(neighbor)) {
                return true;
            }
        }
        return false;
    }

    // --- Tree finding (constrained to City Heart range) ---

    @Nullable
    private BlockPos findNearestTreeInRange(ServerLevel level) {
        BlockPos heartPos = worker.getHomeHeartPos();
        if (heartPos == null) return null;

        BlockPos workerPos = worker.blockPosition();
        BlockPos closest = null;
        double closestDist = Double.MAX_VALUE;
        int baseY = workerPos.getY();

        if (worker.hasWorkArea()) {
            // ONLY search within the painted area — nothing else exists for this worker
            for (long cell : worker.getWorkArea()) {
                int worldX = WorkerEntity.decodeColumnX(cell);
                int worldZ = WorkerEntity.decodeColumnZ(cell);
                for (int y = baseY - 10; y <= baseY + 20; y++) {
                    BlockPos pos = new BlockPos(worldX, y, worldZ);
                    if (isValidTreeBase(level, pos) && !skippedTrees.contains(pos)) {
                        double dist = workerPos.distSqr(pos);
                        if (dist < closestDist) {
                            closestDist = dist;
                            closest = pos;
                        }
                    }
                }
            }
        } else {
            // No area: search within heart chunk range
            BlockEntity hbe = level.getBlockEntity(heartPos);
            if (!(hbe instanceof CityHeartBlockEntity heart)) return null;

            int minX = heart.getRangeMinX();
            int minZ = heart.getRangeMinZ();
            int maxX = heart.getRangeMaxX();
            int maxZ = heart.getRangeMaxZ();

            for (int worldX = minX; worldX < maxX; worldX++) {
                for (int worldZ = minZ; worldZ < maxZ; worldZ++) {
                    for (int y = baseY - 10; y <= baseY + 20; y++) {
                        BlockPos pos = new BlockPos(worldX, y, worldZ);
                        if (isValidTreeBase(level, pos)) {
                            double dist = workerPos.distSqr(pos);
                            if (dist < closestDist) {
                                closestDist = dist;
                                closest = pos;
                            }
                        }
                    }
                }
            }
        }

        return closest;
    }

    private void goToRestPosition(ServerLevel level) {
        if (worker.isResting()) return;

        BlockPos restPos = worker.getRestPosition();
        int standY = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                restPos.getX(), restPos.getZ());

        double dist = worker.distanceToSqr(restPos.getX() + 0.5, standY, restPos.getZ() + 0.5);
        if (dist > 4.0) {
            worker.getNavigation().moveTo(restPos.getX() + 0.5, standY, restPos.getZ() + 0.5, 1.0);
        } else {
            worker.startResting();
        }
    }

    private int calculateBreakTime(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        ItemStack axe = findAxe();
        float destroySpeed = state.getDestroySpeed(level, pos);
        if (destroySpeed < 0) return 200; // unbreakable

        float toolSpeed = axe.getDestroySpeed(state);
        if (toolSpeed > 1.0f) {
            // Formula: ticks = ceil(destroySpeed * 30 / toolSpeed)
            // Vanilla formula: damage per tick = toolSpeed / (destroySpeed * 30)
            // Ticks to break = 1 / damagePerTick = destroySpeed * 30 / toolSpeed
            int ticks = (int) Math.ceil(destroySpeed * 30.0f / toolSpeed);
            return Math.max(ticks, 2);
        }
        // No proper tool: very slow
        return (int) (destroySpeed * 150);
    }

    // --- Helpers ---


    private void breakLeavesInPath(ServerLevel level) {
        BlockPos workerPos = worker.blockPosition();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dy = 0; dy <= 1; dy++) {
                    BlockPos check = workerPos.offset(dx, dy, dz);
                    BlockState state = level.getBlockState(check);
                    if (state.getBlock() instanceof LeavesBlock) {
                        Block.dropResources(state, level, check);
                        level.destroyBlock(check, false);
                    }
                }
            }
        }
    }

    private boolean isValidTreeBase(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!state.is(BlockTags.LOGS)) return false;

        // Must be the lowest log: block below is NOT a log
        BlockState below = level.getBlockState(pos.below());
        if (below.is(BlockTags.LOGS)) return false;

        // Any log that is the base of its column is valid — chop it
        return true;
    }

    private boolean hasAdjacentLeaves(ServerLevel level, BlockPos pos) {
        for (Direction dir : Direction.values()) {
            if (level.getBlockState(pos.relative(dir)).is(BlockTags.LEAVES)) {
                return true;
            }
        }
        return false;
    }

    private ItemStack findAxe() {
        var inv = worker.getInventory();
        ItemStack tool = inv.getStackInSlot(WorkerEntity.TOOL_SLOT);
        if (tool.getItem() instanceof AxeItem) return tool;
        // Check spare slot first, then inventory
        ItemStack spare = inv.getStackInSlot(WorkerEntity.SECONDARY_SLOT);
        if (spare.getItem() instanceof AxeItem) {
            inv.setStackInSlot(WorkerEntity.SECONDARY_SLOT, inv.getStackInSlot(WorkerEntity.TOOL_SLOT));
            inv.setStackInSlot(WorkerEntity.TOOL_SLOT, spare);
            return spare;
        }
        for (int i = 2; i < WorkerEntity.INVENTORY_SIZE; i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (stack.getItem() instanceof AxeItem) {
                inv.setStackInSlot(i, inv.getStackInSlot(WorkerEntity.TOOL_SLOT));
                inv.setStackInSlot(WorkerEntity.TOOL_SLOT, stack);
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    private void collectDropsAroundPos(ServerLevel level, BlockPos chopPos) {
        // Find nearest item on ground in a wide radius
        List<ItemEntity> items = level.getEntitiesOfClass(ItemEntity.class,
                new AABB(chopPos).inflate(8));
        if (items.isEmpty() || !worker.hasInventorySpace()) {
            pickupPhaseTimer = 0;
            return;
        }

        // Pick up items within reach
        tryPickupNearbyItems(level);

        // Walk toward nearest item not in reach
        ItemEntity closest = null;
        double closestDist = Double.MAX_VALUE;
        for (ItemEntity item : items) {
            double dist = worker.distanceToSqr(item);
            if (dist > 4.0 && dist < closestDist) {
                closestDist = dist;
                closest = item;
            }
        }
        if (closest != null && !worker.getNavigation().isInProgress()) {
            worker.getNavigation().moveTo(closest.getX(), closest.getY(), closest.getZ(), 1.0);
        }
    }

    @Nullable
    private ItemEntity findNearestItem(ServerLevel level, int radius) {
        List<ItemEntity> items = level.getEntitiesOfClass(ItemEntity.class,
                new AABB(worker.blockPosition()).inflate(radius));
        ItemEntity nearest = null;
        double nearestDist = Double.MAX_VALUE;
        for (ItemEntity item : items) {
            double dist = worker.distanceToSqr(item);
            if (dist < nearestDist) {
                nearestDist = dist;
                nearest = item;
            }
        }
        return nearest;
    }

    /**
     * @return >0 if picked up items, 0 if no items nearby, -1 if items nearby but can't fit
     */
    private int tryPickupNearbyItems(ServerLevel level) {
        List<ItemEntity> items = level.getEntitiesOfClass(ItemEntity.class,
                new AABB(worker.blockPosition()).inflate(4));
        if (items.isEmpty()) return 0;

        int pickedCount = 0;
        boolean failedAny = false;
        for (ItemEntity itemEntity : items) {
            ItemStack toPickup = itemEntity.getItem();
            ItemStack remaining = worker.addItemToInventory(toPickup.copy());
            if (remaining.isEmpty()) {
                itemEntity.discard();
                pickedCount++;
            } else if (remaining.getCount() < toPickup.getCount()) {
                itemEntity.setItem(remaining);
                pickedCount++;
            } else {
                failedAny = true;
            }
        }
        if (pickedCount > 0) return pickedCount;
        if (failedAny) return -1;
        return 0;
    }

    private void handleDeposit(ServerLevel level) {
        BlockPos storagePos = worker.getOutputStoragePos();
        if (storagePos == null || !worker.hasItemsInInventory()) return;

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
        for (int i = 0; i < WorkerEntity.INVENTORY_SIZE; i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (stack.isEmpty() || stack.getItem() instanceof AxeItem) continue;
            ItemStack remaining = stack.copy();
            for (int slot = 0; slot < handler.getSlots() && !remaining.isEmpty(); slot++) {
                remaining = handler.insertItem(slot, remaining, false);
            }
            inv.setStackInSlot(i, remaining);
        }
        depositCooldown = 60;
        depositingTrip = false;
    }
}
