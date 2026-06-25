package com.cris.modworkers.network;

import com.cris.modworkers.ModWorkers;
import com.cris.modworkers.blockentity.CityHeartBlockEntity;
import com.cris.modworkers.city.CityManager;
import com.cris.modworkers.menu.StorageCraftMenu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;

public record RequestStorageItemsPayload() implements CustomPacketPayload {

    public static final Type<RequestStorageItemsPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ModWorkers.MODID, "request_storage_items"));

    public static final StreamCodec<FriendlyByteBuf, RequestStorageItemsPayload> STREAM_CODEC =
            StreamCodec.of((buf, p) -> {}, buf -> new RequestStorageItemsPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(RequestStorageItemsPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer sp)) return;
            if (!(sp.level() instanceof ServerLevel serverLevel)) return;

            CityManager cm = CityManager.get(serverLevel);

            // Get heart level
            int heartLevel = 1;
            if (cm.hasHeart()) {
                BlockEntity be = serverLevel.getBlockEntity(cm.getHeartPos());
                if (be instanceof CityHeartBlockEntity cityHeart) {
                    heartLevel = cityHeart.getHeartLevel();
                }
            }
            if (heartLevel < 3) return;

            // Aggregate items across all linked chests
            List<ItemStack> aggregate = new ArrayList<>();
            List<Integer> counts = new ArrayList<>();

            for (BlockPos chestPos : cm.getLinkedStorages()) {
                IItemHandler handler = serverLevel.getCapability(Capabilities.ItemHandler.BLOCK, chestPos, null);
                if (handler == null) continue;
                for (int i = 0; i < handler.getSlots(); i++) {
                    ItemStack inSlot = handler.getStackInSlot(i);
                    if (inSlot.isEmpty()) continue;
                    boolean found = false;
                    for (int j = 0; j < aggregate.size(); j++) {
                        if (ItemStack.isSameItemSameComponents(aggregate.get(j), inSlot)) {
                            counts.set(j, counts.get(j) + inSlot.getCount());
                            found = true;
                            break;
                        }
                    }
                    if (!found) {
                        aggregate.add(inSlot.copyWithCount(1));
                        counts.add(inSlot.getCount());
                    }
                }
            }

            List<SyncStorageItemsPayload.StorageItemEntry> entries = new ArrayList<>();
            for (int i = 0; i < aggregate.size(); i++) {
                entries.add(new SyncStorageItemsPayload.StorageItemEntry(aggregate.get(i), counts.get(i)));
            }

            // Open the crafting menu first, then send the item list
            sp.openMenu(new SimpleMenuProvider(
                    (id, inv, p) -> new StorageCraftMenu(id, inv),
                    Component.translatable("gui.modworkers.storage_craft_title")
            ), buf -> {});

            PacketDistributor.sendToPlayer(sp, new SyncStorageItemsPayload(entries));
        });
    }
}
