package com.cris.modworkers.init;

import com.cris.modworkers.ModWorkers;
import com.cris.modworkers.block.CityHeartBlock;
import com.cris.modworkers.block.FishingBannerBlock;
import com.cris.modworkers.block.CorralGateBlock;
import com.cris.modworkers.block.MiningBannerBlock;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.WoodType;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ModWorkers.MODID);

    public static final DeferredBlock<Block> CITY_HEART = BLOCKS.register("city_heart",
            () -> new CityHeartBlock(BlockBehaviour.Properties.of()
                    .strength(5.0f, 1200.0f)
                    .sound(SoundType.METAL)
                    .requiresCorrectToolForDrops()
                    .lightLevel(state -> 7)));

    public static final DeferredBlock<Block> FISHING_BANNER = BLOCKS.register("fishing_banner",
            () -> new FishingBannerBlock(BlockBehaviour.Properties.of()
                    .strength(1.0f)
                    .sound(SoundType.WOOD)
                    .noOcclusion()
                    .isSuffocating((s, l, p) -> false)
                    .isValidSpawn((s, l, p, e) -> false)));

    public static final DeferredBlock<Block> MINING_BANNER = BLOCKS.register("mining_banner",
            () -> new MiningBannerBlock(BlockBehaviour.Properties.of()
                    .strength(1.0f)
                    .sound(SoundType.STONE)
                    .noOcclusion()
                    .isSuffocating((s, l, p) -> false)
                    .isValidSpawn((s, l, p, e) -> false)));

    public static final DeferredBlock<Block> CORRAL_GATE = BLOCKS.register("corral_gate",
            () -> new CorralGateBlock(WoodType.OAK, BlockBehaviour.Properties.of()
                    .strength(1.0f)
                    .sound(SoundType.WOOD)
                    .noOcclusion()
                    .isSuffocating((s, l, p) -> false)
                    .isValidSpawn((s, l, p, e) -> false)));
}
