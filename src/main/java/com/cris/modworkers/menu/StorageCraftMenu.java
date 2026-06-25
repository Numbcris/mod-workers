package com.cris.modworkers.menu;

import com.cris.modworkers.init.ModMenuTypes;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class StorageCraftMenu extends AbstractContainerMenu {

    // Panel / slot layout constants (relative to panel top-left)
    public static final int PANEL_W  = 360;
    public static final int PANEL_H  = 272;
    public static final int CRAFT_X  = 178;
    public static final int CRAFT_Y  = 24;
    public static final int SLOT_SZ  = 18;
    public static final int RESULT_X = CRAFT_X + 3 * SLOT_SZ + 20;  // 252
    public static final int RESULT_Y = CRAFT_Y + SLOT_SZ;            // 42
    public static final int INV_X    = (PANEL_W - 9 * SLOT_SZ) / 2; // 99
    public static final int INV_Y    = 188;
    public static final int HOTBAR_Y = INV_Y + 3 * SLOT_SZ + 4;     // 246

    // Slot index ranges
    public static final int SLOT_CRAFT_START = 0;   // 0-8
    public static final int SLOT_RESULT      = 9;
    public static final int SLOT_INV_START   = 10;  // 10-36
    public static final int SLOT_HOTBAR_START = 37; // 37-45

    public final TransientCraftingContainer craftSlots;
    private final ResultContainer resultSlots = new ResultContainer();
    private final Level level;
    private final Player player;

    // Server constructor (via openMenu)
    public StorageCraftMenu(int id, Inventory playerInv) {
        super(ModMenuTypes.STORAGE_CRAFT.get(), id);
        this.level  = playerInv.player.level();
        this.player = playerInv.player;
        this.craftSlots = new TransientCraftingContainer(this, 3, 3);
        setupSlots(playerInv);
    }

    // Client constructor (via IMenuTypeExtension from network buf)
    public StorageCraftMenu(int id, Inventory playerInv, FriendlyByteBuf buf) {
        this(id, playerInv);
    }

    private void setupSlots(Inventory playerInv) {
        // Craft input slots 0-8
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                addSlot(new Slot(craftSlots, col + row * 3,
                        CRAFT_X + col * SLOT_SZ,
                        CRAFT_Y + row * SLOT_SZ));
            }
        }

        // Result slot 9
        addSlot(new ResultSlot(player, craftSlots, resultSlots, 0, RESULT_X, RESULT_Y) {
            @Override
            public void onTake(Player p, ItemStack stack) {
                super.onTake(p, stack);
                slotsChanged(craftSlots); // recompute after crafting
            }
        });

        // Player main inventory slots 10-36
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInv, col + row * 9 + 9,
                        INV_X + col * SLOT_SZ,
                        INV_Y + row * SLOT_SZ));
            }
        }

        // Hotbar slots 37-45
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInv, col, INV_X + col * SLOT_SZ, HOTBAR_Y));
        }
    }

    @Override
    public void slotsChanged(Container container) {
        updateResult();
    }

    private void updateResult() {
        List<ItemStack> items = new ArrayList<>(9);
        for (int i = 0; i < 9; i++) items.add(craftSlots.getItem(i));
        CraftingInput input = CraftingInput.of(3, 3, items);
        Optional<RecipeHolder<CraftingRecipe>> recipe = level.getRecipeManager()
                .getRecipeFor(RecipeType.CRAFTING, input, level);
        if (recipe.isPresent()) {
            ItemStack result = recipe.get().value().assemble(input, level.registryAccess());
            resultSlots.setItem(0, result);
        } else {
            resultSlots.setItem(0, ItemStack.EMPTY);
        }
        getSlot(SLOT_RESULT).set(resultSlots.getItem(0));
        broadcastChanges();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = slots.get(index);

        if (slot.hasItem()) {
            ItemStack stack = slot.getItem();
            result = stack.copy();

            if (index == SLOT_RESULT) {
                if (!moveItemStackTo(stack, SLOT_INV_START, SLOT_HOTBAR_START + 9, true)) return ItemStack.EMPTY;
                slot.onQuickCraft(stack, result);
            } else if (index >= SLOT_CRAFT_START && index < SLOT_RESULT) {
                if (!moveItemStackTo(stack, SLOT_INV_START, SLOT_HOTBAR_START + 9, false)) return ItemStack.EMPTY;
            } else if (index >= SLOT_INV_START && index < SLOT_HOTBAR_START) {
                // Main inv → try hotbar
                if (!moveItemStackTo(stack, SLOT_HOTBAR_START, SLOT_HOTBAR_START + 9, false)) return ItemStack.EMPTY;
            } else if (index >= SLOT_HOTBAR_START && index < SLOT_HOTBAR_START + 9) {
                // Hotbar → try main inv
                if (!moveItemStackTo(stack, SLOT_INV_START, SLOT_HOTBAR_START, false)) return ItemStack.EMPTY;
            }

            if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
            else slot.setChanged();

            if (stack.getCount() == result.getCount()) return ItemStack.EMPTY;
            slot.onTake(player, stack);
        }

        return result;
    }

    @Override
    public boolean stillValid(Player player) { return true; }

    @Override
    public void removed(Player player) {
        super.removed(player);
        // Return items in craft slots to player inventory
        for (int i = 0; i < craftSlots.getContainerSize(); i++) {
            ItemStack stack = craftSlots.getItem(i);
            if (!stack.isEmpty()) {
                if (!player.getInventory().add(stack)) {
                    player.drop(stack, false);
                }
            }
        }
    }
}
