package com.cris.modworkers.worker.ai;

import com.cris.modworkers.entity.WorkerEntity;
import com.cris.modworkers.worker.WorkerJob;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.util.EnumSet;
import java.util.List;

public class MineGoal extends Goal {

    private static final Logger LOGGER = LogUtils.getLogger();

    private final WorkerEntity worker;
    private int depositCooldown;
    private int idleCooldown;
    private int mineTimer;
    private boolean depositingTrip;

    @Nullable private BlockPos currentTarget;

    public MineGoal(WorkerEntity worker) {
        this.worker = worker;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (worker.getWorkerJob() != WorkerJob.MINER) return false;
        if (worker.getHomeHeartPos() == null) return false;
        if (worker.getWorkTargetPos() == null) return false;
        if (findPickaxe().isEmpty()) return false;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void start() {
        depositCooldown = 0;
        idleCooldown = 0;
        mineTimer = 0;
        depositingTrip = false;
        currentTarget = null;
        worker.stopResting();
    }

    @Override
    public void stop() {
        worker.getNavigation().stop();
        currentTarget = null;
    }

    @Override
    public void tick() {
        if (!(worker.level() instanceof ServerLevel serverLevel)) return;

        if (depositCooldown > 0) depositCooldown--;
        if (idleCooldown > 0) idleCooldown--;

        // Resting: scan periodically
        if (worker.isResting()) {
            if (idleCooldown <= 0) {
                idleCooldown = 60;
                if (findPickaxe().isEmpty()) return;
                worker.stopResting();
                findNextTarget(serverLevel);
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

        // Priority 2: Mine current target
        if (currentTarget != null) {
            handleMining(serverLevel);
            return;
        }

        // Priority 3: Find next block to mine
        findNextTarget(serverLevel);
        if (currentTarget == null) {
            // Nothing to mine — rest
            if (idleCooldown <= 0 && !worker.getNavigation().isInProgress()) {
                goToRestPosition(serverLevel);
                idleCooldown = 100;
            }
        }
    }

    // --- Mining ---

    private void handleMining(ServerLevel level) {
        BlockPos pos = currentTarget;
        if (pos == null) return;

        BlockState state = level.getBlockState(pos);
        if (state.isAir() || state.getFluidState().is(Fluids.LAVA) || state.getFluidState().is(Fluids.FLOWING_LAVA)) {
            currentTarget = null;
            return;
        }

        double dist = Math.sqrt(worker.distanceToSqr(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5));
        if (dist > 5.0) {
            if (!worker.getNavigation().isInProgress()) {
                BlockPos navTarget = findAirNear(level, pos);
                worker.getNavigation().moveTo(navTarget.getX() + 0.5, navTarget.getY(), navTarget.getZ() + 0.5, 1.0);
            }
            return;
        }

        worker.getNavigation().stop();
        worker.getLookControl().setLookAt(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);

        // Break time
        if (mineTimer <= 0) {
            mineTimer = calculateBreakTime(level, pos);
            level.destroyBlockProgress(worker.getId(), pos, 0);
        }

        mineTimer--;

        int progress = (int) ((1.0 - (double) mineTimer / Math.max(1, calculateBreakTime(level, pos))) * 9);
        level.destroyBlockProgress(worker.getId(), pos, Math.min(progress, 9));

        if (mineTimer % 5 == 0) {
            worker.swing(InteractionHand.MAIN_HAND);
        }

        if (mineTimer > 0) return;

        // Block broken
        level.destroyBlockProgress(worker.getId(), pos, -1);

        ItemStack pickForDrops = findPickaxe();
        List<ItemStack> drops = Block.getDrops(state, level, pos, null, worker, pickForDrops);
        level.destroyBlock(pos, false);
        for (ItemStack drop : drops) {
            worker.addItemToInventory(drop);
        }

        // Damage pickaxe
        ItemStack pick = findPickaxe();
        if (pick.isDamageableItem()) {
            pick.setDamageValue(pick.getDamageValue() + 1);
            if (pick.getDamageValue() >= pick.getMaxDamage()) {
                worker.getInventory().setStackInSlot(WorkerEntity.TOOL_SLOT, ItemStack.EMPTY);
            }
        }

        // Fill floor hole and place torch — only at walking level
        BlockPos bannerP = worker.getWorkTargetPos();
        if (bannerP != null) {
            int floorY = bannerP.getY();

            // Fill hole below walking level
            BlockPos floorBelow = new BlockPos(pos.getX(), floorY - 1, pos.getZ());
            if (level.getBlockState(floorBelow).isAir() || level.getFluidState(floorBelow).is(Fluids.LAVA)) {
                placeFiller(level, floorBelow);
            }

            // Place torch if dark and no torch nearby
            BlockPos torchPos = new BlockPos(pos.getX(), floorY, pos.getZ());
            if (level.getMaxLocalRawBrightness(torchPos) < 8
                    && level.getBlockState(torchPos).isAir()
                    && level.getBlockState(torchPos.below()).isSolid()
                    && !hasTorchNearby(level, torchPos, 6)) {
                level.setBlock(torchPos, Blocks.TORCH.defaultBlockState(), 3);
            }
        }

        currentTarget = null;
        LOGGER.info("{} mined block at {}", worker.getCustomName(), pos);
    }

    // --- Target finding (scan area for nearest minable block) ---

    private void findNextTarget(ServerLevel level) {
        BlockPos bannerPos = worker.getWorkTargetPos();
        if (bannerPos == null) return;

        int baseY = bannerPos.getY();
        BlockPos workerPos = worker.blockPosition();
        BlockPos closest = null;
        double closestDist = Double.MAX_VALUE;

        if (worker.hasWorkArea()) {
            // Scan only within painted area
            for (long cell : worker.getWorkArea()) {
                int wx = WorkerEntity.decodeColumnX(cell);
                int wz = WorkerEntity.decodeColumnZ(cell);
                BlockPos found = findMinableInColumn(level, wx, wz, baseY, workerPos);
                if (found != null) {
                    double dist = workerPos.distSqr(found);
                    if (dist < closestDist) {
                        closestDist = dist;
                        closest = found;
                    }
                }
            }
        } else {
            // Scan entire heart range
            BlockPos heartPos = worker.getHomeHeartPos();
            if (heartPos == null) return;
            net.minecraft.world.level.block.entity.BlockEntity hbe = level.getBlockEntity(heartPos);
            if (!(hbe instanceof com.cris.modworkers.blockentity.CityHeartBlockEntity heart)) return;

            int minX = heart.getRangeMinX();
            int minZ = heart.getRangeMinZ();
            int maxX = heart.getRangeMaxX();
            int maxZ = heart.getRangeMaxZ();

            for (int x = minX; x < maxX; x++) {
                for (int z = minZ; z < maxZ; z++) {
                    BlockPos found = findMinableInColumn(level, x, z, baseY, workerPos);
                    if (found != null) {
                        double dist = workerPos.distSqr(found);
                        if (dist < closestDist) {
                            closestDist = dist;
                            closest = found;
                        }
                    }
                }
            }
        }

        if (closest != null) {
            currentTarget = closest;
            mineTimer = 0;
        }
    }

    @Nullable
    private BlockPos findMinableInColumn(ServerLevel level, int x, int z, int baseY, BlockPos workerPos) {
        for (int dy = 0; dy < 3; dy++) {
            BlockPos pos = new BlockPos(x, baseY + dy, z);
            BlockState state = level.getBlockState(pos);

            if (state.isAir()) continue;
            if (state.getBlock() == Blocks.BEDROCK) continue;
            if (state.getBlock() == Blocks.TORCH || state.getBlock() == Blocks.WALL_TORCH) continue;
            if (state.getLightEmission(level, pos) > 0) continue;
            if (state.getFluidState().is(Fluids.LAVA) || state.getFluidState().is(Fluids.FLOWING_LAVA)) continue;
            if (hasAdjacentLava(level, pos)) continue;
            // Skip player-placed functional blocks
            if (level.getBlockEntity(pos) != null) continue;

            return pos;
        }

        return null;
    }

    private BlockPos findAirNear(ServerLevel level, BlockPos target) {
        BlockPos bannerP = worker.getWorkTargetPos();
        int walkY = bannerP != null ? bannerP.getY() : target.getY();
        // Search for nearest air block at walking level near the target
        for (int r = 1; r <= 3; r++) {
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                BlockPos check = new BlockPos(target.getX() + dir.getStepX() * r, walkY, target.getZ() + dir.getStepZ() * r);
                if (level.getBlockState(check).isAir() && level.getBlockState(check.below()).isSolid()) {
                    return check;
                }
            }
        }
        return new BlockPos(target.getX(), walkY, target.getZ());
    }

    private boolean hasTorchNearby(ServerLevel level, BlockPos pos, int radius) {
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                BlockState state = level.getBlockState(new BlockPos(pos.getX() + dx, pos.getY(), pos.getZ() + dz));
                if (state.getBlock() == Blocks.TORCH || state.getBlock() == Blocks.WALL_TORCH) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean hasAdjacentLava(ServerLevel level, BlockPos pos) {
        for (Direction dir : Direction.values()) {
            BlockPos neighbor = pos.relative(dir);
            if (level.getFluidState(neighbor).is(Fluids.LAVA) || level.getFluidState(neighbor).is(Fluids.FLOWING_LAVA)) {
                return true;
            }
        }
        return false;
    }

    // --- Fill holes ---

    private void placeFiller(ServerLevel level, BlockPos pos) {
        var inv = worker.getInventory();
        // Use from secondary slot first
        ItemStack filler = inv.getStackInSlot(WorkerEntity.SECONDARY_SLOT);
        if (filler.getItem() instanceof BlockItem bi) {
            level.setBlock(pos, bi.getBlock().defaultBlockState(), 3);
            filler.shrink(1);
            return;
        }
        // Search inventory for any solid block
        for (int i = 2; i < WorkerEntity.INVENTORY_SIZE; i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (stack.getItem() instanceof BlockItem bi2 && bi2.getBlock().defaultBlockState().isSolid()) {
                level.setBlock(pos, bi2.getBlock().defaultBlockState(), 3);
                stack.shrink(1);
                if (stack.isEmpty()) inv.setStackInSlot(i, ItemStack.EMPTY);
                return;
            }
        }
    }

    // --- Deposit ---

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

    // --- Rest ---

    private void goToRestPosition(ServerLevel level) {
        if (worker.isResting()) return;

        BlockPos restPos = worker.getRestPosition();
        int standY = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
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

    // --- Helpers ---

    private int calculateBreakTime(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        ItemStack pick = findPickaxe();
        float destroySpeed = state.getDestroySpeed(level, pos);
        if (destroySpeed < 0) return 200;

        float toolSpeed = pick.getDestroySpeed(state);
        if (toolSpeed > 1.0f) {
            int ticks = (int) Math.ceil(destroySpeed * 30.0f / toolSpeed);
            return Math.max(ticks, 2);
        }
        return (int) (destroySpeed * 150);
    }

    private ItemStack findPickaxe() {
        var inv = worker.getInventory();
        ItemStack tool = inv.getStackInSlot(WorkerEntity.TOOL_SLOT);
        if (isPickaxe(tool)) return tool;
        for (int i = 2; i < WorkerEntity.INVENTORY_SIZE; i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (isPickaxe(stack)) {
                inv.setStackInSlot(i, inv.getStackInSlot(WorkerEntity.TOOL_SLOT));
                inv.setStackInSlot(WorkerEntity.TOOL_SLOT, stack);
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    private static boolean isPickaxe(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (stack.getItem() instanceof PickaxeItem) return true;
        return stack.getDestroySpeed(Blocks.STONE.defaultBlockState()) > 1.0f;
    }
}
