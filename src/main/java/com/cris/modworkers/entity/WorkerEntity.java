package com.cris.modworkers.entity;

import com.cris.modworkers.worker.WorkerJob;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.npc.VillagerData;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;

public class WorkerEntity extends PathfinderMob {

    private static final EntityDataAccessor<Integer> DATA_JOB =
            SynchedEntityData.defineId(WorkerEntity.class, EntityDataSerializers.INT);

    @Nullable
    private BlockPos homeHeartPos;

    public WorkerEntity(EntityType<? extends WorkerEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0)
                .add(Attributes.MOVEMENT_SPEED, 0.5)
                .add(Attributes.FOLLOW_RANGE, 32.0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new WaterAvoidingRandomStrollGoal(this, 0.6));
        this.goalSelector.addGoal(2, new LookAtPlayerGoal(this, Player.class, 6.0f));
        this.goalSelector.addGoal(3, new RandomLookAroundGoal(this));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_JOB, WorkerJob.NONE.ordinal());
    }

    // --- Job ---

    public WorkerJob getWorkerJob() {
        return WorkerJob.fromOrdinal(this.entityData.get(DATA_JOB));
    }

    public void setWorkerJob(WorkerJob job) {
        this.entityData.set(DATA_JOB, job.ordinal());
    }

    // --- Home Heart ---

    @Nullable
    public BlockPos getHomeHeartPos() {
        return homeHeartPos;
    }

    public void setHomeHeartPos(@Nullable BlockPos pos) {
        this.homeHeartPos = pos;
    }

    // --- Sounds (vanilla villager) ---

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
        tag.putInt("WorkerJob", getWorkerJob().ordinal());
        if (homeHeartPos != null) {
            tag.putInt("HomeX", homeHeartPos.getX());
            tag.putInt("HomeY", homeHeartPos.getY());
            tag.putInt("HomeZ", homeHeartPos.getZ());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setWorkerJob(WorkerJob.fromOrdinal(tag.getInt("WorkerJob")));
        if (tag.contains("HomeX")) {
            homeHeartPos = new BlockPos(tag.getInt("HomeX"), tag.getInt("HomeY"), tag.getInt("HomeZ"));
        }
    }
}
