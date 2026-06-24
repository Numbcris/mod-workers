package com.cris.modworkers.city;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;

public class CityManager extends SavedData {

    private static final String DATA_NAME = "modworkers_city";

    @Nullable
    private BlockPos heartPos;

    public static CityManager get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(CityManager::new, CityManager::load),
                DATA_NAME
        );
    }

    public CityManager() {
    }

    private static CityManager load(CompoundTag tag, HolderLookup.Provider registries) {
        CityManager manager = new CityManager();
        if (tag.contains("HeartX")) {
            manager.heartPos = new BlockPos(tag.getInt("HeartX"), tag.getInt("HeartY"), tag.getInt("HeartZ"));
        }
        return manager;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        if (heartPos != null) {
            tag.putInt("HeartX", heartPos.getX());
            tag.putInt("HeartY", heartPos.getY());
            tag.putInt("HeartZ", heartPos.getZ());
        }
        return tag;
    }

    public boolean hasHeart() {
        return heartPos != null;
    }

    @Nullable
    public BlockPos getHeartPos() {
        return heartPos;
    }

    public void setHeartPos(@Nullable BlockPos pos) {
        this.heartPos = pos;
        setDirty();
    }
}
