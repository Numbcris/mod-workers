package com.cris.modworkers;

import org.slf4j.Logger;

import com.cris.modworkers.entity.WorkerEntity;
import com.cris.modworkers.init.ModBlockEntities;
import com.cris.modworkers.init.ModBlocks;
import com.cris.modworkers.init.ModCreativeTabs;
import com.cris.modworkers.init.ModEntities;
import com.cris.modworkers.init.ModItems;
import com.cris.modworkers.init.ModMenuTypes;
import com.cris.modworkers.network.AssignJobPayload;
import com.cris.modworkers.network.AssignStoragePayload;
import com.cris.modworkers.network.DismissAlertPayload;
import com.cris.modworkers.network.StoreToStoragePayload;
import com.cris.modworkers.network.TakeFromStoragePayload;
import com.cris.modworkers.network.TeleportToWorkerPayload;
import com.cris.modworkers.network.MarkAlertResolvedPayload;
import com.cris.modworkers.network.OpenWorkerMenuPayload;
import com.cris.modworkers.network.UnlinkStoragePayload;
import com.cris.modworkers.network.OpenLinkedStoragePayload;
import com.cris.modworkers.network.RequestStorageItemsPayload;
import com.cris.modworkers.network.SyncStorageItemsPayload;
import com.cris.modworkers.network.CraftFromStoragePayload;
import com.cris.modworkers.network.EditAreaPayload;
import com.cris.modworkers.network.HireWorkerPayload;
import com.cris.modworkers.network.RequestWorkerAreasPayload;
import com.cris.modworkers.network.SetAreaColorPayload;
import com.cris.modworkers.network.SetAnimalPayload;
import com.cris.modworkers.network.SetCropPayload;
import com.cris.modworkers.network.SummonMinerPayload;
import com.cris.modworkers.network.RotateDirectionPayload;
import com.cris.modworkers.network.SetGuardModePayload;
import com.cris.modworkers.network.ToggleChunkLoadPayload;
import com.cris.modworkers.network.VeinMineKeyPayload;
import com.cris.modworkers.network.SyncEventsPayload;
import com.cris.modworkers.network.SyncMinersPayload;
import com.cris.modworkers.network.SyncWorkerAreasPayload;
import com.mojang.logging.LogUtils;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent;
import net.neoforged.neoforge.common.world.chunk.TicketController;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

@Mod(ModWorkers.MODID)
public class ModWorkers {
    public static final String MODID = "modworkers";
    private static final Logger LOGGER = LogUtils.getLogger();

    public static final TicketController CHUNK_TICKET = new TicketController(
            ResourceLocation.fromNamespaceAndPath(MODID, "city_heart"));

    public ModWorkers(IEventBus modEventBus, ModContainer modContainer) {
        LOGGER.info("Mod Workers initializing...");

        // Register all deferred registers
        ModBlocks.BLOCKS.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modEventBus);
        ModEntities.ENTITIES.register(modEventBus);
        ModMenuTypes.MENUS.register(modEventBus);
        ModCreativeTabs.TABS.register(modEventBus);

        // Mod bus events
        modEventBus.addListener(this::registerEntityAttributes);
        modEventBus.addListener(this::registerPayloads);
        modEventBus.addListener(this::registerTicketControllers);
    }

    private void registerTicketControllers(RegisterTicketControllersEvent event) {
        event.register(CHUNK_TICKET);
    }

    private void registerEntityAttributes(EntityAttributeCreationEvent event) {
        event.put(ModEntities.WORKER.get(), WorkerEntity.createAttributes().build());
    }

    private void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(MODID).versioned("1.0");
        registrar.playToServer(
                DismissAlertPayload.TYPE,
                DismissAlertPayload.STREAM_CODEC,
                DismissAlertPayload::handle
        );
        registrar.playToServer(
                TakeFromStoragePayload.TYPE,
                TakeFromStoragePayload.STREAM_CODEC,
                TakeFromStoragePayload::handle
        );
        registrar.playToServer(
                StoreToStoragePayload.TYPE,
                StoreToStoragePayload.STREAM_CODEC,
                StoreToStoragePayload::handle
        );
        registrar.playToServer(
                TeleportToWorkerPayload.TYPE,
                TeleportToWorkerPayload.STREAM_CODEC,
                TeleportToWorkerPayload::handle
        );
        registrar.playToServer(
                MarkAlertResolvedPayload.TYPE,
                MarkAlertResolvedPayload.STREAM_CODEC,
                MarkAlertResolvedPayload::handle
        );
        registrar.playToServer(
                OpenWorkerMenuPayload.TYPE,
                OpenWorkerMenuPayload.STREAM_CODEC,
                OpenWorkerMenuPayload::handle
        );
        registrar.playToServer(
                UnlinkStoragePayload.TYPE,
                UnlinkStoragePayload.STREAM_CODEC,
                UnlinkStoragePayload::handle
        );
        registrar.playToServer(
                OpenLinkedStoragePayload.TYPE,
                OpenLinkedStoragePayload.STREAM_CODEC,
                OpenLinkedStoragePayload::handle
        );
        registrar.playToServer(
                RequestStorageItemsPayload.TYPE,
                RequestStorageItemsPayload.STREAM_CODEC,
                RequestStorageItemsPayload::handle
        );
        registrar.playToClient(
                SyncStorageItemsPayload.TYPE,
                SyncStorageItemsPayload.STREAM_CODEC,
                SyncStorageItemsPayload::handleClient
        );
        registrar.playToServer(
                CraftFromStoragePayload.TYPE,
                CraftFromStoragePayload.STREAM_CODEC,
                CraftFromStoragePayload::handle
        );
        registrar.playToServer(
                HireWorkerPayload.TYPE,
                HireWorkerPayload.STREAM_CODEC,
                HireWorkerPayload::handle
        );
        registrar.playToServer(
                AssignJobPayload.TYPE,
                AssignJobPayload.STREAM_CODEC,
                AssignJobPayload::handle
        );
        registrar.playToServer(
                AssignStoragePayload.TYPE,
                AssignStoragePayload.STREAM_CODEC,
                AssignStoragePayload::handle
        );
        registrar.playToServer(
                EditAreaPayload.TYPE,
                EditAreaPayload.STREAM_CODEC,
                EditAreaPayload::handle
        );
        registrar.playToServer(
                SetAreaColorPayload.TYPE,
                SetAreaColorPayload.STREAM_CODEC,
                SetAreaColorPayload::handle
        );
        registrar.playToServer(
                SetCropPayload.TYPE,
                SetCropPayload.STREAM_CODEC,
                SetCropPayload::handle
        );
        registrar.playToServer(
                RequestWorkerAreasPayload.TYPE,
                RequestWorkerAreasPayload.STREAM_CODEC,
                RequestWorkerAreasPayload::handle
        );
        registrar.playToClient(
                SyncWorkerAreasPayload.TYPE,
                SyncWorkerAreasPayload.STREAM_CODEC,
                SyncWorkerAreasPayload::handleClient
        );
        registrar.playToServer(
                SummonMinerPayload.TYPE,
                SummonMinerPayload.STREAM_CODEC,
                SummonMinerPayload::handle
        );
        registrar.playToClient(
                SyncMinersPayload.TYPE,
                SyncMinersPayload.STREAM_CODEC,
                SyncMinersPayload::handleClient
        );
        registrar.playToClient(
                SyncEventsPayload.TYPE,
                SyncEventsPayload.STREAM_CODEC,
                SyncEventsPayload::handleClient
        );
        registrar.playToServer(
                VeinMineKeyPayload.TYPE,
                VeinMineKeyPayload.STREAM_CODEC,
                VeinMineKeyPayload::handle
        );
        registrar.playToServer(
                SetAnimalPayload.TYPE,
                SetAnimalPayload.STREAM_CODEC,
                SetAnimalPayload::handle
        );
        registrar.playToServer(
                ToggleChunkLoadPayload.TYPE,
                ToggleChunkLoadPayload.STREAM_CODEC,
                ToggleChunkLoadPayload::handle
        );
        registrar.playToServer(
                RotateDirectionPayload.TYPE,
                RotateDirectionPayload.STREAM_CODEC,
                RotateDirectionPayload::handle
        );
        registrar.playToServer(
                SetGuardModePayload.TYPE,
                SetGuardModePayload.STREAM_CODEC,
                SetGuardModePayload::handle
        );
    }
}
