package com.cris.modworkers.init;

import com.cris.modworkers.ModWorkers;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ModWorkers.MODID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MOD_TAB = TABS.register("mod_workers_tab",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup." + ModWorkers.MODID))
                    .withTabsBefore(CreativeModeTabs.SPAWN_EGGS)
                    .icon(() -> ModItems.CITY_HEART.get().getDefaultInstance())
                    .displayItems((parameters, output) -> {
                        output.accept(ModItems.CITY_HEART.get());
                        output.accept(ModItems.WORKER_TOOL.get());
                        output.accept(ModItems.FISHING_BANNER.get());
                        output.accept(ModItems.MINING_BANNER.get());
                        output.accept(ModItems.CORRAL_GATE.get());
                        output.accept(ModItems.NOTEBOOK.get());
                        output.accept(ModItems.ENTITY_CAPSULE.get());
                    })
                    .build());
}
