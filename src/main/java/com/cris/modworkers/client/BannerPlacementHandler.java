package com.cris.modworkers.client;

import com.cris.modworkers.ModWorkers;
import com.cris.modworkers.init.ModItems;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = ModWorkers.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public class BannerPlacementHandler {

    private static final Direction[] DIRECTIONS = {
            Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST
    };
    private static int directionIndex = 0;
    private static boolean keyWasDown = false;

    public static Direction getCurrentDirection() {
        return DIRECTIONS[directionIndex % 4];
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) return;

        // Only active when holding a banner
        boolean holdingBanner = mc.player.getMainHandItem().is(ModItems.FISHING_BANNER.get())
                || mc.player.getOffhandItem().is(ModItems.FISHING_BANNER.get())
                || mc.player.getMainHandItem().is(ModItems.MINING_BANNER.get())
                || mc.player.getOffhandItem().is(ModItems.MINING_BANNER.get());
        if (!holdingBanner) return;

        boolean keyIsDown = ModKeybinds.ROTATE_BANNER.isDown();
        if (keyIsDown && !keyWasDown) {
            directionIndex = (directionIndex + 1) % 4;
            Direction dir = getCurrentDirection();
            mc.player.displayClientMessage(
                    Component.translatable("message.modworkers.banner_direction", dir.getName())
                            .withStyle(ChatFormatting.AQUA), true);
        }
        keyWasDown = keyIsDown;
    }
}
