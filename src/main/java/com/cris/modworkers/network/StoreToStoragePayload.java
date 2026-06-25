package com.cris.modworkers.network;

import com.cris.modworkers.ModWorkers;
import com.cris.modworkers.city.CityManager;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;

public record StoreToStoragePayload() implements CustomPacketPayload {

    public static final Type<StoreToStoragePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ModWorkers.MODID, "store_to_storage"));

    public static final StreamCodec<FriendlyByteBuf, StoreToStoragePayload> STREAM_CODEC =
            StreamCodec.of((buf, p) -> {}, buf -> new StoreToStoragePayload());

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void handle(StoreToStoragePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer sp)) return;
            if (!(sp.level() instanceof ServerLevel level)) return;

            // The item the player is holding in the cursor slot
            ItemStack cursor = sp.containerMenu.getCarried();
            if (cursor.isEmpty()) return;

            ItemStack remaining = cursor.copy();
            CityManager cm = CityManager.get(level);

            for (BlockPos chestPos : cm.getLinkedStorages()) {
                IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, chestPos, null);
                if (handler == null) continue;
                for (int i = 0; i < handler.getSlots() && !remaining.isEmpty(); i++) {
                    remaining = handler.insertItem(i, remaining, false);
                }
                if (remaining.isEmpty()) break;
            }

            // Update cursor with whatever couldn't fit
            sp.containerMenu.setCarried(remaining);
            sp.containerMenu.broadcastChanges();

            // Refresh storage display
            PacketDistributor.sendToPlayer(sp, new SyncStorageItemsPayload(buildEntries(level, cm)));
        });
    }

    public static List<SyncStorageItemsPayload.StorageItemEntry> buildEntries(ServerLevel level, CityManager cm) {
        List<ItemStack> agg = new ArrayList<>();
        List<Integer> counts = new ArrayList<>();
        for (BlockPos pos : cm.getLinkedStorages()) {
            IItemHandler h = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
            if (h == null) continue;
            for (int i = 0; i < h.getSlots(); i++) {
                ItemStack s = h.getStackInSlot(i);
                if (s.isEmpty()) continue;
                boolean found = false;
                for (int j = 0; j < agg.size(); j++) {
                    if (ItemStack.isSameItemSameComponents(agg.get(j), s)) {
                        counts.set(j, counts.get(j) + s.getCount()); found = true; break;
                    }
                }
                if (!found) { agg.add(s.copyWithCount(1)); counts.add(s.getCount()); }
            }
        }
        List<SyncStorageItemsPayload.StorageItemEntry> out = new ArrayList<>(agg.size());
        for (int i = 0; i < agg.size(); i++)
            out.add(new SyncStorageItemsPayload.StorageItemEntry(agg.get(i), counts.get(i)));
        return out;
    }
}
