package com.cris.modworkers.client.jei;

import com.cris.modworkers.ModWorkers;
import com.cris.modworkers.client.StorageCraftScreen;
import com.cris.modworkers.init.ModMenuTypes;
import com.cris.modworkers.menu.StorageCraftMenu;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * JEI integration — loaded only when JEI is installed.
 * Provides:
 *  - Recipe transfer ([+] button in JEI fills the 3×3 crafting grid)
 *  - Ghost ingredient dragging (drag individual items from JEI into crafting slots)
 */
@JeiPlugin
public class ModJeiPlugin implements IModPlugin {

    @Override
    public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath(ModWorkers.MODID, "jei_plugin");
    }

    @Override
    public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
        // Allows JEI's [+] button to fill the crafting grid from the player's inventory
        registration.addRecipeTransferHandler(
                StorageCraftMenu.class,
                ModMenuTypes.STORAGE_CRAFT.get(),
                RecipeTypes.CRAFTING,
                StorageCraftMenu.SLOT_CRAFT_START, // first craft input slot (0)
                9,                                  // number of craft input slots
                StorageCraftMenu.SLOT_INV_START,    // first player inventory slot (10)
                36                                  // number of inventory slots (27 main + 9 hotbar)
        );
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        // Ghost ingredient handler: lets you drag individual items from JEI into crafting slots
        registration.addGhostIngredientHandler(StorageCraftScreen.class, new CraftGridGhostHandler());
    }

    // -------------------------------------------------------------------------

    private static class CraftGridGhostHandler implements IGhostIngredientHandler<StorageCraftScreen> {

        @Override
        public <I> List<Target<I>> getTargetsTyped(StorageCraftScreen screen,
                                                    ITypedIngredient<I> ingredient,
                                                    boolean doStart) {
            if (!(ingredient.getIngredient() instanceof ItemStack)) return List.of();

            List<Target<I>> targets = new ArrayList<>(9);
            for (int idx = 0; idx < 9; idx++) {
                final int slotIdx = idx;
                final Rect2i area = new Rect2i(
                        screen.getCraftSlotX(slotIdx),
                        screen.getCraftSlotY(slotIdx),
                        screen.getSlotSize(),
                        screen.getSlotSize()
                );
                targets.add(new Target<>() {
                    @Override public Rect2i getArea() { return area; }
                    @Override
                    public void accept(I ing) {
                        if (ing instanceof ItemStack stack) screen.setGhostSlot(slotIdx, stack);
                    }
                });
            }
            return targets;
        }

        @Override
        public void onComplete() {}
    }
}
