package com.cris.modworkers.client;

import com.cris.modworkers.ModWorkers;
import com.cris.modworkers.block.FishingBannerBlock;
import com.cris.modworkers.init.ModItems;
import com.cris.modworkers.network.RotateDirectionPayload;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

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

        boolean holdingFishing = mc.player.getMainHandItem().is(ModItems.FISHING_BANNER.get())
                || mc.player.getOffhandItem().is(ModItems.FISHING_BANNER.get());
        boolean holdingMining = mc.player.getMainHandItem().is(ModItems.MINING_BANNER.get())
                || mc.player.getOffhandItem().is(ModItems.MINING_BANNER.get());
        boolean holdingCorralGate = mc.player.getMainHandItem().is(ModItems.CORRAL_GATE.get())
                || mc.player.getOffhandItem().is(ModItems.CORRAL_GATE.get());

        if (!holdingFishing && !holdingMining && !holdingCorralGate) return;

        mc.player.displayClientMessage(
                Component.translatable("message.modworkers.rotate_hint")
                        .withStyle(ChatFormatting.GRAY), true);

        boolean keyIsDown = ModKeybinds.ROTATE_BANNER.isDown();
        if (keyIsDown && !keyWasDown) {
            directionIndex = (directionIndex + 1) % 4;
            PacketDistributor.sendToServer(new RotateDirectionPayload(directionIndex));
        }
        keyWasDown = keyIsDown;

        // Show warning if fishing banner can't be placed (no water)
        if (holdingFishing && mc.hitResult instanceof BlockHitResult blockHit
                && blockHit.getType() == HitResult.Type.BLOCK) {
            BlockPos placePos = blockHit.getBlockPos().relative(blockHit.getDirection());
            if (!FishingBannerBlock.hasAdjacentWater(mc.level, placePos)) {
                mc.player.displayClientMessage(
                        Component.translatable("message.modworkers.needs_water")
                                .withStyle(ChatFormatting.RED), true);
            }
        }
    }
}
