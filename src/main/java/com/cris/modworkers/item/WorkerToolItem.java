package com.cris.modworkers.item;

import com.cris.modworkers.block.CityHeartBlock;
import com.cris.modworkers.blockentity.CityHeartBlockEntity;
import com.cris.modworkers.entity.WorkerEntity;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class WorkerToolItem extends Item {

    public WorkerToolItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockState state = level.getBlockState(context.getClickedPos());
        Player player = context.getPlayer();

        if (player == null) return InteractionResult.PASS;

        // City Heart: open menu
        if (state.getBlock() instanceof CityHeartBlock) {
            if (!level.isClientSide) {
                BlockEntity be = level.getBlockEntity(context.getClickedPos());
                if (be instanceof CityHeartBlockEntity cityHeart) {
                    ((ServerPlayer) player).openMenu(cityHeart, context.getClickedPos());
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        // Future: chest/storage, farmer plots, banners, etc.
        return InteractionResult.PASS;
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (target instanceof WorkerEntity worker) {
            if (!player.level().isClientSide) {
                // M1: just show worker info in chat
                Component jobName = Component.literal(worker.getWorkerJob().getId());
                player.sendSystemMessage(Component.translatable("message.modworkers.worker_info",
                        worker.getCustomName() != null ? worker.getCustomName() : Component.literal("???"),
                        jobName));
            }
            return InteractionResult.sidedSuccess(player.level().isClientSide);
        }
        return InteractionResult.PASS;
    }
}
