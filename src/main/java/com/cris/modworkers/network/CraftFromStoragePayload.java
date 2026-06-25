package com.cris.modworkers.network;

import com.cris.modworkers.ModWorkers;
import com.cris.modworkers.city.CityManager;

import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public record CraftFromStoragePayload(List<ItemStack> craftingSlots) implements CustomPacketPayload {

    public static final Type<CraftFromStoragePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ModWorkers.MODID, "craft_from_storage"));

    public static final StreamCodec<RegistryFriendlyByteBuf, CraftFromStoragePayload> STREAM_CODEC =
            StreamCodec.of(CraftFromStoragePayload::write, CraftFromStoragePayload::read);

    private static void write(RegistryFriendlyByteBuf buf, CraftFromStoragePayload payload) {
        for (int i = 0; i < 9; i++) {
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf,
                    i < payload.craftingSlots().size() ? payload.craftingSlots().get(i) : ItemStack.EMPTY);
        }
    }

    private static CraftFromStoragePayload read(RegistryFriendlyByteBuf buf) {
        List<ItemStack> slots = new ArrayList<>(9);
        for (int i = 0; i < 9; i++) {
            slots.add(ItemStack.OPTIONAL_STREAM_CODEC.decode(buf));
        }
        return new CraftFromStoragePayload(slots);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(CraftFromStoragePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer sp)) return;
            if (!(sp.level() instanceof ServerLevel serverLevel)) return;

            List<ItemStack> slots = payload.craftingSlots();
            if (slots.size() != 9) return;

            CraftingInput input = CraftingInput.of(3, 3, slots);
            Optional<RecipeHolder<CraftingRecipe>> recipeOpt = serverLevel.getRecipeManager()
                    .getRecipeFor(RecipeType.CRAFTING, input, serverLevel);

            if (recipeOpt.isEmpty()) {
                sp.displayClientMessage(Component.translatable("message.modworkers.no_recipe"), true);
                return;
            }

            CityManager cm = CityManager.get(serverLevel);
            List<BlockPos> chests = cm.getLinkedStorages();

            // Count items needed (by item type only)
            List<ItemStack> needed = new ArrayList<>();
            for (ItemStack slot : slots) {
                if (!slot.isEmpty()) {
                    boolean merged = false;
                    for (ItemStack n : needed) {
                        if (ItemStack.isSameItem(n, slot)) {
                            n.grow(1);
                            merged = true;
                            break;
                        }
                    }
                    if (!merged) needed.add(slot.copyWithCount(1));
                }
            }

            // Verify availability
            for (ItemStack req : needed) {
                int available = 0;
                for (BlockPos chestPos : chests) {
                    IItemHandler handler = serverLevel.getCapability(Capabilities.ItemHandler.BLOCK, chestPos, null);
                    if (handler == null) continue;
                    for (int i = 0; i < handler.getSlots(); i++) {
                        ItemStack inSlot = handler.getStackInSlot(i);
                        if (!inSlot.isEmpty() && ItemStack.isSameItem(inSlot, req)) {
                            available += inSlot.getCount();
                        }
                    }
                }
                if (available < req.getCount()) {
                    sp.displayClientMessage(Component.translatable("message.modworkers.not_enough_items"), true);
                    return;
                }
            }

            // Extract from chests
            for (ItemStack req : needed) {
                int toExtract = req.getCount();
                outer:
                for (BlockPos chestPos : chests) {
                    IItemHandler handler = serverLevel.getCapability(Capabilities.ItemHandler.BLOCK, chestPos, null);
                    if (handler == null) continue;
                    for (int i = 0; i < handler.getSlots() && toExtract > 0; i++) {
                        ItemStack inSlot = handler.getStackInSlot(i);
                        if (!inSlot.isEmpty() && ItemStack.isSameItem(inSlot, req)) {
                            int take = Math.min(toExtract, inSlot.getCount());
                            handler.extractItem(i, take, false);
                            toExtract -= take;
                        }
                    }
                    if (toExtract <= 0) break;
                }
            }

            // Give result to player
            ItemStack result = recipeOpt.get().value().assemble(input, serverLevel.registryAccess());
            if (!sp.getInventory().add(result)) {
                Containers.dropItemStack(serverLevel, sp.getX(), sp.getY(), sp.getZ(), result);
            }

            // Give remainder items (e.g. empty bucket, empty bowl)
            NonNullList<ItemStack> remainders = recipeOpt.get().value().getRemainingItems(input);
            for (ItemStack rem : remainders) {
                if (!rem.isEmpty()) {
                    if (!sp.getInventory().add(rem)) {
                        Containers.dropItemStack(serverLevel, sp.getX(), sp.getY(), sp.getZ(), rem);
                    }
                }
            }

            sp.displayClientMessage(Component.translatable("message.modworkers.crafted_success"), true);
        });
    }
}
