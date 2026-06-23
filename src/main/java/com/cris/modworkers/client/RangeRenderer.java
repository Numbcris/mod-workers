package com.cris.modworkers.client;

import com.cris.modworkers.ModWorkers;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import javax.annotation.Nullable;

@EventBusSubscriber(modid = ModWorkers.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public class RangeRenderer {

    @Nullable
    private static BlockPos heartPos = null;
    private static int chunkRadius = 0;
    private static boolean active = false;

    public static void toggle(BlockPos pos, int radius) {
        if (active && pos.equals(heartPos)) {
            active = false;
            heartPos = null;
        } else {
            active = true;
            heartPos = pos;
            chunkRadius = radius;
        }
    }

    public static boolean isActive() {
        return active;
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (!active || heartPos == null) return;
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        Vec3 cam = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();

        // Calculate range bounds in world coordinates
        int heartChunkX = heartPos.getX() >> 4;
        int heartChunkZ = heartPos.getZ() >> 4;
        int half = chunkRadius / 2;

        double minX = (heartChunkX - half) * 16.0;
        double minZ = (heartChunkZ - half) * 16.0;
        double maxX = (heartChunkX + half + 1) * 16.0;
        double maxZ = (heartChunkZ + half + 1) * 16.0;
        double minY = heartPos.getY() - 4;
        double maxY = heartPos.getY() + 20;

        poseStack.pushPose();
        poseStack.translate(-cam.x, -cam.y, -cam.z);

        VertexConsumer consumer = mc.renderBuffers().bufferSource().getBuffer(RenderType.lines());
        PoseStack.Pose pose = poseStack.last();

        float r = 0.0f, g = 0.8f, b = 1.0f, a = 0.8f;

        // Bottom edges
        drawLine(consumer, pose, minX, minY, minZ, maxX, minY, minZ, r, g, b, a);
        drawLine(consumer, pose, maxX, minY, minZ, maxX, minY, maxZ, r, g, b, a);
        drawLine(consumer, pose, maxX, minY, maxZ, minX, minY, maxZ, r, g, b, a);
        drawLine(consumer, pose, minX, minY, maxZ, minX, minY, minZ, r, g, b, a);

        // Top edges
        drawLine(consumer, pose, minX, maxY, minZ, maxX, maxY, minZ, r, g, b, a);
        drawLine(consumer, pose, maxX, maxY, minZ, maxX, maxY, maxZ, r, g, b, a);
        drawLine(consumer, pose, maxX, maxY, maxZ, minX, maxY, maxZ, r, g, b, a);
        drawLine(consumer, pose, minX, maxY, maxZ, minX, maxY, minZ, r, g, b, a);

        // Vertical edges
        drawLine(consumer, pose, minX, minY, minZ, minX, maxY, minZ, r, g, b, a);
        drawLine(consumer, pose, maxX, minY, minZ, maxX, maxY, minZ, r, g, b, a);
        drawLine(consumer, pose, maxX, minY, maxZ, maxX, maxY, maxZ, r, g, b, a);
        drawLine(consumer, pose, minX, minY, maxZ, minX, maxY, maxZ, r, g, b, a);

        mc.renderBuffers().bufferSource().endBatch(RenderType.lines());
        poseStack.popPose();
    }

    private static void drawLine(VertexConsumer consumer, PoseStack.Pose pose,
                                  double x1, double y1, double z1,
                                  double x2, double y2, double z2,
                                  float r, float g, float b, float a) {
        consumer.addVertex(pose, (float) x1, (float) y1, (float) z1)
                .setColor(r, g, b, a).setNormal(pose, 0, 1, 0);
        consumer.addVertex(pose, (float) x2, (float) y2, (float) z2)
                .setColor(r, g, b, a).setNormal(pose, 0, 1, 0);
    }
}
