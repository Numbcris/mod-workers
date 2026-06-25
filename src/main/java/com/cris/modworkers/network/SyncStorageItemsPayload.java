package com.cris.modworkers.network;

import com.cris.modworkers.ModWorkers;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;

public record SyncStorageItemsPayload(List<StorageItemEntry> items) implements CustomPacketPayload {

    public record StorageItemEntry(ItemStack stack, int totalCount) {}

    public static final Type<SyncStorageItemsPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ModWorkers.MODID, "sync_storage_items"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncStorageItemsPayload> STREAM_CODEC =
            StreamCodec.of(SyncStorageItemsPayload::write, SyncStorageItemsPayload::read);

    private static void write(RegistryFriendlyByteBuf buf, SyncStorageItemsPayload payload) {
        buf.writeVarInt(payload.items().size());
        for (StorageItemEntry entry : payload.items()) {
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, entry.stack());
            buf.writeVarInt(entry.totalCount());
        }
    }

    private static SyncStorageItemsPayload read(RegistryFriendlyByteBuf buf) {
        int count = buf.readVarInt();
        List<StorageItemEntry> items = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            ItemStack stack = ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);
            int totalCount = buf.readVarInt();
            items.add(new StorageItemEntry(stack, totalCount));
        }
        return new SyncStorageItemsPayload(items);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleClient(SyncStorageItemsPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
            if (mc.screen instanceof com.cris.modworkers.client.StorageCraftScreen screen) {
                screen.setStorageItems(payload.items());
            }
        });
    }
}
