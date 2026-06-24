package com.cris.modworkers.client;

import com.cris.modworkers.ModWorkers;
import com.cris.modworkers.init.ModItems;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

@EventBusSubscriber(modid = ModWorkers.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public class BannerPreviewRenderer {

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        boolean holdingBanner = mc.player.getMainHandItem().is(ModItems.FISHING_BANNER.get())
                || mc.player.getOffhandItem().is(ModItems.FISHING_BANNER.get())
                || mc.player.getMainHandItem().is(ModItems.MINING_BANNER.get())
                || mc.player.getOffhandItem().is(ModItems.MINING_BANNER.get());

        if (!holdingBanner) return;
        if (!(mc.hitResult instanceof BlockHitResult blockHit)) return;
        if (blockHit.getType() != HitResult.Type.BLOCK) return;

        BlockPos placePos = blockHit.getBlockPos().relative(blockHit.getDirection());
        Direction facing = BannerPlacementHandler.getCurrentDirection();
        Vec3 cam = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();

        poseStack.pushPose();
        poseStack.translate(-cam.x, -cam.y, -cam.z);

        float cx = placePos.getX() + 0.5f;
        float cy = placePos.getY() + 0.02f;
        float cz = placePos.getZ() + 0.5f;

        // Arrow pointing in facing direction
        float dx = facing.getStepX();
        float dz = facing.getStepZ();
        // Perpendicular
        float px = -dz;
        float pz = dx;

        Matrix4f matrix = poseStack.last().pose();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

        float r = 0.2f, g = 0.8f, b = 1.0f, a = 0.6f;

        // Arrow head (triangle)
        float tipX = cx + dx * 0.45f;
        float tipZ = cz + dz * 0.45f;
        float baseX = cx - dx * 0.05f;
        float baseZ = cz - dz * 0.05f;

        builder.addVertex(matrix, tipX, cy, tipZ).setColor(r, g, b, a);
        builder.addVertex(matrix, baseX + px * 0.3f, cy, baseZ + pz * 0.3f).setColor(r, g, b, a);
        builder.addVertex(matrix, baseX - px * 0.3f, cy, baseZ - pz * 0.3f).setColor(r, g, b, a);

        // Arrow shaft (two triangles = quad)
        float shaftFront = cx - dx * 0.05f;
        float shaftFrontZ = cz - dz * 0.05f;
        float shaftBack = cx - dx * 0.4f;
        float shaftBackZ = cz - dz * 0.4f;

        builder.addVertex(matrix, shaftFront + px * 0.1f, cy, shaftFrontZ + pz * 0.1f).setColor(r, g, b, a);
        builder.addVertex(matrix, shaftBack + px * 0.1f, cy, shaftBackZ + pz * 0.1f).setColor(r, g, b, a);
        builder.addVertex(matrix, shaftBack - px * 0.1f, cy, shaftBackZ - pz * 0.1f).setColor(r, g, b, a);

        builder.addVertex(matrix, shaftFront + px * 0.1f, cy, shaftFrontZ + pz * 0.1f).setColor(r, g, b, a);
        builder.addVertex(matrix, shaftBack - px * 0.1f, cy, shaftBackZ - pz * 0.1f).setColor(r, g, b, a);
        builder.addVertex(matrix, shaftFront - px * 0.1f, cy, shaftFrontZ - pz * 0.1f).setColor(r, g, b, a);

        BufferUploader.drawWithShader(builder.buildOrThrow());

        RenderSystem.enableCull();
        RenderSystem.disableBlend();

        poseStack.popPose();
    }
}
