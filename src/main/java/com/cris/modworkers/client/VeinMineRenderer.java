package com.cris.modworkers.client;

import com.cris.modworkers.ModWorkers;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Queue;
import java.util.Set;

@EventBusSubscriber(modid = ModWorkers.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public class VeinMineRenderer {

    private static final int MAX_BLOCKS = 64;
    private static List<BlockPos> cachedPositions = List.of();
    private static BlockPos cachedTarget = null;
    private static long lastScanTick = 0;

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        if (!ModKeybinds.VEIN_MINE.isDown()) {
            cachedPositions = List.of();
            cachedTarget = null;
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;

        updateScan(mc);

        if (cachedPositions.isEmpty()) return;

        Vec3 cam = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();

        poseStack.pushPose();
        poseStack.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f matrix = poseStack.last().pose();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.disableDepthTest();
        RenderSystem.lineWidth(2.0f);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        float r = 1.0f, g = 1.0f, b = 1.0f, a = 0.85f;
        float d = 0.005f;

        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);

        for (BlockPos pos : cachedPositions) {
            float x0 = pos.getX() - d;
            float y0 = pos.getY() - d;
            float z0 = pos.getZ() - d;
            float x1 = pos.getX() + 1 + d;
            float y1 = pos.getY() + 1 + d;
            float z1 = pos.getZ() + 1 + d;

            // Bottom edges
            line(builder, matrix, x0, y0, z0, x1, y0, z0, r, g, b, a);
            line(builder, matrix, x1, y0, z0, x1, y0, z1, r, g, b, a);
            line(builder, matrix, x1, y0, z1, x0, y0, z1, r, g, b, a);
            line(builder, matrix, x0, y0, z1, x0, y0, z0, r, g, b, a);

            // Top edges
            line(builder, matrix, x0, y1, z0, x1, y1, z0, r, g, b, a);
            line(builder, matrix, x1, y1, z0, x1, y1, z1, r, g, b, a);
            line(builder, matrix, x1, y1, z1, x0, y1, z1, r, g, b, a);
            line(builder, matrix, x0, y1, z1, x0, y1, z0, r, g, b, a);

            // Vertical edges
            line(builder, matrix, x0, y0, z0, x0, y1, z0, r, g, b, a);
            line(builder, matrix, x1, y0, z0, x1, y1, z0, r, g, b, a);
            line(builder, matrix, x1, y0, z1, x1, y1, z1, r, g, b, a);
            line(builder, matrix, x0, y0, z1, x0, y1, z1, r, g, b, a);
        }

        BufferUploader.drawWithShader(builder.buildOrThrow());

        RenderSystem.lineWidth(1.0f);
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();

        poseStack.popPose();
    }

    private static void updateScan(Minecraft mc) {
        long tick = mc.level.getGameTime();
        if (tick == lastScanTick && cachedTarget != null) return;
        lastScanTick = tick;

        HitResult hit = mc.hitResult;
        if (!(hit instanceof BlockHitResult blockHit) || hit.getType() == HitResult.Type.MISS) {
            cachedPositions = List.of();
            cachedTarget = null;
            return;
        }

        BlockPos target = blockHit.getBlockPos();
        if (target.equals(cachedTarget)) return;
        cachedTarget = target;

        Level level = mc.level;
        BlockState state = level.getBlockState(target);
        if (state.isAir()) {
            cachedPositions = List.of();
            return;
        }

        var tool = mc.player.getMainHandItem();
        if (tool.isEmpty() || tool.getDestroySpeed(state) <= 1.0f) {
            cachedPositions = List.of();
            return;
        }

        cachedPositions = floodFill(level, target, state.getBlock());
    }

    private static List<BlockPos> floodFill(Level level, BlockPos start, Block target) {
        List<BlockPos> result = new ArrayList<>();
        Set<BlockPos> visited = new HashSet<>();
        Queue<BlockPos> queue = new LinkedList<>();

        queue.add(start);
        visited.add(start);

        while (!queue.isEmpty() && result.size() < MAX_BLOCKS) {
            BlockPos current = queue.poll();
            if (level.getBlockState(current).getBlock() != target) continue;
            result.add(current);

            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) continue;
                        BlockPos neighbor = current.offset(dx, dy, dz);
                        if (visited.add(neighbor) && level.getBlockState(neighbor).getBlock() == target) {
                            queue.add(neighbor);
                        }
                    }
                }
            }
        }
        return result;
    }

    private static void line(BufferBuilder builder, Matrix4f matrix,
                             float x0, float y0, float z0, float x1, float y1, float z1,
                             float r, float g, float b, float a) {
        builder.addVertex(matrix, x0, y0, z0).setColor(r, g, b, a);
        builder.addVertex(matrix, x1, y1, z1).setColor(r, g, b, a);
    }
}
