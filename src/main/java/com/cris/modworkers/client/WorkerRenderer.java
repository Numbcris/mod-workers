package com.cris.modworkers.client;

import com.cris.modworkers.ModWorkers;
import com.cris.modworkers.entity.WorkerEntity;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.Font;
import net.minecraft.client.model.HumanoidArmorModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

public class WorkerRenderer extends HumanoidMobRenderer<WorkerEntity, WorkerModel> {

    public static final ModelLayerLocation WORKER_LAYER =
            new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(ModWorkers.MODID, "worker"), "main");

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(ModWorkers.MODID, "textures/entity/worker.png");

    public WorkerRenderer(EntityRendererProvider.Context context) {
        super(context, new WorkerModel(context.bakeLayer(WORKER_LAYER)), 0.5f);
        this.addLayer(new HumanoidArmorLayer<>(this,
                new HumanoidArmorModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidArmorModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),
                context.getModelManager()));
    }

    @Override
    public ResourceLocation getTextureLocation(WorkerEntity entity) {
        return TEXTURE;
    }

    @Override
    public void render(WorkerEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);

        if (entity.isRestingClient()) {
            renderZzz(entity, poseStack, buffer, partialTick);
        }
    }

    private void renderZzz(WorkerEntity entity, PoseStack poseStack, MultiBufferSource buffer, float partialTick) {
        Font font = this.getFont();
        float time = entity.tickCount + partialTick;
        float bob = (float) Math.sin(time * 0.05) * 0.1f;

        poseStack.pushPose();
        poseStack.translate(0.3, 2.5 + bob, 0);
        poseStack.mulPose(this.entityRenderDispatcher.cameraOrientation());
        poseStack.scale(0.02f, -0.02f, 0.02f);

        Component zzz = Component.literal("zzz...");
        float halfW = font.width(zzz) / 2f;
        Matrix4f matrix = poseStack.last().pose();
        font.drawInBatch(zzz, -halfW, 0, 0xAAAAAAFF, false, matrix, buffer,
                Font.DisplayMode.NORMAL, 0, 0xF000F0);

        poseStack.popPose();
    }
}
