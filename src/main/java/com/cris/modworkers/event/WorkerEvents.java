package com.cris.modworkers.event;

import com.cris.modworkers.ModWorkers;
import com.cris.modworkers.city.CityManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;

/**
 * Ensures worker entity chunks are loaded when the world starts,
 * so workers in unloaded areas can always be accessed from the notebook.
 */
@EventBusSubscriber(modid = ModWorkers.MODID, bus = EventBusSubscriber.Bus.GAME)
public class WorkerEvents {

    @SubscribeEvent
    public static void onLevelLoad(LevelEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        // Force-load the chunk for every saved worker position.
        // Once entities load, WorkerEntity.onAddedToLevel() adds a permanent TicketController ticket.
        CityManager cm = CityManager.get(level);
        for (BlockPos pos : cm.getWorkerPositions()) {
            level.getChunk(pos.getX() >> 4, pos.getZ() >> 4);
        }
    }
}
