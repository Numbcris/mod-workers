package com.cris.modworkers.init;

import com.cris.modworkers.ModWorkers;
import com.cris.modworkers.blockentity.CityHeartBlockEntity;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ModWorkers.MODID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CityHeartBlockEntity>> CITY_HEART =
            BLOCK_ENTITIES.register("city_heart",
                    () -> BlockEntityType.Builder.of(CityHeartBlockEntity::new, ModBlocks.CITY_HEART.get())
                            .build(null));
}
