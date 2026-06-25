package com.cris.modworkers.blockentity;

import com.cris.modworkers.entity.WorkerEntity;
import com.cris.modworkers.init.ModBlockEntities;
import com.cris.modworkers.init.ModEntities;
import com.cris.modworkers.menu.CityHeartMenu;
import com.cris.modworkers.worker.WorkerJob;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class CityHeartBlockEntity extends BlockEntity implements MenuProvider {
    public static final int MAX_LEVEL = 5;
    public static final int DEPOSIT_SLOTS = 8;

    private int heartLevel = 1;
    private final Set<Long> forcedChunks = new HashSet<>();
    private final Set<UUID> hiredWorkers = new HashSet<>();
    private final ItemStackHandler depositSlots = new ItemStackHandler(DEPOSIT_SLOTS);

    public CityHeartBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CITY_HEART.get(), pos, state);
    }

    // --- Level & Upgrade ---

    public int getHeartLevel() {
        return heartLevel;
    }

    public int getChunkRadius() {
        return switch (heartLevel) {
            case 1 -> 3;
            case 2 -> 5;
            case 3 -> 7;
            case 4 -> 11;
            case 5 -> 15;
            default -> 3;
        };
    }

    public int getRangeMinX() {
        int heartChunkX = worldPosition.getX() >> 4;
        int half = getChunkRadius() / 2;
        return (heartChunkX - half) * 16;
    }

    public int getRangeMinZ() {
        int heartChunkZ = worldPosition.getZ() >> 4;
        int half = getChunkRadius() / 2;
        return (heartChunkZ - half) * 16;
    }

    public int getRangeMaxX() {
        int heartChunkX = worldPosition.getX() >> 4;
        int half = getChunkRadius() / 2;
        return (heartChunkX + half + 1) * 16;
    }

    public int getRangeMaxZ() {
        int heartChunkZ = worldPosition.getZ() >> 4;
        int half = getChunkRadius() / 2;
        return (heartChunkZ + half + 1) * 16;
    }

    public boolean isBlockInRange(int x, int z) {
        return x >= getRangeMinX() && x < getRangeMaxX()
                && z >= getRangeMinZ() && z < getRangeMaxZ();
    }

    // --- Chunk Loading ---

    public Set<Long> getForcedChunks() {
        return forcedChunks;
    }

    public boolean isChunkForced(int chunkX, int chunkZ) {
        return forcedChunks.contains(encodeChunk(chunkX, chunkZ));
    }

    public void toggleChunk(ServerLevel level, int chunkX, int chunkZ) {
        long key = encodeChunk(chunkX, chunkZ);
        if (forcedChunks.contains(key)) {
            forcedChunks.remove(key);
            com.cris.modworkers.ModWorkers.CHUNK_TICKET.forceChunk(
                    level, worldPosition, chunkX, chunkZ, false, true);
        } else {
            forcedChunks.add(key);
            com.cris.modworkers.ModWorkers.CHUNK_TICKET.forceChunk(
                    level, worldPosition, chunkX, chunkZ, true, true);
        }
        setChanged();
    }

    public void releaseAllChunks(ServerLevel level) {
        for (long key : new HashSet<>(forcedChunks)) {
            int cx = decodeChunkX(key);
            int cz = decodeChunkZ(key);
            com.cris.modworkers.ModWorkers.CHUNK_TICKET.forceChunk(
                    level, worldPosition, cx, cz, false, true);
        }
        forcedChunks.clear();
    }

    public static long encodeChunk(int cx, int cz) {
        return ((long) cx << 32) | (cz & 0xFFFFFFFFL);
    }

    public static int decodeChunkX(long key) {
        return (int) (key >> 32);
    }

    public static int decodeChunkZ(long key) {
        return (int) key;
    }

    public boolean canUpgrade() {
        return heartLevel < MAX_LEVEL;
    }

    public record MaterialRequirement(ItemStack[] items) {
        public static final MaterialRequirement EMPTY = new MaterialRequirement(new ItemStack[0]);
    }

    public MaterialRequirement getRequiredMaterials() {
        return switch (heartLevel + 1) {
            case 2 -> new MaterialRequirement(new ItemStack[]{
                    new ItemStack(Items.COPPER_BLOCK, 3),
                    new ItemStack(Items.IRON_BLOCK, 1)
            });
            case 3 -> new MaterialRequirement(new ItemStack[]{
                    new ItemStack(Items.IRON_BLOCK, 4),
                    new ItemStack(Items.GOLD_BLOCK, 1)
            });
            case 4 -> new MaterialRequirement(new ItemStack[]{
                    new ItemStack(Items.GOLD_BLOCK, 5),
                    new ItemStack(Items.DIAMOND_BLOCK, 1)
            });
            case 5 -> new MaterialRequirement(new ItemStack[]{
                    new ItemStack(Items.DIAMOND_BLOCK, 6),
                    new ItemStack(Items.NETHERITE_BLOCK, 1),
                    new ItemStack(Items.NETHER_STAR, 1)
            });
            default -> MaterialRequirement.EMPTY;
        };
    }

    public boolean tryUpgrade() {
        if (!canUpgrade()) return false;

        MaterialRequirement req = getRequiredMaterials();
        // Check if deposit slots contain all required materials
        for (ItemStack required : req.items()) {
            int remaining = required.getCount();
            for (int i = 0; i < DEPOSIT_SLOTS; i++) {
                ItemStack slotStack = depositSlots.getStackInSlot(i);
                if (ItemStack.isSameItemSameComponents(slotStack, required)) {
                    remaining -= slotStack.getCount();
                }
            }
            if (remaining > 0) return false;
        }

        // Consume materials
        for (ItemStack required : req.items()) {
            int toConsume = required.getCount();
            for (int i = 0; i < DEPOSIT_SLOTS && toConsume > 0; i++) {
                ItemStack slotStack = depositSlots.getStackInSlot(i);
                if (ItemStack.isSameItemSameComponents(slotStack, required)) {
                    int take = Math.min(toConsume, slotStack.getCount());
                    depositSlots.extractItem(i, take, false);
                    toConsume -= take;
                }
            }
        }

        heartLevel++;
        syncToClient();
        return true;
    }

    // --- Cleanup dead workers ---

    public void tickServer(ServerLevel serverLevel) {
        if (serverLevel.getGameTime() % 100 != 0) return; // every 5 seconds

        // Ensure this heart is registered in CityManager
        com.cris.modworkers.city.CityManager cm = com.cris.modworkers.city.CityManager.get(serverLevel);
        if (!cm.hasHeart() || !cm.getHeartPos().equals(worldPosition)) {
            cm.setHeartPos(worldPosition);
        }

        boolean changed = hiredWorkers.removeIf(uuid -> {
            Entity entity = serverLevel.getEntity(uuid);
            return entity == null || !entity.isAlive();
        });
        if (changed) syncToClient();
    }

    // --- Hiring ---

    public int getHiredCount() {
        return hiredWorkers.size();
    }

    public int getHiringCostLevels() {
        return hiredWorkers.size() + 1;
    }

    public boolean canPlayerAffordHire(Player player) {
        if (player.getAbilities().instabuild) return true;
        return player.experienceLevel >= getHiringCostLevels();
    }

    @Nullable
    public WorkerEntity hireWorker(String name, WorkerJob job, Player player) {
        if (!(level instanceof ServerLevel serverLevel)) return null;
        if (!canPlayerAffordHire(player)) return null;

        int cost = getHiringCostLevels();
        if (!player.getAbilities().instabuild) {
            player.giveExperienceLevels(-cost);
        }

        WorkerEntity worker = ModEntities.WORKER.get().create(serverLevel);
        if (worker == null) return null;

        BlockPos spawnPos = worldPosition.offset(2, 0, 0);
        worker.moveTo(spawnPos.getX() + 0.5, spawnPos.getY(), spawnPos.getZ() + 0.5, 0, 0);
        worker.setCustomName(Component.literal(name));
        worker.setCustomNameVisible(true);
        worker.setHomeHeartPos(worldPosition);
        worker.setWorkerJob(job);
        worker.setPersistenceRequired();

        serverLevel.addFreshEntity(worker);
        hiredWorkers.add(worker.getUUID());
        syncToClient();

        return worker;
    }

    public void removeWorker(UUID workerId) {
        hiredWorkers.remove(workerId);
        setChanged();
    }

    public Set<UUID> getHiredWorkers() {
        return hiredWorkers;
    }

    // --- Storage / Drop ---

    public ItemStackHandler getDepositSlots() {
        return depositSlots;
    }

    public void dropContents(Level level, BlockPos pos) {
        for (int i = 0; i < DEPOSIT_SLOTS; i++) {
            ItemStack stack = depositSlots.getStackInSlot(i);
            if (!stack.isEmpty()) {
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack);
            }
        }
    }

    // --- Menu ---

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.modworkers.city_heart");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new CityHeartMenu(containerId, playerInventory, this);
    }

    // --- Sync to client ---

    private void syncToClient() {
        if (level != null && !level.isClientSide) {
            setChanged();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    // --- NBT ---

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("HeartLevel", heartLevel);
        tag.putLongArray("ForcedChunks", forcedChunks.stream().mapToLong(Long::longValue).toArray());
        tag.put("DepositSlots", depositSlots.serializeNBT(registries));

        ListTag workerList = new ListTag();
        for (UUID uuid : hiredWorkers) {
            workerList.add(NbtUtils.createUUID(uuid));
        }
        tag.put("HiredWorkers", workerList);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        heartLevel = tag.getInt("HeartLevel");
        if (heartLevel < 1) heartLevel = 1;
        if (heartLevel > MAX_LEVEL) heartLevel = MAX_LEVEL;
        forcedChunks.clear();
        if (tag.contains("ForcedChunks")) {
            for (long key : tag.getLongArray("ForcedChunks")) {
                forcedChunks.add(key);
            }
        }

        if (tag.contains("DepositSlots")) {
            depositSlots.deserializeNBT(registries, tag.getCompound("DepositSlots"));
        }

        hiredWorkers.clear();
        if (tag.contains("HiredWorkers")) {
            ListTag workerList = tag.getList("HiredWorkers", Tag.TAG_INT_ARRAY);
            for (Tag t : workerList) {
                hiredWorkers.add(NbtUtils.loadUUID(t));
            }
        }
    }
}
