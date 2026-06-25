package com.cris.modworkers.menu;

import com.cris.modworkers.entity.WorkerEntity;
import com.cris.modworkers.init.ModMenuTypes;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;

import java.util.ArrayList;
import java.util.List;

public class WorkerMenu extends AbstractContainerMenu {

    public static final int DATA_JOB = 0;
    public static final int DATA_HAS_OUTPUT = 1;
    public static final int DATA_OUT_X = 2;
    public static final int DATA_OUT_Y = 3;
    public static final int DATA_OUT_Z = 4;
    public static final int DATA_GUARD_MODE = 5;
    public static final int DATA_SIZE = 6;

    private final WorkerEntity worker;
    private final ContainerData data;
    private final List<ToggleableSlot> workerSlots = new ArrayList<>();
    private final List<ToggleableSlot> playerSlots = new ArrayList<>();
    private String initialCropItem = "";
    private String initialAnimalType = "";

    // Client constructor
    public WorkerMenu(int containerId, Inventory playerInventory, FriendlyByteBuf buf) {
        this(containerId, playerInventory, getWorkerEntity(playerInventory, buf.readInt()),
                new SimpleContainerData(DATA_SIZE));
        this.initialCropItem = buf.readUtf();
        this.initialAnimalType = buf.readUtf();
    }

    // Server constructor
    public WorkerMenu(int containerId, Inventory playerInventory, WorkerEntity worker) {
        this(containerId, playerInventory, worker, new ContainerData() {
            @Override
            public int get(int index) {
                return switch (index) {
                    case DATA_JOB -> worker.getWorkerJob().ordinal();
                    case DATA_HAS_OUTPUT -> worker.getOutputStoragePos() != null ? 1 : 0;
                    case DATA_OUT_X -> worker.getOutputStoragePos() != null ? worker.getOutputStoragePos().getX() : 0;
                    case DATA_OUT_Y -> worker.getOutputStoragePos() != null ? worker.getOutputStoragePos().getY() : 0;
                    case DATA_OUT_Z -> worker.getOutputStoragePos() != null ? worker.getOutputStoragePos().getZ() : 0;
                    case DATA_GUARD_MODE -> worker.getGuardMode();
                    default -> 0;
                };
            }
            @Override
            public void set(int index, int value) {}
            @Override
            public int getCount() { return DATA_SIZE; }
        });
    }

    private WorkerMenu(int containerId, Inventory playerInventory, WorkerEntity worker, ContainerData data) {
        super(ModMenuTypes.WORKER.get(), containerId);
        this.worker = worker;
        this.data = data;

        // Worker inventory: slot 0 = tool, slot 1 = seed/spare, slots 2-9 = general
        var inv = worker.getInventory();
        // Slot 0: tool
        ToggleableSlot toolSlot = new ToggleableSlot(inv, 0, 8, 32, worker);
        workerSlots.add(toolSlot);
        addSlot(toolSlot);
        // Slot 1: seed/spare
        ToggleableSlot seedSlot = new ToggleableSlot(inv, 1, 8, 52, worker);
        workerSlots.add(seedSlot);
        addSlot(seedSlot);
        // Slots 2-9: general inventory (2 rows of 4)
        for (int i = 2; i < 10; i++) {
            int col = (i - 2) % 4;
            int row = (i - 2) / 4;
            ToggleableSlot slot = new ToggleableSlot(inv, i, 36 + col * 18, 32 + row * 18, worker);
            workerSlots.add(slot);
            addSlot(slot);
        }

        // Armor slots 10-13 (helmet, chest, legs, boots — top to bottom)
        // Positioned to the left of the main UI panel (negative x)
        for (int i = 0; i < 4; i++) {
            ToggleableSlot armorSlot = new ToggleableSlot(inv, 10 + i, -25, 33 + i * 18, worker);
            armorSlot.setSlotActive(false);
            workerSlots.add(armorSlot);
            addSlot(armorSlot);
        }

        // Player inventory
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                ToggleableSlot ps = new ToggleableSlot(
                        new net.neoforged.neoforge.items.wrapper.InvWrapper(playerInventory),
                        9 + row * 9 + col, 8 + col * 18, 84 + row * 18);
                playerSlots.add(ps);
                addSlot(ps);
            }
        }

        // Hotbar
        for (int col = 0; col < 9; col++) {
            ToggleableSlot ps = new ToggleableSlot(
                    new net.neoforged.neoforge.items.wrapper.InvWrapper(playerInventory),
                    col, 8 + col * 18, 142);
            playerSlots.add(ps);
            addSlot(ps);
        }

        addDataSlots(data);
    }

    private static WorkerEntity getWorkerEntity(Inventory inv, int entityId) {
        Entity entity = inv.player.level().getEntity(entityId);
        if (entity instanceof WorkerEntity worker) return worker;
        throw new IllegalStateException("No WorkerEntity with id " + entityId);
    }

    public WorkerEntity getWorker() {
        return worker;
    }

    public int getWorkerJob() {
        return data.get(DATA_JOB);
    }

    public int getGuardMode() {
        return data.get(DATA_GUARD_MODE);
    }

    public String getInitialCropItem() {
        return initialCropItem;
    }

    public String getInitialAnimalType() {
        return initialAnimalType;
    }

    public boolean hasOutputStorage() {
        return data.get(DATA_HAS_OUTPUT) == 1;
    }

    public net.minecraft.core.BlockPos getOutputStoragePos() {
        if (!hasOutputStorage()) return null;
        return new net.minecraft.core.BlockPos(data.get(DATA_OUT_X), data.get(DATA_OUT_Y), data.get(DATA_OUT_Z));
    }

    public void setWorkerSlotsActive(boolean active) {
        for (ToggleableSlot slot : workerSlots) {
            slot.setSlotActive(active);
        }
    }

    public void setPlayerSlotsActive(boolean active) {
        for (ToggleableSlot slot : playerSlots) {
            slot.setSlotActive(active);
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);

        if (slot.hasItem()) {
            ItemStack slotStack = slot.getItem();
            result = slotStack.copy();

            if (index < WorkerEntity.INVENTORY_SIZE) {
                if (!this.moveItemStackTo(slotStack, WorkerEntity.INVENTORY_SIZE, this.slots.size(), true)) {
                    return ItemStack.EMPTY;
                }
            } else {
                if (!this.moveItemStackTo(slotStack, 0, WorkerEntity.INVENTORY_SIZE, false)) {
                    return ItemStack.EMPTY;
                }
            }

            if (slotStack.isEmpty()) {
                slot.set(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
        }

        return result;
    }

    @Override
    public boolean stillValid(Player player) {
        return worker.isAlive() && player.distanceToSqr(worker) < 64;
    }
}
