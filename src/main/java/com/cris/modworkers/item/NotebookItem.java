package com.cris.modworkers.item;

import com.cris.modworkers.blockentity.CityHeartBlockEntity;
import com.cris.modworkers.city.CityManager;
import com.cris.modworkers.city.WorkerEventLog;
import com.cris.modworkers.entity.WorkerEntity;
import com.cris.modworkers.network.SyncEventsPayload;
import com.cris.modworkers.worker.WorkerJob;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

public class NotebookItem extends Item {

    public NotebookItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (!level.isClientSide && level instanceof ServerLevel serverLevel && player instanceof ServerPlayer sp) {
            WorkerEventLog log = WorkerEventLog.get(serverLevel);

            // Alerts
            List<SyncEventsPayload.AlertData> alertData = new ArrayList<>();
            for (WorkerEventLog.AlertEntry alert : log.getAlerts()) {
                alertData.add(new SyncEventsPayload.AlertData(
                        alert.gameTime(), alert.workerName(), alert.alertKey(), alert.detail(),
                        alert.workerUUID(), alert.resolved()));
            }

            // Worker status
            List<WorkerEntity> workers = serverLevel.getEntitiesOfClass(WorkerEntity.class,
                    new AABB(player.blockPosition()).inflate(256));
            List<SyncEventsPayload.WorkerStatus> statusData = new ArrayList<>();
            for (WorkerEntity worker : workers) {
                String name = worker.getCustomName() != null ? worker.getCustomName().getString() : "Worker";
                String job = worker.getWorkerJob().getId();
                String status = getWorkerStatus(worker);
                String problem = getWorkerProblem(worker);
                statusData.add(new SyncEventsPayload.WorkerStatus(name, job, status, problem, worker.getUUID().toString()));
            }

            // Heart level + linked storages
            CityManager cm = CityManager.get(serverLevel);
            int heartLevel = 1;
            if (cm.hasHeart()) {
                BlockEntity be = serverLevel.getBlockEntity(cm.getHeartPos());
                if (be instanceof CityHeartBlockEntity cityHeart) {
                    heartLevel = cityHeart.getHeartLevel();
                }
            }
            List<Long> linkedStorages = new ArrayList<>();
            for (BlockPos pos : cm.getLinkedStorages()) {
                linkedStorages.add(pos.asLong());
            }

            PacketDistributor.sendToPlayer(sp, new SyncEventsPayload(alertData, statusData, heartLevel, linkedStorages));
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    private String getWorkerStatus(WorkerEntity worker) {
        if (worker.isResting()) return "idle";
        if (worker.getWorkerJob() == WorkerJob.NONE) return "unassigned";
        return "working";
    }

    private String getWorkerProblem(WorkerEntity worker) {
        WorkerJob job = worker.getWorkerJob();
        if (job == WorkerJob.NONE) return "no_job";

        // Guard-specific status
        if (job.isGuard()) {
            var inv = worker.getInventory();
            ItemStack tool = inv.getStackInSlot(WorkerEntity.TOOL_SLOT);
            if (tool.isEmpty()) {
                return job == WorkerJob.WARRIOR ? "no_sword" :
                       job == WorkerJob.ARCHER ? "no_bow" : "no_potion";
            }
            if (worker.getGuardMode() == 1) {
                if (worker.getGuardTarget() == null) return "no_guard_target";
                return "guarding";
            }
            if (!worker.hasWorkArea()) return "no_area";
            return "patrolling";
        }

        // Check tool
        if (job == WorkerJob.LOGGER || job == WorkerJob.MINER || job == WorkerJob.FARMER || job == WorkerJob.FISHER) {
            var inv = worker.getInventory();
            boolean hasTool = false;
            for (int i = 0; i < WorkerEntity.INVENTORY_SIZE; i++) {
                ItemStack stack = inv.getStackInSlot(i);
                if (!stack.isEmpty() && stack.getMaxDamage() > 0) {
                    hasTool = true;
                    break;
                }
            }
            if (!hasTool) return "no_tool";
        }

        // Check storage
        if (worker.getOutputStoragePos() == null && job != WorkerJob.FORESTER) {
            return "no_storage";
        }

        if (!worker.hasInventorySpace() && job != WorkerJob.FORESTER) return "inventory_full";

        if (job == WorkerJob.FARMER && worker.getCropItem().isEmpty()) return "no_crop_selected";
        if (job == WorkerJob.FISHER && worker.getWorkTargetPos() == null) return "no_banner";
        if (job == WorkerJob.MINER && worker.getWorkTargetPos() == null) return "no_banner";

        if (worker.isResting()) return "no_work";
        return "";
    }
}
