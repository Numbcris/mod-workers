package com.cris.modworkers.init;

import com.cris.modworkers.ModWorkers;
import com.cris.modworkers.item.EntityCapsuleItem;
import com.cris.modworkers.item.NotebookItem;
import com.cris.modworkers.item.WorkerToolItem;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ModWorkers.MODID);

    public static final DeferredItem<BlockItem> CITY_HEART = ITEMS.registerSimpleBlockItem(
            "city_heart", ModBlocks.CITY_HEART);

    public static final DeferredItem<BlockItem> FISHING_BANNER = ITEMS.registerSimpleBlockItem(
            "fishing_banner", ModBlocks.FISHING_BANNER);

    public static final DeferredItem<BlockItem> MINING_BANNER = ITEMS.registerSimpleBlockItem(
            "mining_banner", ModBlocks.MINING_BANNER);

    public static final DeferredItem<BlockItem> CORRAL_GATE = ITEMS.registerSimpleBlockItem(
            "corral_gate", ModBlocks.CORRAL_GATE);

    public static final DeferredItem<Item> WORKER_TOOL = ITEMS.register("worker_tool",
            () -> new WorkerToolItem(new Item.Properties().stacksTo(1)));

    public static final DeferredItem<Item> NOTEBOOK = ITEMS.register("notebook",
            () -> new NotebookItem(new Item.Properties().stacksTo(1)));

    public static final DeferredItem<Item> ENTITY_CAPSULE = ITEMS.register("entity_capsule",
            () -> new EntityCapsuleItem(new Item.Properties().stacksTo(16)));
}
