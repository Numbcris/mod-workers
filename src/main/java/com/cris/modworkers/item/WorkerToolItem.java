package com.cris.modworkers.item;

import com.cris.modworkers.block.CityHeartBlock;
import com.cris.modworkers.block.FishingBannerBlock;
import com.cris.modworkers.blockentity.CityHeartBlockEntity;
import com.cris.modworkers.blockentity.FishingBannerBlockEntity;
import com.cris.modworkers.city.CityManager;
import com.cris.modworkers.client.StorageAssignScreen;
import com.cris.modworkers.entity.WorkerEntity;
import com.cris.modworkers.menu.WorkerMenu;
import com.cris.modworkers.worker.WorkerJob;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class WorkerToolItem extends Item {

    private static final Map<UUID, UUID> selectedWorkers = new HashMap<>();
    private static final Map<UUID, Component> selectedWorkerNames = new HashMap<>();

    // Link-storage mode: player UUID → heart BlockPos (tracked on both sides independently)
    private static final Map<UUID, BlockPos> linkStorageModeClient = new HashMap<>();
    private static final Map<UUID, BlockPos> linkStorageModeServer = new HashMap<>();

    public WorkerToolItem(Properties properties) {
        super(properties);
    }

    @Nullable
    public static UUID getSelectedWorker(Player player) {
        return selectedWorkers.get(player.getUUID());
    }

    public static void selectWorker(Player player, UUID workerUUID, Component name) {
        selectedWorkers.put(player.getUUID(), workerUUID);
        selectedWorkerNames.put(player.getUUID(), name);
    }

    @Nullable
    public static Component getSelectedWorkerName(Player player) {
        return selectedWorkerNames.getOrDefault(player.getUUID(), Component.literal("Worker"));
    }

    public static void clearSelection(Player player) {
        selectedWorkers.remove(player.getUUID());
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockState state = level.getBlockState(context.getClickedPos());
        Player player = context.getPlayer();

        if (player == null) return InteractionResult.PASS;

        // City Heart: open menu, or Shift+Click to enter link-storage mode
        if (state.getBlock() instanceof CityHeartBlock) {
            UUID pid = player.getUUID();
            if (player.isShiftKeyDown()) {
                if (level.isClientSide) {
                    if (linkStorageModeClient.containsKey(pid)) {
                        linkStorageModeClient.remove(pid);
                        player.displayClientMessage(
                                Component.translatable("message.modworkers.link_mode_cancelled"), true);
                    } else {
                        linkStorageModeClient.put(pid, context.getClickedPos());
                        player.displayClientMessage(
                                Component.translatable("message.modworkers.link_mode_active"), true);
                    }
                } else {
                    if (linkStorageModeServer.containsKey(pid)) {
                        linkStorageModeServer.remove(pid);
                    } else {
                        linkStorageModeServer.put(pid, context.getClickedPos());
                    }
                }
            } else {
                if (!level.isClientSide) {
                    BlockEntity be = level.getBlockEntity(context.getClickedPos());
                    if (be instanceof CityHeartBlockEntity cityHeart) {
                        ((ServerPlayer) player).openMenu(cityHeart, context.getClickedPos());
                    }
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        // Fishing Banner: assign nearest unassigned fisher
        if (state.getBlock() instanceof FishingBannerBlock) {
            if (!level.isClientSide && level instanceof ServerLevel serverLevel) {
                BlockEntity be = level.getBlockEntity(context.getClickedPos());
                if (be instanceof FishingBannerBlockEntity banner) {
                    handleBannerClick(serverLevel, player, banner, context.getClickedPos());
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        // Mining Banner: assign nearest unassigned miner
        if (state.getBlock() instanceof com.cris.modworkers.block.MiningBannerBlock) {
            if (!level.isClientSide && level instanceof ServerLevel serverLevel) {
                BlockEntity be = level.getBlockEntity(context.getClickedPos());
                if (be instanceof com.cris.modworkers.blockentity.MiningBannerBlockEntity banner) {
                    handleMiningBannerClick(serverLevel, player, banner, context.getClickedPos());
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        // Storage block: link to city OR assign to selected worker
        if (level.getCapability(Capabilities.ItemHandler.BLOCK, context.getClickedPos(), null) != null) {
            UUID pid = player.getUUID();

            // Link-storage mode (client: suppress normal UI; server: do the actual linking)
            if (level.isClientSide && linkStorageModeClient.containsKey(pid)) {
                linkStorageModeClient.remove(pid);
                return InteractionResult.sidedSuccess(true);
            }
            if (!level.isClientSide) {
                BlockPos heartPos = linkStorageModeServer.remove(pid);
                if (heartPos != null) {
                    BlockEntity heartBe = level.getBlockEntity(heartPos);
                    if (heartBe instanceof CityHeartBlockEntity cityHeart) {
                        BlockPos storagePos = context.getClickedPos();
                        if (cityHeart.isBlockInRange(storagePos.getX(), storagePos.getZ())) {
                            CityManager.get((ServerLevel) level).addLinkedStorage(storagePos);
                            player.displayClientMessage(
                                    Component.translatable("message.modworkers.storage_linked")
                                            .withStyle(ChatFormatting.GREEN), true);
                        } else {
                            player.displayClientMessage(
                                    Component.translatable("message.modworkers.storage_out_of_range")
                                            .withStyle(ChatFormatting.RED), true);
                        }
                    }
                    return InteractionResult.CONSUME;
                }
            }

            // Normal behavior: assign storage to selected worker
            UUID selectedUUID = getSelectedWorker(player);
            if (selectedUUID != null) {
                if (level.isClientSide) {
                    Component workerName = getSelectedWorkerName(player);
                    Minecraft.getInstance().setScreen(new StorageAssignScreen(
                            selectedUUID, workerName, context.getClickedPos()));
                }
            } else {
                if (!level.isClientSide) {
                    player.displayClientMessage(
                            Component.translatable("message.modworkers.select_worker_first")
                                    .withStyle(ChatFormatting.RED), false);
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        return InteractionResult.PASS;
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (!(target instanceof WorkerEntity worker)) return InteractionResult.PASS;

        // Shift+click = select worker for storage assignment
        if (player.isShiftKeyDown()) {
            {
                Component name = worker.getCustomName() != null ? worker.getCustomName() : Component.literal("???");
                selectWorker(player, worker.getUUID(), name);
                player.displayClientMessage(
                        Component.translatable("message.modworkers.worker_selected", name)
                                .withStyle(ChatFormatting.GREEN), false);
            }
            return InteractionResult.sidedSuccess(player.level().isClientSide);
        }

        // Normal click = open worker menu (job + inventory)
        if (!player.level().isClientSide) {
            ((ServerPlayer) player).openMenu(
                    new net.minecraft.world.SimpleMenuProvider(
                            (id, inv, p) -> new WorkerMenu(id, inv, worker),
                            worker.getCustomName() != null ? worker.getCustomName() : Component.literal("Worker")),
                    buf -> { buf.writeInt(worker.getId()); buf.writeUtf(worker.getCropItem()); buf.writeUtf(worker.getAnimalType()); });
        }
        return InteractionResult.sidedSuccess(player.level().isClientSide);
    }

    private void handleBannerClick(ServerLevel serverLevel, Player player, FishingBannerBlockEntity banner, BlockPos bannerPos) {
        if (banner.getAssignedWorker() != null) {
            Entity existing = serverLevel.getEntity(banner.getAssignedWorker());
            if (existing instanceof WorkerEntity w) {
                Component name = w.getCustomName() != null ? w.getCustomName() : Component.literal("???");
                player.displayClientMessage(
                        Component.translatable("message.modworkers.banner_assigned_to", name)
                                .withStyle(ChatFormatting.YELLOW), false);
                return;
            }
            banner.setAssignedWorker(null);
        }

        List<WorkerEntity> fishers = serverLevel.getEntitiesOfClass(WorkerEntity.class,
                new AABB(bannerPos).inflate(32),
                w -> w.getWorkerJob() == WorkerJob.FISHER && w.getWorkTargetPos() == null);

        if (fishers.isEmpty()) {
            player.displayClientMessage(
                    Component.translatable("message.modworkers.no_available_fisher")
                            .withStyle(ChatFormatting.RED), false);
            return;
        }

        fishers.sort((a, b) -> Double.compare(a.distanceToSqr(bannerPos.getCenter()), b.distanceToSqr(bannerPos.getCenter())));
        WorkerEntity fisher = fishers.getFirst();

        banner.setAssignedWorker(fisher.getUUID());
        fisher.setWorkTargetPos(bannerPos);

        Component name = fisher.getCustomName() != null ? fisher.getCustomName() : Component.literal("???");
        player.displayClientMessage(
                Component.translatable("message.modworkers.banner_assigned", name)
                        .withStyle(ChatFormatting.GREEN), false);
    }

    private void handleMiningBannerClick(ServerLevel serverLevel, Player player,
                                        com.cris.modworkers.blockentity.MiningBannerBlockEntity banner, BlockPos bannerPos) {
        if (banner.getAssignedWorker() != null) {
            Entity existing = serverLevel.getEntity(banner.getAssignedWorker());
            if (existing instanceof WorkerEntity w) {
                Component name = w.getCustomName() != null ? w.getCustomName() : Component.literal("???");
                player.displayClientMessage(
                        Component.translatable("message.modworkers.banner_assigned_to", name)
                                .withStyle(ChatFormatting.YELLOW), false);
                return;
            }
            banner.setAssignedWorker(null);
        }

        // Find all idle miners and send list to client for selection
        List<WorkerEntity> miners = serverLevel.getEntitiesOfClass(WorkerEntity.class,
                new AABB(bannerPos).inflate(512),
                w -> w.getWorkerJob() == WorkerJob.MINER && w.getWorkTargetPos() == null);

        java.util.List<com.cris.modworkers.network.SyncMinersPayload.MinerEntry> entries = new java.util.ArrayList<>();
        for (WorkerEntity miner : miners) {
            String name = miner.getCustomName() != null ? miner.getCustomName().getString() : "Miner";
            entries.add(new com.cris.modworkers.network.SyncMinersPayload.MinerEntry(miner.getId(), name));
        }

        if (player instanceof ServerPlayer sp) {
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(sp,
                    new com.cris.modworkers.network.SyncMinersPayload(bannerPos, entries));
        }
    }

    @Nullable
    private Entity findEntityByUUID(Level level, Player player, UUID uuid) {
        for (Entity e : level.getEntities(player, player.getBoundingBox().inflate(32))) {
            if (e.getUUID().equals(uuid)) return e;
        }
        return null;
    }
}
