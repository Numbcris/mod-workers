package com.cris.modworkers.event;

import com.cris.modworkers.ModWorkers;
import com.cris.modworkers.network.VeinMineKeyPayload;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.BlockEvent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Queue;
import java.util.Set;

@EventBusSubscriber(modid = ModWorkers.MODID, bus = EventBusSubscriber.Bus.GAME)
public class VeinMineHandler {

    private static final int MAX_BLOCKS = 64;
    private static boolean processing = false;

    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (processing) return;
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (!(event.getPlayer() instanceof ServerPlayer player)) return;
        if (!VeinMineKeyPayload.isHolding(player)) return;

        BlockState brokenState = event.getState();
        Block brokenBlock = brokenState.getBlock();
        BlockPos origin = event.getPos();
        ItemStack tool = player.getMainHandItem();

        if (tool.isEmpty()) return;
        if (tool.getDestroySpeed(brokenState) <= 1.0f) return;

        List<BlockPos> vein = floodFillSameBlock(level, origin, brokenBlock);
        if (vein.size() <= 1) return;

        processing = true;
        int totalXp = 0;
        try {
            for (int i = 1; i < vein.size(); i++) {
                BlockPos pos = vein.get(i);
                BlockState state = level.getBlockState(pos);
                if (state.getBlock() != brokenBlock) continue;

                // Collect drops as items near the player instead of at block pos
                List<ItemStack> drops = Block.getDrops(state, level, pos, level.getBlockEntity(pos), player, tool);
                int xp = state.getExpDrop(level, pos, level.getBlockEntity(pos), player, tool);
                totalXp += xp;

                level.destroyBlock(pos, false);

                for (ItemStack drop : drops) {
                    ItemEntity itemEntity = new ItemEntity(level,
                            player.getX(), player.getY() + 0.5, player.getZ(), drop);
                    itemEntity.setPickUpDelay(0);
                    level.addFreshEntity(itemEntity);
                }

                if (tool.isDamageableItem()) {
                    tool.hurtAndBreak(1, player, net.minecraft.world.entity.EquipmentSlot.MAINHAND);
                    if (tool.isEmpty()) break;
                }
            }
        } finally {
            processing = false;
        }

        if (totalXp > 0) {
            ExperienceOrb.award(level, player.position(), totalXp);
        }
    }

    private static List<BlockPos> floodFillSameBlock(ServerLevel level, BlockPos start, Block target) {
        List<BlockPos> result = new ArrayList<>();
        Set<BlockPos> visited = new HashSet<>();
        Queue<BlockPos> queue = new LinkedList<>();

        queue.add(start);
        visited.add(start);

        while (!queue.isEmpty() && result.size() < MAX_BLOCKS) {
            BlockPos current = queue.poll();
            if (level.getBlockState(current).getBlock() != target) continue;

            result.add(current);

            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) continue;
                        BlockPos neighbor = current.offset(dx, dy, dz);
                        if (visited.add(neighbor) && level.getBlockState(neighbor).getBlock() == target) {
                            queue.add(neighbor);
                        }
                    }
                }
            }
        }

        return result;
    }
}
