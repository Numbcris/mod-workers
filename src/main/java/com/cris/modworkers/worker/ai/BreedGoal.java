package com.cris.modworkers.worker.ai;

import com.cris.modworkers.blockentity.CityHeartBlockEntity;
import com.cris.modworkers.entity.WorkerEntity;
import com.cris.modworkers.worker.WorkerJob;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import org.slf4j.Logger;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;

import javax.annotation.Nullable;
import java.util.EnumSet;
import java.util.List;

public class BreedGoal extends Goal {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int MAX_ADULTS = 6;

    private final WorkerEntity worker;
    private int scanCooldown;
    private int actionCooldown;
    private int depositCooldown;
    private int idleCooldown;
    private int restockCooldown;
    private boolean depositingTrip;

    @Nullable private Animal targetAnimal;
    private boolean targetForKill;

    public BreedGoal(WorkerEntity worker) {
        this.worker = worker;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    private int canUseLogTimer;

    @Override
    public boolean canUse() {
        if (canUseLogTimer++ % 60 == 0 && worker.getWorkerJob() == WorkerJob.BREEDER) {
            LOGGER.info("[Breeder] canUse check: job={}, heart={}, animalType='{}', areaSize={}",
                worker.getWorkerJob(), worker.getHomeHeartPos() != null,
                worker.getAnimalType(), worker.hasWorkArea() ? worker.getWorkArea().size() : 0);
        }
        if (worker.getWorkerJob() != WorkerJob.BREEDER) return false;
        if (worker.getHomeHeartPos() == null) return false;
        if (worker.getAnimalType().isEmpty()) { LOGGER.info("[Breeder] canUse=false: no animal type set"); return false; }
        if (!worker.hasWorkArea()) { LOGGER.info("[Breeder] canUse=false: no work area"); return false; }
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void start() {
        LOGGER.info("[Breeder] ===== GOAL STARTED =====");
        scanCooldown = 0;
        actionCooldown = 0;
        depositCooldown = 0;
        idleCooldown = 0;
        restockCooldown = 0;
        depositingTrip = false;
        targetAnimal = null;
        worker.stopResting();
    }

    @Override
    public void stop() {
        worker.getNavigation().stop();
        targetAnimal = null;
    }

    @Override
    public void tick() {
        if (!(worker.level() instanceof ServerLevel level)) return;

        if (scanCooldown > 0) scanCooldown--;
        if (actionCooldown > 0) actionCooldown--;
        if (depositCooldown > 0) depositCooldown--;
        if (idleCooldown > 0) idleCooldown--;
        if (restockCooldown > 0) restockCooldown--;

        if (worker.isResting()) {
            if (idleCooldown <= 0) {
                idleCooldown = 60;
                worker.stopResting();
            }
            return;
        }

        // Passive: pick up nearby items (within 4 blocks)
        if (worker.hasInventorySpace()) {
            for (var itemEntity : level.getEntitiesOfClass(
                    net.minecraft.world.entity.item.ItemEntity.class,
                    worker.getBoundingBox().inflate(4))) {
                ItemStack remaining = worker.addItemToInventory(itemEntity.getItem().copy());
                if (remaining.isEmpty()) {
                    itemEntity.discard();
                } else if (remaining.getCount() < itemEntity.getItem().getCount()) {
                    itemEntity.setItem(remaining);
                }
            }
        }

        // Priority 1: Deposit when inventory full
        if (depositingTrip) {
            handleDeposit(level);
            return;
        }
        if (!worker.hasInventorySpace() && worker.getOutputStoragePos() != null && depositCooldown <= 0) {
            depositingTrip = true;
            handleDeposit(level);
            return;
        }

        // Priority 2: Restock food (MOST IMPORTANT — must have food to work)
        if (!hasFood() && worker.getInputStoragePos() != null && restockCooldown <= 0) {
            LOGGER.info("[Breeder] No food, restocking at {}", worker.getInputStoragePos());
            handleRestock(level);
            return;
        }

        // Priority 3: Handle current target
        if (targetAnimal != null) {
            if (!targetAnimal.isAlive() || targetAnimal.isRemoved()) {
                targetAnimal = null;
                actionCooldown = 20;
            } else {
                handleTarget(level);
                return;
            }
        }

        // Priority 4: Scan for work
        if (scanCooldown <= 0) {
            scanCooldown = 40;
            EntityType<?> animalType = getAnimalEntityType();
            if (animalType == null) return;

            List<Animal> animals = findAnimalsInRange(level, animalType);
            long adultCount = animals.stream().filter(a -> !a.isBaby()).count();
            LOGGER.info("[Breeder] Scan: {} animals, {} adults, hasFood={}, hasSword={}",
                    animals.size(), adultCount, hasFood(), findSword() != null);

            // 4a: Kill if more than MAX_ADULTS
            if (adultCount > MAX_ADULTS && findSword() != null) {
                Animal toKill = animals.stream()
                        .filter(a -> !a.isBaby())
                        .findFirst().orElse(null);
                if (toKill != null) {
                    LOGGER.info("[Breeder] Target to KILL: {}", toKill.getStringUUID());
                    targetAnimal = toKill;
                    targetForKill = true;
                    return;
                }
            }

            // 4b: Breed if has food and >= 2 breedable adults
            if (hasFood() && adultCount >= 2) {
                Animal toBreed = animals.stream()
                        .filter(a -> !a.isBaby() && a.getAge() == 0 && !a.isInLove())
                        .findFirst().orElse(null);
                if (toBreed != null) {
                    LOGGER.info("[Breeder] Target to BREED: {}", toBreed.getStringUUID());
                    targetAnimal = toBreed;
                    targetForKill = false;
                    return;
                }
            }
        }

        // Priority 5: Rest
        if (idleCooldown <= 0 && !worker.getNavigation().isInProgress()) {
            goToRestPosition(level);
            idleCooldown = 100;
        }
    }

    private void handleTarget(ServerLevel level) {
        if (targetAnimal == null) return;

        double dist = worker.distanceToSqr(targetAnimal);
        if (dist > 4.0) {
            if (!worker.getNavigation().isInProgress()) {
                worker.getNavigation().moveTo(targetAnimal, 1.0);
            }
            return;
        }


        worker.getNavigation().stop();
        worker.getLookControl().setLookAt(targetAnimal);

        if (actionCooldown > 0) return;

        if (targetForKill) {
            ItemStack sword = findSword();
            if (sword != null) {
                worker.swing(InteractionHand.MAIN_HAND);
                targetAnimal.hurt(level.damageSources().mobAttack(worker), 999.0f);
                if (sword.isDamageableItem()) {
                    sword.setDamageValue(sword.getDamageValue() + 1);
                    if (sword.getDamageValue() >= sword.getMaxDamage()) {
                        worker.getInventory().setStackInSlot(WorkerEntity.TOOL_SLOT, ItemStack.EMPTY);
                        worker.logAlert("tool_broke", "sword");
                    }
                }
                actionCooldown = 15;
                if (!targetAnimal.isAlive()) {
                    targetAnimal = null;
                    scanCooldown = 20;
                }
            }
        } else {
            if (hasFood()) {
                worker.swing(InteractionHand.MAIN_HAND);
                targetAnimal.setInLove(null);
                consumeFood();
                targetAnimal = null;
                actionCooldown = 30;
                scanCooldown = 0;
            } else {
                LOGGER.info("[Breeder] Can't breed — no food, dropping target");
                targetAnimal = null;
            }
        }
    }

    // --- Animal detection ---

    @Nullable
    private EntityType<?> getAnimalEntityType() {
        String typeId = worker.getAnimalType();
        if (typeId.isEmpty()) return null;
        return BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(typeId));
    }

    private List<Animal> findAnimalsInRange(ServerLevel level, EntityType<?> type) {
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
        AABB searchBox = new AABB(minX, worker.getY() - 10, minZ, maxX + 1, worker.getY() + 10, maxZ + 1);

        return level.getEntitiesOfClass(Animal.class, searchBox, a -> {
            if (a.getType() != type || !a.isAlive()) return false;
            int ax = net.minecraft.util.Mth.floor(a.getX());
            int az = net.minecraft.util.Mth.floor(a.getZ());
            long key = WorkerEntity.encodeColumn(ax, az);
            return worker.getWorkArea().contains(key);
        });
    }

    // --- Food ---

    private boolean hasFood() {
        var inv = worker.getInventory();
        ItemStack secondary = inv.getStackInSlot(WorkerEntity.SECONDARY_SLOT);
        if (!secondary.isEmpty() && !(secondary.getItem() instanceof SwordItem)) return true;
        for (int i = 2; i < WorkerEntity.INVENTORY_SIZE; i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (!stack.isEmpty() && isAnimalFood(stack)) return true;
        }
        return false;
    }

    private void consumeFood() {
        var inv = worker.getInventory();
        ItemStack secondary = inv.getStackInSlot(WorkerEntity.SECONDARY_SLOT);
        if (!secondary.isEmpty() && isAnimalFood(secondary)) {
            secondary.shrink(1);
            if (secondary.isEmpty()) inv.setStackInSlot(WorkerEntity.SECONDARY_SLOT, ItemStack.EMPTY);
            return;
        }
        for (int i = 2; i < WorkerEntity.INVENTORY_SIZE; i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (!stack.isEmpty() && isAnimalFood(stack)) {
                stack.shrink(1);
                if (stack.isEmpty()) inv.setStackInSlot(i, ItemStack.EMPTY);
                return;
            }
        }
    }

    @Nullable private Animal cachedFoodChecker;
    private String cachedFoodCheckerType = "";

    private boolean isAnimalFood(ItemStack stack) {
        String typeId = worker.getAnimalType();
        if (typeId.isEmpty()) return false;
        if (cachedFoodChecker == null || !cachedFoodCheckerType.equals(typeId)) {
            EntityType<?> type = getAnimalEntityType();
            if (type == null) return false;
            Entity testEntity = type.create(worker.level());
            if (testEntity instanceof Animal animal) {
                cachedFoodChecker = animal;
                cachedFoodCheckerType = typeId;
            } else {
                if (testEntity != null) testEntity.discard();
                return false;
            }
        }
        return cachedFoodChecker.isFood(stack);
    }

    @Nullable
    private ItemStack findSword() {
        var inv = worker.getInventory();
        ItemStack tool = inv.getStackInSlot(WorkerEntity.TOOL_SLOT);
        if (tool.getItem() instanceof SwordItem) return tool;
        return null;
    }

    // --- Restock ---

    private int restockNavAttempts = 0;

    private void handleRestock(ServerLevel level) {
        BlockPos storagePos = worker.getInputStoragePos();
        if (storagePos == null) return;

        double dist = worker.distanceToSqr(storagePos.getX() + 0.5, storagePos.getY(), storagePos.getZ() + 0.5);
        if (dist > 4.0) {
            restockNavAttempts++;
            if (restockNavAttempts > 200) {
                LOGGER.info("[Breeder] Gave up reaching storage at {}, dist={}", storagePos, Math.sqrt(dist));
                restockCooldown = 200;
                restockNavAttempts = 0;
                return;
            }
            if (!worker.getNavigation().isInProgress()) {
                boolean success = worker.getNavigation().moveTo(storagePos.getX() + 0.5, storagePos.getY(), storagePos.getZ() + 0.5, 1.0);
                if (!success) {
                    // Debug: try pathing to nearby positions to isolate the blocker
                    boolean canPathNearby = worker.getNavigation().moveTo(
                            worker.getX() + 5, worker.getY(), worker.getZ() + 5, 1.0);
                    if (canPathNearby) worker.getNavigation().stop();

                    // Scan for corral gates near the path
                    var gatePositions = new java.util.ArrayList<BlockPos>();
                    BlockPos workerBP = worker.blockPosition();
                    BlockPos storageBP = storagePos;
                    int minX = Math.min(workerBP.getX(), storageBP.getX()) - 2;
                    int maxX = Math.max(workerBP.getX(), storageBP.getX()) + 2;
                    int minZ = Math.min(workerBP.getZ(), storageBP.getZ()) - 2;
                    int maxZ = Math.max(workerBP.getZ(), storageBP.getZ()) + 2;
                    for (int gx = minX; gx <= maxX; gx++) {
                        for (int gz = minZ; gz <= maxZ; gz++) {
                            for (int gy = workerBP.getY() - 3; gy <= storageBP.getY() + 3; gy++) {
                                BlockPos bp = new BlockPos(gx, gy, gz);
                                if (level.getBlockState(bp).getBlock() instanceof com.cris.modworkers.block.CorralGateBlock) {
                                    gatePositions.add(bp);
                                }
                            }
                        }
                    }
                    LOGGER.info("[Breeder] Nav FAILED. dist={}, canPathNearby={}, gatesFound={}, workerPos=({},{},{})",
                            String.format("%.1f", Math.sqrt(dist)), canPathNearby, gatePositions,
                            String.format("%.1f", worker.getX()),
                            String.format("%.1f", worker.getY()),
                            String.format("%.1f", worker.getZ()));
                    restockCooldown = 100;
                    restockNavAttempts = 0;
                    return;
                }
            } else if (restockNavAttempts % 40 == 0) {
                LOGGER.info("[Breeder] Walking to storage, dist={}, workerPos=({},{},{})",
                        String.format("%.1f", Math.sqrt(dist)),
                        String.format("%.1f", worker.getX()),
                        String.format("%.1f", worker.getY()),
                        String.format("%.1f", worker.getZ()));
            }
            return;
        }
        restockNavAttempts = 0;
        worker.getNavigation().stop();
        IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, storagePos, null);
        if (handler == null) {
            restockCooldown = 200;
            return;
        }

        var inv = worker.getInventory();
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            ItemStack inSlot = handler.getStackInSlot(slot);
            if (inSlot.isEmpty() || !isAnimalFood(inSlot)) continue;

            ItemStack extracted = handler.extractItem(slot, Math.min(16, inSlot.getCount()), false);
            if (!extracted.isEmpty()) {
                ItemStack seedSlot = inv.getStackInSlot(WorkerEntity.SECONDARY_SLOT);
                if (seedSlot.isEmpty()) {
                    inv.setStackInSlot(WorkerEntity.SECONDARY_SLOT, extracted);
                } else {
                    worker.addItemToInventory(extracted);
                }
                restockCooldown = 60;
                return;
            }
        }
        restockCooldown = 200;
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
            if (stack.isEmpty() || stack.getItem() instanceof SwordItem) continue;
            if (isAnimalFood(stack)) continue;
            ItemStack remaining = stack.copy();
            for (int slot = 0; slot < handler.getSlots() && !remaining.isEmpty(); slot++) {
                remaining = handler.insertItem(slot, remaining, false);
            }
            inv.setStackInSlot(i, remaining);
        }
        depositCooldown = 60;
        depositingTrip = false;
    }


    // --- Gate management ---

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
}
