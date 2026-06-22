package com.cris.modworkers.client;

import com.cris.modworkers.entity.WorkerEntity;
import com.cris.modworkers.worker.WorkerJob;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public class FishingRodLayer extends RenderLayer<WorkerEntity, VillagerModel<WorkerEntity>> {

    public FishingRodLayer(RenderLayerParent<WorkerEntity, VillagerModel<WorkerEntity>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                       WorkerEntity entity, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        ItemStack rodStack = entity.getInventory().getStackInSlot(0);
        if (!(rodStack.getItem() instanceof FishingRodItem)) return;
        if (entity.getWorkerJob() != WorkerJob.FISHER) return;
        if (entity.getWorkTargetPos() == null) return;

        // Render 3D fishing rod model held forward
        poseStack.pushPose();

        // Position at right hand area, forward
        poseStack.translate(0.25, 0.7, 0.0);

        // Rotate to face the direction the entity is looking
        float bodyYaw = entity.yBodyRot;
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - bodyYaw));

        // Tilt the rod forward and down slightly (like casting)
        poseStack.mulPose(Axis.XP.rotationDegrees(-50.0f));
        poseStack.mulPose(Axis.ZP.rotationDegrees(10.0f));

        // Scale it up to be clearly visible
        poseStack.scale(1.2f, 1.2f, 1.2f);

        Minecraft.getInstance().getItemRenderer().renderStatic(
                rodStack, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,
                packedLight, OverlayTexture.NO_OVERLAY,
                poseStack, buffer, entity.level(), entity.getId());

        poseStack.popPose();

        // Render fishing line from rod tip to water
        BlockPos waterPos = findWater(entity);
        if (waterPos != null) {
            poseStack.pushPose();

            // Line start: rod tip position (relative to entity)
            float rodTipX = 0.25f;
            float rodTipY = 0.7f;
            float rodTipZ = 0.0f;

            // Calculate direction to offset rod tip forward
            float yawRad = (float) Math.toRadians(bodyYaw);
            float tipForward = 1.4f;
            float tipOffsetX = (float) (-Math.sin(yawRad) * tipForward);
            float tipOffsetZ = (float) (Math.cos(yawRad) * tipForward);

            float startX = rodTipX + tipOffsetX;
            float startY = rodTipY + 0.3f;
            float startZ = rodTipZ + tipOffsetZ;

            // Line end: water surface
            float endX = (float) (waterPos.getX() + 0.5 - entity.getX());
            float endY = (float) (waterPos.getY() + 1.0 - entity.getY());
            float endZ = (float) (waterPos.getZ() + 0.5 - entity.getZ());

            // Draw line
            VertexConsumer lineConsumer = buffer.getBuffer(RenderType.lineStrip());
            PoseStack.Pose pose = poseStack.last();
            lineConsumer.addVertex(pose, startX, startY, startZ)
                    .setColor(0.1f, 0.1f, 0.1f, 1.0f).setNormal(pose, 0, -1, 0);
            lineConsumer.addVertex(pose, endX, endY, endZ)
                    .setColor(0.1f, 0.1f, 0.1f, 1.0f).setNormal(pose, 0, -1, 0);

            poseStack.popPose();
        }
    }

    private BlockPos findWater(WorkerEntity entity) {
        BlockPos bannerPos = entity.getWorkTargetPos();
        if (bannerPos == null) return null;
        for (var dir : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            BlockPos check = bannerPos.relative(dir);
            if (entity.level().getFluidState(check).isSource()) {
                return check;
            }
        }
        return null;
    }
}
