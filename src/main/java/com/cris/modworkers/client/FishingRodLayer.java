package com.cris.modworkers.client;

import com.cris.modworkers.entity.WorkerEntity;
import com.cris.modworkers.worker.WorkerJob;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

public class FishingRodLayer extends RenderLayer<WorkerEntity, VillagerModel<WorkerEntity>> {

    private static final RenderType LINE_TYPE = RenderType.lineStrip();

    public FishingRodLayer(RenderLayerParent<WorkerEntity, VillagerModel<WorkerEntity>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                       WorkerEntity entity, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        ItemStack mainHand = entity.getMainHandItem();
        if (!(mainHand.getItem() instanceof FishingRodItem)) return;
        if (entity.getWorkerJob() != WorkerJob.FISHER) return;
        if (entity.getWorkTargetPos() == null) return;

        poseStack.pushPose();

        // Position at the worker's chest height, slightly forward
        poseStack.translate(0.0, 0.6, -0.3);

        // Rotate rod to point forward and slightly down
        float bodyYaw = entity.yBodyRot;
        poseStack.mulPose(Axis.YP.rotationDegrees(-bodyYaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(30.0f));

        // Draw the rod as a line from hand to tip
        VertexConsumer lineConsumer = buffer.getBuffer(LINE_TYPE);
        PoseStack.Pose pose = poseStack.last();

        // Rod shaft (brown line)
        drawLine(lineConsumer, pose, 0, 0, 0, 0, 0, -1.5f, 0.35f, 0.2f, 0.1f, 1.0f);

        // Fishing line from rod tip downward toward water
        drawLine(lineConsumer, pose, 0, 0, -1.5f, 0, -1.2f, -2.2f, 0.5f, 0.5f, 0.5f, 0.8f);

        poseStack.popPose();
    }

    private void drawLine(VertexConsumer consumer, PoseStack.Pose pose,
                          float x1, float y1, float z1,
                          float x2, float y2, float z2,
                          float r, float g, float b, float a) {
        consumer.addVertex(pose, x1, y1, z1).setColor(r, g, b, a).setNormal(pose, 0, 1, 0);
        consumer.addVertex(pose, x2, y2, z2).setColor(r, g, b, a).setNormal(pose, 0, 1, 0);
    }
}
