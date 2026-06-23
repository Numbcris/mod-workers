package com.cris.modworkers.client;

import com.cris.modworkers.entity.WorkerEntity;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.util.Mth;

public class WorkerModel extends HumanoidModel<WorkerEntity> {

    public WorkerModel(ModelPart root) {
        super(root);
    }

    @Override
    public void prepareMobModel(WorkerEntity entity, float limbSwing, float limbSwingAmount, float partialTick) {
        super.prepareMobModel(entity, limbSwing, limbSwingAmount, partialTick);
        this.attackTime = entity.getAttackAnim(partialTick);
    }

    @Override
    public void setupAnim(WorkerEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        this.young = false;
        super.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);

        // Custom fishing pose: right arm holds rod forward with a gentle bob
        if (entity.isFishing() || (entity.getWorkerJob() == com.cris.modworkers.worker.WorkerJob.FISHER && entity.isPassenger())) {
            float bob = Mth.sin(ageInTicks * 0.05f) * 0.05f;
            // Right arm: extended forward and slightly down (like holding a rod)
            this.rightArm.xRot = -0.8f + bob;
            this.rightArm.yRot = -0.2f;
            this.rightArm.zRot = 0.0f;
            // Left arm: relaxed on lap
            this.leftArm.xRot = -0.5f;
            this.leftArm.yRot = 0.2f;
            this.leftArm.zRot = 0.0f;
        }
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = HumanoidModel.createMesh(CubeDeformation.NONE, 0.0f);
        PartDefinition root = mesh.getRoot();

        // Override head: villager-style (10x10x10 instead of 8x8x8)
        PartDefinition head = root.addOrReplaceChild("head",
                CubeListBuilder.create()
                        .texOffs(0, 0)
                        .addBox(-5.0f, -10.0f, -5.0f, 10.0f, 10.0f, 10.0f),
                PartPose.ZERO);

        // Nose: villager signature feature (child of head)
        head.addOrReplaceChild("nose",
                CubeListBuilder.create()
                        .texOffs(24, 0)
                        .addBox(-1.0f, -3.0f, -6.0f, 2.0f, 4.0f, 2.0f),
                PartPose.ZERO);

        // Empty hat (required by HumanoidModel but we don't use it)
        root.addOrReplaceChild("hat",
                CubeListBuilder.create(),
                PartPose.ZERO);

        return LayerDefinition.create(mesh, 64, 64);
    }
}
