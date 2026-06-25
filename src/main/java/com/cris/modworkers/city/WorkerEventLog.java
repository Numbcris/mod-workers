package com.cris.modworkers.city;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.List;

public class WorkerEventLog extends SavedData {

    private static final String DATA_NAME = "modworkers_alerts";
    private static final int MAX_ALERTS = 50;

    private final List<AlertEntry> alerts = new ArrayList<>();

    public record AlertEntry(long gameTime, String workerName, String alertKey, String detail,
                             String workerUUID, boolean resolved) {

        public CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putLong("Time", gameTime);
            tag.putString("Worker", workerName);
            tag.putString("Alert", alertKey);
            tag.putString("Detail", detail);
            tag.putString("WorkerUUID", workerUUID);
            tag.putBoolean("Resolved", resolved);
            return tag;
        }

        public static AlertEntry load(CompoundTag tag) {
            return new AlertEntry(
                    tag.getLong("Time"),
                    tag.getString("Worker"),
                    tag.getString("Alert"),
                    tag.getString("Detail"),
                    tag.contains("WorkerUUID") ? tag.getString("WorkerUUID") : "",
                    tag.contains("Resolved") && tag.getBoolean("Resolved")
            );
        }
    }

    public static WorkerEventLog get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(WorkerEventLog::new, WorkerEventLog::load),
                DATA_NAME
        );
    }

    public WorkerEventLog() {
    }

    private static WorkerEventLog load(CompoundTag tag, HolderLookup.Provider registries) {
        WorkerEventLog log = new WorkerEventLog();
        ListTag list = tag.getList("Alerts", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            log.alerts.add(AlertEntry.load(list.getCompound(i)));
        }
        return log;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (AlertEntry entry : alerts) {
            list.add(entry.save());
        }
        tag.put("Alerts", list);
        return tag;
    }

    public void addAlert(ServerLevel level, String workerName, String workerUUID, String alertKey, String detail) {
        long gameTime = level.getGameTime();
        alerts.add(new AlertEntry(gameTime, workerName, alertKey, detail, workerUUID, false));
        while (alerts.size() > MAX_ALERTS) {
            alerts.removeFirst();
        }
        setDirty();

        // Notify all players via actionbar
        Component message = Component.literal("⚠ [" + workerName + "] ")
                .append(Component.translatable("alert.modworkers." + alertKey, detail));
        for (ServerPlayer player : level.players()) {
            player.displayClientMessage(message, true);
        }
    }

    public List<AlertEntry> getAlerts() {
        return alerts;
    }
}
