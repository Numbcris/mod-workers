package com.cris.modworkers.entity;

import com.cris.modworkers.worker.WorkerJob;
import com.cris.modworkers.worker.ai.FishGoal;
import com.cris.modworkers.worker.ai.LogGoal;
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
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.ItemStackHandler;

import javax.annotation.Nullable;

public class WorkerEntity extends PathfinderMob {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final EntityDataAccessor<Integer> DATA_JOB =
            SynchedEntityData.defineId(WorkerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_FISHING =
            SynchedEntityData.defineId(WorkerEntity.class, EntityDataSerializers.BOOLEAN);

    public static final int INVENTORY_SIZE = 9;

    @Nullable private BlockPos homeHeartPos;
    @Nullable private BlockPos workTargetPos;
    @Nullable private BlockPos inputStoragePos;
    @Nullable private BlockPos outputStoragePos;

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
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.6));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 6.0f));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_JOB, WorkerJob.NONE.ordinal());
        builder.define(DATA_FISHING, false);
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
    }

    @Nullable
    public BlockPos getOutputStoragePos() {
        return outputStoragePos;
    }

    public void setOutputStoragePos(@Nullable BlockPos pos) {
        this.outputStoragePos = pos;
    }

    // --- Inventory ---

    public ItemStackHandler getInventory() {
        return inventory;
    }

    public boolean hasInventorySpace() {
        for (int i = 0; i < INVENTORY_SIZE; i++) {
            if (inventory.getStackInSlot(i).isEmpty() ||
                    inventory.getStackInSlot(i).getCount() < inventory.getStackInSlot(i).getMaxStackSize()) {
                return true;
            }
        }
        return false;
    }

    public ItemStack addItemToInventory(ItemStack stack) {
        ItemStack remaining = stack.copy();
        for (int i = 0; i < INVENTORY_SIZE && !remaining.isEmpty(); i++) {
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
        setWorkerJob(WorkerJob.fromOrdinal(tag.getInt("WorkerJob")));
        if (tag.contains("WorkerInventory")) {
            inventory.deserializeNBT(registryAccess(), tag.getCompound("WorkerInventory"));
        }
        homeHeartPos = loadBlockPos(tag, "Home");
        workTargetPos = loadBlockPos(tag, "WorkTarget");
        inputStoragePos = loadBlockPos(tag, "InputStorage");
        outputStoragePos = loadBlockPos(tag, "OutputStorage");

        if (workTargetPos != null) {
            setPos(workTargetPos.getX() + 0.5, workTargetPos.getY() + 1.0, workTargetPos.getZ() + 0.5);
        }
        LOGGER.info("Worker {} loaded at {},{},{} job={} workTarget={} outputStorage={} inputStorage={}",
                getCustomName(), getX(), getY(), getZ(), getWorkerJob(), workTargetPos, outputStoragePos, inputStoragePos);
    }

    // --- Tool in hand (slot 0 = equipped tool) ---

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide) {
            ItemStack toolInSlot = inventory.getStackInSlot(0);
            if (!ItemStack.matches(getMainHandItem(), toolInSlot)) {
                setItemSlot(EquipmentSlot.MAINHAND, toolInSlot.copy());
            }
            // Force worker to stay within City Heart range
            enforceRange();
        }
    }

    private int cachedHalfRange = -1;
    private long lastRangeCacheTime = 0;

    private void enforceRange() {
        if (homeHeartPos == null) return;
        if (!(level() instanceof net.minecraft.server.level.ServerLevel serverLevel)) return;

        // Cache the range calculation (expensive) every 5 seconds
        if (cachedHalfRange < 0 || level().getGameTime() - lastRangeCacheTime > 100) {
            net.minecraft.world.level.block.entity.BlockEntity be = serverLevel.getBlockEntity(homeHeartPos);
            if (be instanceof com.cris.modworkers.blockentity.CityHeartBlockEntity heart) {
                cachedHalfRange = heart.getChunkRadius() * 16 / 2;
            } else {
                cachedHalfRange = 24;
            }
            lastRangeCacheTime = level().getGameTime();
        }

        double dx = getX() - (homeHeartPos.getX() + 0.5);
        double dz = getZ() - (homeHeartPos.getZ() + 0.5);
        int limit = cachedHalfRange - 2;

        if (Math.abs(dx) > limit || Math.abs(dz) > limit) {
            double clampedX = homeHeartPos.getX() + 0.5 + Math.max(-limit, Math.min(limit, dx));
            double clampedZ = homeHeartPos.getZ() + 0.5 + Math.max(-limit, Math.min(limit, dz));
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
