package com.cris.modworkers.worker.ai;

import com.cris.modworkers.entity.WorkerEntity;
import com.cris.modworkers.worker.WorkerJob;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

public class LogGoal extends Goal {

    private static final Logger LOGGER = LogUtils.getLogger();
    private final WorkerEntity worker;
    private int scanCooldown;
    private int depositCooldown;
    @Nullable private BlockPos targetTree;
    private boolean isChopping;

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
        targetTree = null;
        isChopping = false;
    }

    @Override
    public void stop() {
        worker.getNavigation().stop();
        targetTree = null;
        isChopping = false;
    }

    @Override
    public void tick() {
        if (!(worker.level() instanceof ServerLevel serverLevel)) return;

        if (depositCooldown > 0) depositCooldown--;
        if (scanCooldown > 0) scanCooldown--;

        // Deposit when inventory full
        if (!worker.hasInventorySpace() && worker.getOutputStoragePos() != null && depositCooldown <= 0) {
            handleDeposit(serverLevel);
            return;
        }

        // If no target, scan for trees
        if (targetTree == null) {
            if (scanCooldown <= 0) {
                targetTree = findNearestTree(serverLevel);
                scanCooldown = 100;
                if (targetTree != null) {
                    LOGGER.debug("{} found tree at {}", worker.getCustomName(), targetTree);
                }
            }
            return;
        }

        // Verify target still valid
        if (!isValidTreeBase(serverLevel, targetTree)) {
            targetTree = null;
            return;
        }

        // Walk to tree
        double dist = worker.distanceToSqr(targetTree.getX() + 0.5, targetTree.getY(), targetTree.getZ() + 0.5);
        if (dist > 4.0) {
            worker.getNavigation().moveTo(targetTree.getX() + 0.5, targetTree.getY(), targetTree.getZ() + 0.5, 0.7);
            return;
        }

        // Chop!
        worker.getNavigation().stop();
        worker.getLookControl().setLookAt(targetTree.getX() + 0.5, targetTree.getY() + 1, targetTree.getZ() + 0.5);
        chopTree(serverLevel, targetTree);
        targetTree = null;
        scanCooldown = 40;
    }

    private void chopTree(ServerLevel level, BlockPos base) {
        ItemStack axe = findAxe();
        if (axe.isEmpty()) return;

        // Collect the full column of logs
        List<BlockPos> column = new ArrayList<>();
        BlockPos current = base;
        while (level.getBlockState(current).is(BlockTags.LOGS)) {
            column.add(current);
            current = current.above();
            if (column.size() > 30) break;
        }

        LOGGER.debug("{} chopping {} logs at {}", worker.getCustomName(), column.size(), base);

        // Break all logs and collect items
        for (BlockPos logPos : column) {
            BlockState state = level.getBlockState(logPos);
            if (!state.is(BlockTags.LOGS)) continue;

            // Drop items
            Block.dropResources(state, level, logPos);
            level.destroyBlock(logPos, false);

            // Damage axe
            if (axe.isDamageableItem()) {
                axe.setDamageValue(axe.getDamageValue() + 1);
                if (axe.getDamageValue() >= axe.getMaxDamage()) {
                    worker.getInventory().setStackInSlot(0, ItemStack.EMPTY);
                    break;
                }
            }
        }

        worker.swing(InteractionHand.MAIN_HAND, true);
    }

    @Nullable
    private BlockPos findNearestTree(ServerLevel level) {
        BlockPos workerPos = worker.blockPosition();
        int scanRadius = 16;
        BlockPos closest = null;
        double closestDist = Double.MAX_VALUE;

        for (int x = -scanRadius; x <= scanRadius; x++) {
            for (int z = -scanRadius; z <= scanRadius; z++) {
                for (int y = -4; y <= 10; y++) {
                    BlockPos pos = workerPos.offset(x, y, z);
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
        return closest;
    }

    private boolean isValidTreeBase(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!state.is(BlockTags.LOGS)) return false;

        // Must have solid ground below
        if (!level.getBlockState(pos.below()).isSolid()) return false;

        // Check column has leaves adjacent (confirms it's a real tree)
        BlockPos check = pos;
        while (level.getBlockState(check).is(BlockTags.LOGS)) {
            if (hasAdjacentLeaves(level, check)) return true;
            check = check.above();
            if (check.getY() - pos.getY() > 30) break;
        }
        return false;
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
