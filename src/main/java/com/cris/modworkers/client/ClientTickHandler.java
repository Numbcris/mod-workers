package com.cris.modworkers.client;

import com.cris.modworkers.ModWorkers;
import com.cris.modworkers.network.VeinMineKeyPayload;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = ModWorkers.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public class ClientTickHandler {

    private static boolean wasHeld = false;

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        boolean held = ModKeybinds.VEIN_MINE.isDown();
        if (held != wasHeld) {
            wasHeld = held;
            PacketDistributor.sendToServer(new VeinMineKeyPayload(held));
        }
    }
}
