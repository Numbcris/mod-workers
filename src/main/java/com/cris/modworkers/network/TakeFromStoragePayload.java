package com.cris.modworkers.network;

import com.cris.modworkers.ModWorkers;
import com.cris.modworkers.city.CityManager;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record TakeFromStoragePayload(String itemId) implements CustomPacketPayload {

    public static final Type<TakeFromStoragePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ModWorkers.MODID, "take_from_storage"));

    public static final StreamCodec<FriendlyByteBuf, TakeFromStoragePayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8, TakeFromStoragePayload::itemId,
                    TakeFromStoragePayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void handle(TakeFromStoragePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer sp)) return;
            if (!(sp.level() instanceof ServerLevel serverLevel)) return;

            ResourceLocation id = ResourceLocation.parse(payload.itemId());
            Item targetItem = BuiltInRegistries.ITEM.get(id);
            if (targetItem == null) return;

            CityManager cm = CityManager.get(serverLevel);
            for (BlockPos pos : cm.getLinkedStorages()) {
                IItemHandler handler = serverLevel.getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
                if (handler == null) continue;
                for (int i = 0; i < handler.getSlots(); i++) {
                    ItemStack stack = handler.getStackInSlot(i);
                    if (!stack.isEmpty() && stack.is(targetItem)) {
                        ItemStack extracted = handler.extractItem(i, stack.getCount(), false);
                        if (!extracted.isEmpty()) {
                            if (!sp.getInventory().add(extracted)) {
                                sp.drop(extracted, false);
                            }
                            return;
                        }
                    }
                }
            }
        });
    }
}
