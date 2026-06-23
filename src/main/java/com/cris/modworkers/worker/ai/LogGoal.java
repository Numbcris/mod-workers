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
    private int wanderCooldown;
    private int noTreeLogCooldown;
    @Nullable private BlockPos targetTree;
    @Nullable private BlockPos lastChopPos;
    private int pickupPhaseTimer;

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
        wanderCooldown = 0;
        noTreeLogCooldown = 0;
        targetTree = null;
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
        if (wanderCooldown > 0) wanderCooldown--;

        // HARD CONSTRAINT: if outside range, drop everything and walk back
        if (isOutsideRange(serverLevel)) {
            targetTree = null;
            worker.getNavigation().stop();
            BlockPos heartPos = worker.getHomeHeartPos();
            if (heartPos != null) {
                worker.getNavigation().moveTo(heartPos.getX() + 0.5, heartPos.getY(), heartPos.getZ() + 0.5, 1.0);
            }
            return;
        }

        // Priority 0.5: Pickup phase after chopping — walk around collecting drops
        if (lastChopPos != null && pickupPhaseTimer > 0) {
            pickupPhaseTimer--;
            collectDropsAroundPos(serverLevel, lastChopPos);
            if (pickupPhaseTimer <= 0) {
                lastChopPos = null;
            }
            return;
        }

        // Priority 1: Deposit when inventory full
        if (!worker.hasInventorySpace() && worker.getOutputStoragePos() != null && depositCooldown <= 0) {
            handleDeposit(serverLevel);
            return;
        }

        // Priority 2: Pick up nearby items (always, not just after chop)
        if (worker.hasInventorySpace() && pickupCooldown <= 0) {
            if (pickupNearbyItems(serverLevel)) {
                pickupCooldown = 5;
                return;
            }
        }

        // Priority 3: Go to target tree
        if (targetTree != null) {
            if (!isValidTreeBase(serverLevel, targetTree)) {
                targetTree = null;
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
                LOGGER.debug("{} found tree at {}", worker.getCustomName(), targetTree);
                return;
            }
        }

        // Priority 5: No trees found — patrol the area
        if (wanderCooldown <= 0 && !worker.getNavigation().isInProgress()) {
            patrolArea(serverLevel);
            wanderCooldown = 120;
        }
    }

    // --- Chopping (BFS flood-fill like FallingTree) ---

    private void handleApproachTree(ServerLevel serverLevel) {
        BlockPos basePos = targetTree;
        // Navigate to ground level below/beside the tree
        BlockPos groundPos = findGroundApproach(serverLevel, basePos);
        double distXZ = Math.sqrt(
                Math.pow(worker.getX() - (groundPos.getX() + 0.5), 2) +
                Math.pow(worker.getZ() - (groundPos.getZ() + 0.5), 2));

        if (distXZ > 2.5) {
            breakLeavesInPath(serverLevel);
            worker.getNavigation().moveTo(groundPos.getX() + 0.5, groundPos.getY(), groundPos.getZ() + 0.5, 0.7);
            return;
        }

        // Chop entire tree at once (BFS) then wait break-time before next scan
        worker.getNavigation().stop();
        worker.getLookControl().setLookAt(basePos.getX() + 0.5, basePos.getY() + 1, basePos.getZ() + 0.5);

        List<BlockPos> allLogs = floodFillLogs(serverLevel, basePos);
        LOGGER.debug("{} chopping {} logs at {}", worker.getCustomName(), allLogs.size(), basePos);

        chopAllLogs(serverLevel, allLogs);
        destroyConnectedLeaves(serverLevel, allLogs);

        targetTree = null;
        lastChopPos = basePos;
        pickupPhaseTimer = 100; // ~5 seconds to collect drops
        scanCooldown = 120;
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

        int halfRange = getHeartHalfRange(level, heartPos);
        BlockPos workerPos = worker.blockPosition();
        BlockPos closest = null;
        double closestDist = Double.MAX_VALUE;

        int step = halfRange > 60 ? 2 : 1;
        int baseY = heartPos.getY();

        debugLogCounter = 0;
        LOGGER.debug("{} scanning for trees: heart={} halfRange={} baseY={} workerAt={}",
                worker.getCustomName(), heartPos, halfRange, baseY, workerPos);

        for (int x = -halfRange; x <= halfRange; x += step) {
            for (int z = -halfRange; z <= halfRange; z += step) {
                int worldX = heartPos.getX() + x;
                int worldZ = heartPos.getZ() + z;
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

        if (closest != null) {
            LOGGER.debug("{} scan found tree at {} (dist={})", worker.getCustomName(), closest, (int)Math.sqrt(closestDist));
        } else {
            LOGGER.debug("{} scan found NO trees in range (heart={} halfRange={})", worker.getCustomName(), heartPos, halfRange);
        }
        return closest;
    }

    private boolean isWithinHeartRange(BlockPos pos, BlockPos heartPos, int halfRange) {
        return Math.abs(pos.getX() - heartPos.getX()) <= halfRange
                && Math.abs(pos.getZ() - heartPos.getZ()) <= halfRange;
    }

    private boolean isOutsideRange(ServerLevel level) {
        BlockPos heartPos = worker.getHomeHeartPos();
        if (heartPos == null) return false;
        int halfRange = getHeartHalfRange(level, heartPos) + 5; // small buffer
        BlockPos workerPos = worker.blockPosition();
        return Math.abs(workerPos.getX() - heartPos.getX()) > halfRange
                || Math.abs(workerPos.getZ() - heartPos.getZ()) > halfRange;
    }

    private int getHeartHalfRange(ServerLevel level, BlockPos heartPos) {
        BlockEntity be = level.getBlockEntity(heartPos);
        if (be instanceof CityHeartBlockEntity heart) {
            // chunkRadius 3 = 3*16/2 = 24 blocks from center
            return heart.getChunkRadius() * 16 / 2;
        }
        return 24;
    }

    private int patrolIndex = 0;

    private void patrolArea(ServerLevel level) {
        BlockPos heartPos = worker.getHomeHeartPos();
        if (heartPos == null) return;
        int halfRange = getHeartHalfRange(level, heartPos);
        // Stay well INSIDE the range (80% of max)
        int range = (int)(halfRange * 0.8);

        int[][] offsets = {
                {range, 0}, {0, range}, {-range, 0}, {0, -range},
                {range/2, range/2}, {-range/2, range/2}, {-range/2, -range/2}, {range/2, -range/2},
                {0, 0} // return to heart
        };

        int[] offset = offsets[patrolIndex % offsets.length];
        patrolIndex++;

        int tx = heartPos.getX() + offset[0];
        int tz = heartPos.getZ() + offset[1];
        int ty = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, tx, tz);
        worker.getNavigation().moveTo(tx + 0.5, ty, tz + 0.5, 1.0);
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

    private BlockPos findGroundApproach(ServerLevel level, BlockPos treeBase) {
        // Find walkable ground directly below the tree
        int groundY = level.getHeight(
                net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                treeBase.getX(), treeBase.getZ());
        BlockPos below = new BlockPos(treeBase.getX(), groundY, treeBase.getZ());

        // Try adjacent positions at ground level
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            BlockPos side = below.relative(dir);
            int sideY = level.getHeight(
                    net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    side.getX(), side.getZ());
            BlockPos sideGround = new BlockPos(side.getX(), sideY, side.getZ());
            if (!level.getBlockState(sideGround).isSolid()) {
                return sideGround;
            }
        }
        return below;
    }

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

    private int debugLogCounter = 0;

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
        ItemStack tool = inv.getStackInSlot(0);
        if (tool.getItem() instanceof AxeItem) return tool;
        for (int i = 1; i < WorkerEntity.INVENTORY_SIZE; i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (stack.getItem() instanceof AxeItem) {
                inv.setStackInSlot(i, inv.getStackInSlot(0));
                inv.setStackInSlot(0, stack);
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
        pickupNearbyItems(level);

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

    private boolean pickupNearbyItems(ServerLevel level) {
        List<ItemEntity> items = level.getEntitiesOfClass(ItemEntity.class,
                new AABB(worker.blockPosition()).inflate(3));
        boolean pickedAny = false;
        for (ItemEntity itemEntity : items) {
            if (!worker.hasInventorySpace()) break;
            ItemStack remaining = worker.addItemToInventory(itemEntity.getItem().copy());
            if (remaining.isEmpty()) {
                itemEntity.discard();
                pickedAny = true;
            } else {
                itemEntity.setItem(remaining);
                pickedAny = true;
            }
        }
        return pickedAny;
    }

    private void handleDeposit(ServerLevel level) {
        BlockPos storagePos = worker.getOutputStoragePos();
        if (storagePos == null || !worker.hasItemsInInventory()) return;

        double dist = worker.distanceToSqr(storagePos.getX() + 0.5, storagePos.getY(), storagePos.getZ() + 0.5);
        if (dist > 4.0) {
            worker.getNavigation().moveTo(storagePos.getX() + 0.5, storagePos.getY(), storagePos.getZ() + 0.5, 0.7);
            return;
        }

        worker.getNavigation().stop();
        IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, storagePos, null);
        if (handler == null) {
            depositCooldown = 200;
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
    }
}
