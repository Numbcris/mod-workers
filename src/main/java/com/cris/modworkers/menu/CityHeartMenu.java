package com.cris.modworkers.menu;

import com.cris.modworkers.blockentity.CityHeartBlockEntity;
import com.cris.modworkers.init.ModMenuTypes;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import java.util.ArrayList;
import java.util.List;

public class CityHeartMenu extends AbstractContainerMenu {
    public static final int BTN_UPGRADE = 0;
    public static final int DATA_HEART_LEVEL = 0;
    public static final int DATA_HIRED_COUNT = 1;
    public static final int DATA_SIZE = 2;

    private final CityHeartBlockEntity blockEntity;
    private final ContainerLevelAccess access;
    private final ContainerData data;
    private final List<ToggleableSlot> depositSlotList = new ArrayList<>();

    // Client constructor
    public CityHeartMenu(int containerId, Inventory playerInventory, FriendlyByteBuf buf) {
        this(containerId, playerInventory, getBlockEntity(playerInventory, buf.readBlockPos()),
                new SimpleContainerData(DATA_SIZE));
    }

    // Server constructor
    public CityHeartMenu(int containerId, Inventory playerInventory, CityHeartBlockEntity blockEntity) {
        this(containerId, playerInventory, blockEntity, new ContainerData() {
            @Override
            public int get(int index) {
                return switch (index) {
                    case DATA_HEART_LEVEL -> blockEntity.getHeartLevel();
                    case DATA_HIRED_COUNT -> blockEntity.getHiredCount();
                    default -> 0;
                };
            }

            @Override
            public void set(int index, int value) {}

            @Override
            public int getCount() {
                return DATA_SIZE;
            }
        });
    }

    private CityHeartMenu(int containerId, Inventory playerInventory,
                           CityHeartBlockEntity blockEntity, ContainerData data) {
        super(ModMenuTypes.CITY_HEART.get(), containerId);
        this.blockEntity = blockEntity;
        this.access = ContainerLevelAccess.create(blockEntity.getLevel(), blockEntity.getBlockPos());
        this.data = data;

        // Deposit slots: left-aligned, 2 rows of 4
        var handler = blockEntity.getDepositSlots();
        for (int row = 0; row < 2; row++) {
            for (int col = 0; col < 4; col++) {
                ToggleableSlot slot = new ToggleableSlot(handler, row * 4 + col,
                        8 + col * 18, 42 + row * 18);
                depositSlotList.add(slot);
                addSlot(slot);
            }
        }

        // Player inventory (3 rows)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, 9 + row * 9 + col,
                        8 + col * 18, 108 + row * 18));
            }
        }

        // Hotbar
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col,
                    8 + col * 18, 166));
        }

        addDataSlots(data);
    }

    private static CityHeartBlockEntity getBlockEntity(Inventory inv, BlockPos pos) {
        BlockEntity be = inv.player.level().getBlockEntity(pos);
        if (be instanceof CityHeartBlockEntity cityHeart) {
            return cityHeart;
        }
        throw new IllegalStateException("No CityHeartBlockEntity at " + pos);
    }

    public CityHeartBlockEntity getBlockEntity() {
        return blockEntity;
    }

    public int getHeartLevel() {
        return data.get(DATA_HEART_LEVEL);
    }

    public int getHiredCount() {
        return data.get(DATA_HIRED_COUNT);
    }

    public boolean canUpgrade() {
        return getHeartLevel() < CityHeartBlockEntity.MAX_LEVEL;
    }

    public boolean hasRequiredMaterials() {
        if (!canUpgrade()) return false;
        var req = blockEntity.getRequiredMaterials();
        for (ItemStack required : req.items()) {
            int remaining = required.getCount();
            for (int i = 0; i < CityHeartBlockEntity.DEPOSIT_SLOTS; i++) {
                ItemStack slotStack = blockEntity.getDepositSlots().getStackInSlot(i);
                if (ItemStack.isSameItemSameComponents(slotStack, required)) {
                    remaining -= slotStack.getCount();
                }
            }
            if (remaining > 0) return false;
        }
        return true;
    }

    public int getHiringCostLevels() {
        return getHiredCount() + 1;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id == BTN_UPGRADE) {
            if (blockEntity.tryUpgrade()) {
                return true;
            }
        }
        return false;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);

        if (slot.hasItem()) {
            ItemStack slotStack = slot.getItem();
            result = slotStack.copy();

            int depositEnd = CityHeartBlockEntity.DEPOSIT_SLOTS;

            if (index < depositEnd) {
                if (!this.moveItemStackTo(slotStack, depositEnd, this.slots.size(), true)) {
                    return ItemStack.EMPTY;
                }
            } else {
                if (!this.moveItemStackTo(slotStack, 0, depositEnd, false)) {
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

    public void setDepositSlotsActive(boolean active) {
        for (ToggleableSlot slot : depositSlotList) {
            slot.setSlotActive(active);
        }
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(this.access, player, blockEntity.getBlockState().getBlock());
    }
}
