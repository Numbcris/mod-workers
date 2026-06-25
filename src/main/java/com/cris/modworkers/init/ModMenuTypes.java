package com.cris.modworkers.init;

import com.cris.modworkers.ModWorkers;
import com.cris.modworkers.menu.CityHeartMenu;
import com.cris.modworkers.menu.StorageCraftMenu;
import com.cris.modworkers.menu.WorkerMenu;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModMenuTypes {
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, ModWorkers.MODID);

    public static final DeferredHolder<MenuType<?>, MenuType<CityHeartMenu>> CITY_HEART =
            MENUS.register("city_heart",
                    () -> IMenuTypeExtension.create(CityHeartMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<WorkerMenu>> WORKER =
            MENUS.register("worker",
                    () -> IMenuTypeExtension.create(WorkerMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<StorageCraftMenu>> STORAGE_CRAFT =
            MENUS.register("storage_craft",
                    () -> IMenuTypeExtension.create(StorageCraftMenu::new));
}
