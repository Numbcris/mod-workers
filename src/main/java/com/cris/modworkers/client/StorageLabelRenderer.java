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
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@EventBusSubscriber(modid = ModWorkers.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public class StorageLabelRenderer {

    private record StorageLabel(Component name, int mode) {}

    private static final int MODE_INPUT = 0;
    private static final int MODE_OUTPUT = 1;
    private static final int MODE_BOTH = 2;

    private static final Map<BlockPos, List<StorageLabel>> storageLabels = new HashMap<>();

    public static void registerStorage(BlockPos pos, Component workerName) {
        // Legacy method kept for compatibility
        storageLabels.computeIfAbsent(pos, k -> new ArrayList<>())
                .add(new StorageLabel(workerName, MODE_OUTPUT));
    }

    public static void unregisterStorage(BlockPos pos) {
        storageLabels.remove(pos);
    }

    public static void clearAll() {
        storageLabels.clear();
    }

    private static void rebuildLabels(Minecraft mc) {
        storageLabels.clear();
        if (mc.level == null || mc.player == null) return;
        List<WorkerEntity> workers = mc.level.getEntitiesOfClass(WorkerEntity.class,
                mc.player.getBoundingBox().inflate(100));
        for (WorkerEntity worker : workers) {
            Component name = worker.getCustomName() != null ? worker.getCustomName() : Component.literal("Worker");
            BlockPos outPos = worker.getOutputStoragePosClient();
            BlockPos inPos = worker.getInputStoragePosClient();

            if (outPos != null && inPos != null && outPos.equals(inPos)) {
                storageLabels.computeIfAbsent(outPos, k -> new ArrayList<>())
                        .add(new StorageLabel(name, MODE_BOTH));
            } else {
                if (outPos != null) {
                    storageLabels.computeIfAbsent(outPos, k -> new ArrayList<>())
                            .add(new StorageLabel(name, MODE_OUTPUT));
                }
                if (inPos != null) {
                    storageLabels.computeIfAbsent(inPos, k -> new ArrayList<>())
                            .add(new StorageLabel(name, MODE_INPUT));
                }
            }
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        if (!mc.player.getMainHandItem().is(ModItems.WORKER_TOOL.get()) &&
                !mc.player.getOffhandItem().is(ModItems.WORKER_TOOL.get())) {
            return;
        }

        Vec3 cam = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource bufferSource = mc.renderBuffers().bufferSource();

        if (mc.level.getGameTime() % 40 == 0) {
            rebuildLabels(mc);
        }

        for (var entry : storageLabels.entrySet()) {
            renderLabels(poseStack, bufferSource, cam, entry.getKey(), entry.getValue());
        }

        bufferSource.endBatch();
    }

    private static void renderLabels(PoseStack poseStack, MultiBufferSource buffer, Vec3 cam,
                                     BlockPos pos, List<StorageLabel> labels) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;

        float lineHeight = 10f;
        float startY = -(labels.size() - 1) * lineHeight / 2f;

        poseStack.pushPose();
        poseStack.translate(pos.getX() + 0.5 - cam.x, pos.getY() + 1.3 - cam.y, pos.getZ() + 0.5 - cam.z);
        poseStack.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
        poseStack.scale(0.025f, -0.025f, 0.025f);

        Matrix4f matrix = poseStack.last().pose();

        for (int i = 0; i < labels.size(); i++) {
            StorageLabel label = labels.get(i);
            String arrow = switch (label.mode) {
                case MODE_INPUT -> " ↑";  // ↑
                case MODE_OUTPUT -> " ↓";  // ↓
                case MODE_BOTH -> " ↕";    // ↕
                default -> "";
            };
            int color = switch (label.mode) {
                case MODE_INPUT -> 0x6090FF;   // blue
                case MODE_OUTPUT -> 0x60FF60;  // green
                case MODE_BOTH -> 0xFFFF60;    // yellow
                default -> 0xFFFFFF;
            };

            Component text = Component.literal(label.name.getString() + arrow);
            float halfWidth = font.width(text) / 2f;
            float y = startY + i * lineHeight;

            font.drawInBatch(text, -halfWidth, y, color, false, matrix, buffer,
                    Font.DisplayMode.SEE_THROUGH, 0x40000000, 0xF000F0);
        }

        poseStack.popPose();
    }
}
