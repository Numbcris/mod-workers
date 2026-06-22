package com.cris.modworkers.client;

import com.cris.modworkers.ModWorkers;
import com.cris.modworkers.entity.WorkerEntity;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

public class WorkerRenderer extends HumanoidMobRenderer<WorkerEntity, WorkerModel> {

    public static final ModelLayerLocation WORKER_LAYER =
            new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(ModWorkers.MODID, "worker"), "main");

    private static final ResourceLocation TEXTURE =
            ResourceLocation.withDefaultNamespace("textures/entity/steve.png");

    public WorkerRenderer(EntityRendererProvider.Context context) {
        super(context, new WorkerModel(context.bakeLayer(WORKER_LAYER)), 0.5f);
    }

    @Override
    public ResourceLocation getTextureLocation(WorkerEntity entity) {
        return TEXTURE;
    }
}
