package com.cris.modworkers.network;

import com.cris.modworkers.ModWorkers;
import com.cris.modworkers.city.CityManager;
import com.cris.modworkers.entity.WorkerEntity;
import com.cris.modworkers.menu.WorkerMenu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

public record OpenWorkerMenuPayload(String workerUUID) implements CustomPacketPayload {

    public static final Type<OpenWorkerMenuPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ModWorkers.MODID, "open_worker_menu"));

    public static final StreamCodec<FriendlyByteBuf, OpenWorkerMenuPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8, OpenWorkerMenuPayload::workerUUID,
                    OpenWorkerMenuPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(OpenWorkerMenuPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer sp)) return;
            if (!(sp.level() instanceof ServerLevel serverLevel)) return;
            if (payload.workerUUID().isEmpty()) return;
            try {
                UUID uuid = UUID.fromString(payload.workerUUID());
                Entity entity = serverLevel.getEntity(uuid);

                // If not in a loaded chunk, force-load the chunk at last known position
                if (entity == null) {
                    BlockPos lastPos = CityManager.get(serverLevel).getWorkerPos(uuid);
                    if (lastPos != null) {
                        serverLevel.getChunk(lastPos.getX() >> 4, lastPos.getZ() >> 4);
                        entity = serverLevel.getEntity(uuid);
                    }
                }

                if (entity instanceof WorkerEntity worker) {
                    Component title = worker.getCustomName() != null
                            ? worker.getCustomName() : Component.literal("Worker");
                    sp.openMenu(
                            new SimpleMenuProvider(
                                    (id, inv, p) -> new WorkerMenu(id, inv, worker), title),
                            buf -> {
                                buf.writeInt(worker.getId());
                                buf.writeUtf(worker.getCropItem());
                                buf.writeUtf(worker.getAnimalType());
                            });
                }
            } catch (IllegalArgumentException ignored) {}
        });
    }
}
