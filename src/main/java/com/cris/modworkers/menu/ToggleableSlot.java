package com.cris.modworkers.menu;

import com.cris.modworkers.entity.WorkerEntity;
import com.cris.modworkers.worker.WorkerJob;

import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.*;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SaplingBlock;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.SlotItemHandler;

public class ToggleableSlot extends SlotItemHandler {
    private boolean slotActive = true;
    private final WorkerEntity worker;
    private final int slotIndex;

    public ToggleableSlot(IItemHandler handler, int index, int x, int y) {
        this(handler, index, x, y, null);
    }

    public ToggleableSlot(IItemHandler handler, int index, int x, int y, WorkerEntity worker) {
        super(handler, index, x, y);
        this.worker = worker;
        this.slotIndex = index;
    }

    public void setSlotActive(boolean active) {
        this.slotActive = active;
    }

    @Override
    public boolean isActive() {
        return slotActive;
    }

    @Override
    public boolean mayPlace(net.minecraft.world.item.ItemStack stack) {
        if (worker == null) return super.mayPlace(stack);
        if (slotIndex == WorkerEntity.TOOL_SLOT) {
            return isValidTool(stack, worker.getWorkerJob());
        }
        if (slotIndex == WorkerEntity.SECONDARY_SLOT) {
            return isValidSecondary(stack, worker.getWorkerJob());
        }
        // Regular inventory slots accept anything
        return super.mayPlace(stack);
    }

    private static boolean isValidTool(ItemStack stack, WorkerJob job) {
        return switch (job) {
            case LOGGER -> canChopLogs(stack);
            case FARMER -> isHoe(stack);
            case FISHER -> isFishingRod(stack);
            case MINER -> canMineStone(stack);
            case FORESTER, NONE -> true;
        };
    }

    private static boolean isValidSecondary(ItemStack stack, WorkerJob job) {
        if (job == WorkerJob.FARMER) {
            return stack.getItem() instanceof BlockItem bi && bi.getBlock() instanceof SaplingBlock
                    || isCropSeed(stack);
        }
        if (job == WorkerJob.MINER) {
            return stack.getItem() instanceof BlockItem;
        }
        // Spare tool: same validation as tool slot
        return isValidTool(stack, job);
    }

    private static boolean canChopLogs(ItemStack stack) {
        if (stack.getItem() instanceof AxeItem) return true;
        if (stack.is(net.minecraft.tags.ItemTags.AXES)) return true;
        return stack.getDestroySpeed(Blocks.OAK_LOG.defaultBlockState()) > 1.0f;
    }

    private static boolean canMineStone(ItemStack stack) {
        if (stack.getItem() instanceof PickaxeItem) return true;
        if (stack.is(net.minecraft.tags.ItemTags.PICKAXES)) return true;
        return stack.getDestroySpeed(Blocks.STONE.defaultBlockState()) > 1.0f;
    }

    private static boolean isHoe(ItemStack stack) {
        if (stack.getItem() instanceof HoeItem) return true;
        // Support modded hoes: check if tagged as hoe
        return stack.is(net.minecraft.tags.ItemTags.HOES);
    }

    private static boolean isFishingRod(ItemStack stack) {
        if (stack.getItem() instanceof FishingRodItem) return true;
        // Support modded rods: check registry path
        var key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        return key != null && key.getPath().contains("fishing_rod");
    }

    private static boolean isCropSeed(ItemStack stack) {
        Item item = stack.getItem();
        return item == Items.WHEAT_SEEDS || item == Items.CARROT || item == Items.POTATO
                || item == Items.BEETROOT_SEEDS || item == Items.MELON_SEEDS || item == Items.PUMPKIN_SEEDS;
    }
}
