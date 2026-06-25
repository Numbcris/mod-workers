package com.cris.modworkers.entity;

import com.cris.modworkers.worker.WorkerJob;
import com.cris.modworkers.worker.ai.BreedGoal;
import com.cris.modworkers.worker.ai.FarmGoal;
import com.cris.modworkers.worker.ai.FishGoal;
import com.cris.modworkers.worker.ai.MineGoal;
import com.cris.modworkers.worker.ai.ForestGoal;
import com.cris.modworkers.worker.ai.LogGoal;
import com.cris.modworkers.worker.ai.RestAtBaseGoal;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.ItemStackHandler;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.Set;

public class WorkerEntity extends PathfinderMob {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final EntityDataAccessor<Integer> DATA_JOB =
            SynchedEntityData.defineId(WorkerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_FISHING =
            SynchedEntityData.defineId(WorkerEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_RESTING =
            SynchedEntityData.defineId(WorkerEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<java.util.Optional<BlockPos>> DATA_OUTPUT_STORAGE =
            SynchedEntityData.defineId(WorkerEntity.class, EntityDataSerializers.OPTIONAL_BLOCK_POS);
    private static final EntityDataAccessor<java.util.Optional<BlockPos>> DATA_INPUT_STORAGE =
            SynchedEntityData.defineId(WorkerEntity.class, EntityDataSerializers.OPTIONAL_BLOCK_POS);

    public static final int INVENTORY_SIZE = 10;

    @Nullable private BlockPos homeHeartPos;
    @Nullable private BlockPos workTargetPos;
    @Nullable private BlockPos inputStoragePos;
    @Nullable private BlockPos outputStoragePos;

    private final Set<Long> workArea = new HashSet<>();
    private int areaColorIndex = 0;
    private boolean resting = false;
    private boolean areaCleanedUp = false;
    private String cropItem = "";
    private String animalType = "";

    private final ItemStackHandler inventory = new ItemStackHandler(INVENTORY_SIZE);

    public WorkerEntity(EntityType<? extends WorkerEntity> type, Level level) {
        super(type, level);
        this.setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.WATER, -1.0f);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0)
                .add(Attributes.MOVEMENT_SPEED, 0.25)
                .add(Attributes.FOLLOW_RANGE, 32.0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new FishGoal(this));
        this.goalSelector.addGoal(2, new LogGoal(this));
        this.goalSelector.addGoal(3, new ForestGoal(this));
        this.goalSelector.addGoal(4, new FarmGoal(this));
        this.goalSelector.addGoal(4, new MineGoal(this));
        this.goalSelector.addGoal(4, new BreedGoal(this));
        this.goalSelector.addGoal(5, new RestAtBaseGoal(this));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 6.0f));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_JOB, WorkerJob.NONE.ordinal());
        builder.define(DATA_FISHING, false);
        builder.define(DATA_RESTING, false);
        builder.define(DATA_OUTPUT_STORAGE, java.util.Optional.empty());
        builder.define(DATA_INPUT_STORAGE, java.util.Optional.empty());
    }

    public boolean isFishing() {
        return this.entityData.get(DATA_FISHING);
    }

    public void setFishing(boolean fishing) {
        this.entityData.set(DATA_FISHING, fishing);
    }

    // --- Job ---

    public WorkerJob getWorkerJob() {
        return WorkerJob.fromOrdinal(this.entityData.get(DATA_JOB));
    }

    public void setWorkerJob(WorkerJob job) {
        this.entityData.set(DATA_JOB, job.ordinal());
    }

    // --- Positions ---

    @Nullable
    public BlockPos getHomeHeartPos() {
        return homeHeartPos;
    }

    public void setHomeHeartPos(@Nullable BlockPos pos) {
        this.homeHeartPos = pos;
    }

    @Nullable
    public BlockPos getWorkTargetPos() {
        return workTargetPos;
    }

    public void setWorkTargetPos(@Nullable BlockPos pos) {
        this.workTargetPos = pos;
    }

    @Nullable
    public BlockPos getInputStoragePos() {
        return inputStoragePos;
    }

    public void setInputStoragePos(@Nullable BlockPos pos) {
        this.inputStoragePos = pos;
        this.entityData.set(DATA_INPUT_STORAGE, java.util.Optional.ofNullable(pos));
    }

    @Nullable
    public BlockPos getInputStoragePosClient() {
        return this.entityData.get(DATA_INPUT_STORAGE).orElse(null);
    }

    @Nullable
    public BlockPos getOutputStoragePos() {
        return outputStoragePos;
    }

    @Nullable
    public BlockPos getOutputStoragePosClient() {
        return this.entityData.get(DATA_OUTPUT_STORAGE).orElse(null);
    }

    public void setOutputStoragePos(@Nullable BlockPos pos) {
        this.outputStoragePos = pos;
        this.entityData.set(DATA_OUTPUT_STORAGE, java.util.Optional.ofNullable(pos));
    }

    // --- Work Area ---

    public Set<Long> getWorkArea() {
        return workArea;
    }

    public boolean hasWorkArea() {
        return !workArea.isEmpty();
    }

    public boolean isInWorkArea(int x, int z) {
        if (workArea.isEmpty()) return true;
        return workArea.contains(encodeColumn(x, z));
    }

    public void addAreaCell(long cell) {
        workArea.add(cell);
    }

    public void removeAreaCell(long cell) {
        workArea.remove(cell);
    }

    public void clearWorkArea() {
        workArea.clear();
    }

    public BlockPos getRestPosition() {
        BlockPos target = outputStoragePos != null ? outputStoragePos
                : (inputStoragePos != null ? inputStoragePos : homeHeartPos);
        if (target == null) return blockPosition();

        int[][] offsets = {{1,0}, {-1,0}, {0,1}, {0,-1}, {1,1}, {-1,1}, {-1,-1}, {1,-1}};
        int slot = (getUUID().hashCode() & 0x7);
        int[] off = offsets[slot];
        return target.offset(off[0], 0, off[1]);
    }

    public boolean isResting() {
        return resting;
    }

    public void startResting() {
        if (resting) return;
        getNavigation().stop();
        resting = true;
        this.entityData.set(DATA_RESTING, true);

        BlockPos target = outputStoragePos != null ? outputStoragePos
                : (inputStoragePos != null ? inputStoragePos : homeHeartPos);
        if (target != null) {
            getLookControl().setLookAt(target.getX() + 0.5, target.getY() + 0.5, target.getZ() + 0.5);
        }
    }

    public void stopResting() {
        resting = false;
        this.entityData.set(DATA_RESTING, false);
    }

    public boolean isRestingClient() {
        return this.entityData.get(DATA_RESTING);
    }

    public int getAreaColorIndex() {
        return areaColorIndex;
    }

    public void setAreaColorIndex(int index) {
        this.areaColorIndex = index;
    }

    public static long encodeColumn(int x, int z) {
        return ((long) x & 0xFFFFFFFFL) | (((long) z & 0xFFFFFFFFL) << 32);
    }

    public static int decodeColumnX(long encoded) {
        return (int) encoded;
    }

    public static int decodeColumnZ(long encoded) {
        return (int) (encoded >> 32);
    }

    public static final int TOOL_SLOT = 0;
    public static final int SECONDARY_SLOT = 1;

    // --- Alert logging ---

    public void logAlert(String alertKey, String detail) {
        if (level() instanceof ServerLevel sl) {
            String name = getCustomName() != null ? getCustomName().getString() : "Worker";
            com.cris.modworkers.city.WorkerEventLog.get(sl).addAlert(sl, name, alertKey, detail);
        }
    }

    // --- Crop ---

    public String getCropItem() {
        return cropItem;
    }

    public void setCropItem(String item) {
        this.cropItem = item != null ? item : "";
    }

    // --- Animal Type ---

    public String getAnimalType() {
        return animalType;
    }

    public void setAnimalType(String type) {
        this.animalType = type != null ? type : "";
    }

    // --- Inventory ---

    public ItemStackHandler getInventory() {
        return inventory;
    }

    public boolean hasInventorySpace() {
        for (int i = 2; i < INVENTORY_SIZE; i++) {
            if (inventory.getStackInSlot(i).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    public ItemStack addItemToInventory(ItemStack stack) {
        ItemStack remaining = stack.copy();
        // Start from slot 2 to skip tool (0) and secondary (1) slots
        for (int i = 2; i < INVENTORY_SIZE && !remaining.isEmpty(); i++) {
            remaining = inventory.insertItem(i, remaining, false);
        }
        return remaining;
    }

    public boolean hasItemsInInventory() {
        for (int i = 0; i < INVENTORY_SIZE; i++) {
            if (!inventory.getStackInSlot(i).isEmpty()) return true;
        }
        return false;
    }

    @Override
    public void die(DamageSource source) {
        LOGGER.info("Worker {} DIED from {} at {},{},{}", getCustomName(), source.getMsgId(), getX(), getY(), getZ());
        logAlert("worker_died", source.getMsgId());
        super.die(source);
    }

    @Override
    public void remove(RemovalReason reason) {
        LOGGER.info("Worker {} REMOVED reason={} at {},{},{}", getCustomName(), reason, getX(), getY(), getZ());
        super.remove(reason);
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel serverLevel, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(serverLevel, source, recentlyHit);
        for (int i = 0; i < INVENTORY_SIZE; i++) {
            ItemStack stack = inventory.getStackInSlot(i);
            if (!stack.isEmpty()) {
                Containers.dropItemStack(level(), getX(), getY(), getZ(), stack);
                inventory.setStackInSlot(i, ItemStack.EMPTY);
            }
        }
    }

    @Override
    public void push(net.minecraft.world.entity.Entity entity) {
        if (entity instanceof net.minecraft.world.entity.item.ItemEntity) return;
        super.push(entity);
    }

    @Override
    public boolean isBaby() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public boolean requiresCustomPersistence() {
        return true;
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        stopRiding();
        getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(0.25);
        setWorkerJob(WorkerJob.fromOrdinal(tag.getInt("WorkerJob")));
        if (tag.contains("WorkerInventory")) {
            CompoundTag invTag = tag.getCompound("WorkerInventory");
            int savedSize = invTag.contains("Size") ? invTag.getInt("Size") : INVENTORY_SIZE;
            if (savedSize < INVENTORY_SIZE) {
                // Migrate: load into temp handler, copy to current
                ItemStackHandler temp = new ItemStackHandler(savedSize);
                temp.deserializeNBT(registryAccess(), invTag);
                // Slot 0 stays as tool. Shift old slots 1+ to new slots 2+ to make room for seed/spare slot
                inventory.setStackInSlot(0, temp.getStackInSlot(0));
                for (int i = 1; i < savedSize; i++) {
                    inventory.setStackInSlot(i + 1, temp.getStackInSlot(i));
                }
            } else {
                inventory.deserializeNBT(registryAccess(), invTag);
            }
        }
        homeHeartPos = loadBlockPos(tag, "Home");
        workTargetPos = loadBlockPos(tag, "WorkTarget");
        inputStoragePos = loadBlockPos(tag, "InputStorage");
        outputStoragePos = loadBlockPos(tag, "OutputStorage");
        this.entityData.set(DATA_OUTPUT_STORAGE, java.util.Optional.ofNullable(outputStoragePos));
        this.entityData.set(DATA_INPUT_STORAGE, java.util.Optional.ofNullable(inputStoragePos));

        workArea.clear();
        if (tag.contains("WorkArea")) {
            for (long cell : tag.getLongArray("WorkArea")) {
                workArea.add(cell);
            }
        }
        areaColorIndex = tag.getInt("AreaColorIndex");
        cropItem = tag.getString("CropItem");
        animalType = tag.getString("AnimalType");

        if (workTargetPos != null) {
            setPos(workTargetPos.getX() + 0.5, workTargetPos.getY() + 1.0, workTargetPos.getZ() + 0.5);
        }
        LOGGER.info("Worker {} loaded at {},{},{} job={} home={} workTarget={} outputStorage={} inputStorage={} areaSize={}",
                getCustomName(), getX(), getY(), getZ(), getWorkerJob(), homeHeartPos, workTargetPos, outputStoragePos, inputStoragePos, workArea.size());
    }

    // --- Tool in hand (slot 0 = equipped tool) ---

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide) {
            if (!areaCleanedUp && !workArea.isEmpty() && level() instanceof ServerLevel sl) {
                if (homeHeartPos == null) {
                    LOGGER.info("Worker {} clearing ALL area cells — no homeHeartPos", getCustomName());
                    workArea.clear();
                    areaCleanedUp = true;
                } else {
                    var be = sl.getBlockEntity(homeHeartPos);
                    if (be instanceof com.cris.modworkers.blockentity.CityHeartBlockEntity heart) {
                        int before = workArea.size();
                        workArea.removeIf(cell -> !heart.isBlockInRange(decodeColumnX(cell), decodeColumnZ(cell)));
                        LOGGER.info("Worker {} area cleaned: {} -> {} cells (range {},{} to {},{})",
                                getCustomName(), before, workArea.size(),
                                heart.getRangeMinX(), heart.getRangeMinZ(),
                                heart.getRangeMaxX(), heart.getRangeMaxZ());
                        areaCleanedUp = true;
                    }
                }
            }

            ItemStack toolInSlot = inventory.getStackInSlot(0);
            if (!ItemStack.matches(getMainHandItem(), toolInSlot)) {
                setItemSlot(EquipmentSlot.MAINHAND, toolInSlot.copy());
            }

            // Morning deposit: all workers dump inventory to output chest at dawn
            if (level() instanceof ServerLevel sl) {
                long dayTime = sl.getDayTime() % 24000;
                if (dayTime == 0 && outputStoragePos != null && hasItemsInInventory()) {
                    morningDeposit(sl);
                }
            }

            if (resting) {
                getNavigation().stop();
                return;
            }

            enforceRange();
        }
    }

    private void morningDeposit(ServerLevel level) {
        net.neoforged.neoforge.items.IItemHandler handler = level.getCapability(
                net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, outputStoragePos, null);
        if (handler == null) return;

        for (int i = 2; i < INVENTORY_SIZE; i++) {
            ItemStack stack = inventory.getStackInSlot(i);
            if (stack.isEmpty()) continue;
            // Farmers keep seeds in slot 1, not in inventory
            ItemStack remaining = stack.copy();
            for (int slot = 0; slot < handler.getSlots() && !remaining.isEmpty(); slot++) {
                remaining = handler.insertItem(slot, remaining, false);
            }
            inventory.setStackInSlot(i, remaining);
        }
        LOGGER.info("{} morning deposit completed", getCustomName());
    }

    private int cachedMinX, cachedMinZ, cachedMaxX, cachedMaxZ;
    private long lastRangeCacheTime = 0;
    private boolean rangeCached = false;

    public boolean isPosInBounds(BlockPos pos) {
        if (hasWorkArea()) {
            for (long cell : getWorkArea()) {
                if (decodeColumnX(cell) == pos.getX() && decodeColumnZ(cell) == pos.getZ()) {
                    return true;
                }
            }
            return false;
        }
        refreshRangeCache();
        return pos.getX() >= cachedMinX && pos.getX() < cachedMaxX
                && pos.getZ() >= cachedMinZ && pos.getZ() < cachedMaxZ;
    }

    public boolean isPosInBounds(double x, double z) {
        if (hasWorkArea()) {
            int bx = net.minecraft.util.Mth.floor(x);
            int bz = net.minecraft.util.Mth.floor(z);
            for (long cell : getWorkArea()) {
                if (decodeColumnX(cell) == bx && decodeColumnZ(cell) == bz) {
                    return true;
                }
            }
            return false;
        }
        refreshRangeCache();
        return x >= cachedMinX && x < cachedMaxX
                && z >= cachedMinZ && z < cachedMaxZ;
    }

    private void refreshRangeCache() {
        if (homeHeartPos == null) return;
        if (!(level() instanceof net.minecraft.server.level.ServerLevel serverLevel)) return;

        if (!rangeCached || level().getGameTime() - lastRangeCacheTime > 100) {
            net.minecraft.world.level.block.entity.BlockEntity be = serverLevel.getBlockEntity(homeHeartPos);
            if (be instanceof com.cris.modworkers.blockentity.CityHeartBlockEntity heart) {
                cachedMinX = heart.getRangeMinX();
                cachedMinZ = heart.getRangeMinZ();
                cachedMaxX = heart.getRangeMaxX();
                cachedMaxZ = heart.getRangeMaxZ();
            } else {
                int half = 1;
                int cx = homeHeartPos.getX() >> 4;
                int cz = homeHeartPos.getZ() >> 4;
                cachedMinX = (cx - half) * 16;
                cachedMinZ = (cz - half) * 16;
                cachedMaxX = (cx + half + 1) * 16;
                cachedMaxZ = (cz + half + 1) * 16;
            }
            lastRangeCacheTime = level().getGameTime();
            rangeCached = true;
        }
    }

    private void enforceRange() {
        if (homeHeartPos == null) return;
        if (hasWorkArea()) return;

        refreshRangeCache();

        double x = getX();
        double z = getZ();
        int margin = 1;

        if (x < cachedMinX + margin || x >= cachedMaxX - margin
                || z < cachedMinZ + margin || z >= cachedMaxZ - margin) {
            double clampedX = Math.max(cachedMinX + margin, Math.min(cachedMaxX - margin - 1, x));
            double clampedZ = Math.max(cachedMinZ + margin, Math.min(cachedMaxZ - margin - 1, z));
            getNavigation().stop();
            moveTo(clampedX, getY(), clampedZ);
            setDeltaMovement(0, getDeltaMovement().y, 0);
        }
    }

    // --- Sounds ---

    @Nullable
    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.VILLAGER_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.VILLAGER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.VILLAGER_DEATH;
    }

    // --- NBT ---

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        // Dismount before saving so position is saved correctly
        if (isPassenger()) {
            stopRiding();
            if (workTargetPos != null) {
                setPos(workTargetPos.getX() + 0.5, workTargetPos.getY() + 1.0, workTargetPos.getZ() + 0.5);
            }
        }
        tag.putInt("WorkerJob", getWorkerJob().ordinal());
        tag.put("WorkerInventory", inventory.serializeNBT(registryAccess()));
        saveBlockPos(tag, "Home", homeHeartPos);
        saveBlockPos(tag, "WorkTarget", workTargetPos);
        saveBlockPos(tag, "InputStorage", inputStoragePos);
        saveBlockPos(tag, "OutputStorage", outputStoragePos);

        if (!workArea.isEmpty()) {
            tag.putLongArray("WorkArea", workArea.stream().mapToLong(Long::longValue).toArray());
        }
        tag.putInt("AreaColorIndex", areaColorIndex);
        if (!cropItem.isEmpty()) {
            tag.putString("CropItem", cropItem);
        }
        if (!animalType.isEmpty()) {
            tag.putString("AnimalType", animalType);
        }
    }



    private void saveBlockPos(CompoundTag tag, String prefix, @Nullable BlockPos pos) {
        if (pos != null) {
            tag.putInt(prefix + "X", pos.getX());
            tag.putInt(prefix + "Y", pos.getY());
            tag.putInt(prefix + "Z", pos.getZ());
        }
    }

    @Nullable
    private BlockPos loadBlockPos(CompoundTag tag, String prefix) {
        if (tag.contains(prefix + "X")) {
            return new BlockPos(tag.getInt(prefix + "X"), tag.getInt(prefix + "Y"), tag.getInt(prefix + "Z"));
        }
        return null;
    }
}
