package com.cris.modworkers.init;

import com.cris.modworkers.ModWorkers;
import com.cris.modworkers.entity.WorkerEntity;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, ModWorkers.MODID);

    public static final DeferredHolder<EntityType<?>, EntityType<WorkerEntity>> WORKER =
            ENTITIES.register("worker",
                    () -> EntityType.Builder.of(WorkerEntity::new, MobCategory.CREATURE)
                            .sized(0.6f, 1.95f)
                            .clientTrackingRange(10)
                            .build(ModWorkers.MODID + ":worker"));
}
