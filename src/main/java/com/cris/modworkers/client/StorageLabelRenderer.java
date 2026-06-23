package com.cris.modworkers.client;

import com.cris.modworkers.ModWorkers;
import com.cris.modworkers.entity.WorkerEntity;
import com.cris.modworkers.init.ModItems;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.List;

@EventBusSubscriber(modid = ModWorkers.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public class StorageLabelRenderer {

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        // Only show when holding the worker tool
        if (!mc.player.getMainHandItem().is(ModItems.WORKER_TOOL.get()) &&
                !mc.player.getOffhandItem().is(ModItems.WORKER_TOOL.get())) {
            return;
        }

        Vec3 cam = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource bufferSource = mc.renderBuffers().bufferSource();

        // Find all workers nearby and render labels on their assigned storages
        List<WorkerEntity> workers = mc.level.getEntitiesOfClass(WorkerEntity.class,
                mc.player.getBoundingBox().inflate(48));

        for (WorkerEntity worker : workers) {
            BlockPos outPos = worker.getOutputStoragePos();
            if (outPos != null) {
                Component name = worker.getCustomName() != null ? worker.getCustomName() : Component.literal("Worker");
                renderLabel(poseStack, bufferSource, cam, outPos, name, 0x60FF60);
            }
            BlockPos inPos = worker.getInputStoragePos();
            if (inPos != null && !inPos.equals(outPos)) {
                Component name = worker.getCustomName() != null ? worker.getCustomName() : Component.literal("Worker");
                renderLabel(poseStack, bufferSource, cam, inPos,
                        Component.literal("[IN] ").append(name), 0x6060FF);
            }
        }

        bufferSource.endBatch();
    }

    private static void renderLabel(PoseStack poseStack, MultiBufferSource buffer, Vec3 cam,
                                     BlockPos pos, Component text, int color) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;

        poseStack.pushPose();
        poseStack.translate(pos.getX() + 0.5 - cam.x, pos.getY() + 1.3 - cam.y, pos.getZ() + 0.5 - cam.z);
        poseStack.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
        poseStack.scale(0.025f, -0.025f, 0.025f);

        float halfWidth = font.width(text) / 2f;

        // Background
        Matrix4f matrix = poseStack.last().pose();
        font.drawInBatch(text, -halfWidth, 0, color, false, matrix, buffer,
                Font.DisplayMode.SEE_THROUGH, 0x40000000, 0xF000F0);

        poseStack.popPose();
    }
}
