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
public class CorralGatePreviewRenderer {

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        boolean holding = mc.player.getMainHandItem().is(ModItems.CORRAL_GATE.get())
                || mc.player.getOffhandItem().is(ModItems.CORRAL_GATE.get());
        if (!holding) return;
        if (!(mc.hitResult instanceof BlockHitResult blockHit)) return;
        if (blockHit.getType() != HitResult.Type.BLOCK) return;

        BlockPos placePos = blockHit.getBlockPos().relative(blockHit.getDirection());
        Direction facing = BannerPlacementHandler.getCurrentDirection();
        Vec3 cam = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();

        poseStack.pushPose();
        poseStack.translate(-cam.x, -cam.y, -cam.z);

        Matrix4f matrix = poseStack.last().pose();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        float cx = placePos.getX() + 0.5f;
        float cy = placePos.getY() + 0.02f;
        float cz = placePos.getZ() + 0.5f;

        float dx = facing.getStepX();
        float dz = facing.getStepZ();
        float px = -dz;
        float pz = dx;

        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

        drawArrow(builder, matrix, cx - dx * 0.5f, cy, cz - dz * 0.5f, dx, dz, px, pz,
                0.2f, 0.85f, 0.2f, 0.6f);

        drawArrow(builder, matrix, cx + dx * 0.5f, cy, cz + dz * 0.5f, -dx, -dz, -px, -pz,
                0.85f, 0.2f, 0.2f, 0.6f);

        BufferUploader.drawWithShader(builder.buildOrThrow());

        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        poseStack.popPose();
    }

    private static void drawArrow(BufferBuilder builder, Matrix4f matrix,
                                   float cx, float cy, float cz,
                                   float dx, float dz, float px, float pz,
                                   float r, float g, float b, float a) {
        float tipX = cx + dx * 0.4f;
        float tipZ = cz + dz * 0.4f;
        float baseX = cx - dx * 0.05f;
        float baseZ = cz - dz * 0.05f;

        builder.addVertex(matrix, tipX, cy, tipZ).setColor(r, g, b, a);
        builder.addVertex(matrix, baseX + px * 0.25f, cy, baseZ + pz * 0.25f).setColor(r, g, b, a);
        builder.addVertex(matrix, baseX - px * 0.25f, cy, baseZ - pz * 0.25f).setColor(r, g, b, a);

        float shaftFX = cx - dx * 0.05f;
        float shaftFZ = cz - dz * 0.05f;
        float shaftBX = cx - dx * 0.35f;
        float shaftBZ = cz - dz * 0.35f;

        builder.addVertex(matrix, shaftFX + px * 0.08f, cy, shaftFZ + pz * 0.08f).setColor(r, g, b, a);
        builder.addVertex(matrix, shaftBX + px * 0.08f, cy, shaftBZ + pz * 0.08f).setColor(r, g, b, a);
        builder.addVertex(matrix, shaftBX - px * 0.08f, cy, shaftBZ - pz * 0.08f).setColor(r, g, b, a);

        builder.addVertex(matrix, shaftFX + px * 0.08f, cy, shaftFZ + pz * 0.08f).setColor(r, g, b, a);
        builder.addVertex(matrix, shaftBX - px * 0.08f, cy, shaftBZ - pz * 0.08f).setColor(r, g, b, a);
        builder.addVertex(matrix, shaftFX - px * 0.08f, cy, shaftFZ - pz * 0.08f).setColor(r, g, b, a);
    }
}
