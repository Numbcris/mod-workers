package com.cris.modworkers.city;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class CityManager extends SavedData {

    private static final String DATA_NAME = "modworkers_city";

    @Nullable
    private BlockPos heartPos;

    private final List<BlockPos> linkedStorages = new ArrayList<>();

    /** Last known position of each worker — used to load their chunk when accessing from far away. */
    private final Map<String, BlockPos> workerPositions = new HashMap<>();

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
        if (tag.contains("LinkedStorages")) {
            ListTag list = tag.getList("LinkedStorages", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag t = list.getCompound(i);
                manager.linkedStorages.add(new BlockPos(t.getInt("X"), t.getInt("Y"), t.getInt("Z")));
            }
        }
        if (tag.contains("WorkerPositions")) {
            CompoundTag wpos = tag.getCompound("WorkerPositions");
            for (String key : wpos.getAllKeys()) {
                CompoundTag p = wpos.getCompound(key);
                manager.workerPositions.put(key, new BlockPos(p.getInt("X"), p.getInt("Y"), p.getInt("Z")));
            }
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
        ListTag list = new ListTag();
        for (BlockPos pos : linkedStorages) {
            CompoundTag t = new CompoundTag();
            t.putInt("X", pos.getX());
            t.putInt("Y", pos.getY());
            t.putInt("Z", pos.getZ());
            list.add(t);
        }
        tag.put("LinkedStorages", list);
        CompoundTag wpos = new CompoundTag();
        for (Map.Entry<String, BlockPos> entry : workerPositions.entrySet()) {
            CompoundTag p = new CompoundTag();
            p.putInt("X", entry.getValue().getX());
            p.putInt("Y", entry.getValue().getY());
            p.putInt("Z", entry.getValue().getZ());
            wpos.put(entry.getKey(), p);
        }
        tag.put("WorkerPositions", wpos);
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

    public List<BlockPos> getLinkedStorages() {
        return linkedStorages;
    }

    public void addLinkedStorage(BlockPos pos) {
        if (!linkedStorages.contains(pos)) {
            linkedStorages.add(pos);
            setDirty();
        }
    }

    public void removeLinkedStorage(BlockPos pos) {
        if (linkedStorages.remove(pos)) {
            setDirty();
        }
    }

    public void updateWorkerPos(UUID uuid, BlockPos pos) {
        workerPositions.put(uuid.toString(), pos);
        setDirty();
    }

    @Nullable
    public BlockPos getWorkerPos(UUID uuid) {
        return workerPositions.get(uuid.toString());
    }

    public java.util.Collection<BlockPos> getWorkerPositions() {
        return workerPositions.values();
    }
}
