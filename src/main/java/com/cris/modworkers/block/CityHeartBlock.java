package com.cris.modworkers.block;

import com.cris.modworkers.blockentity.CityHeartBlockEntity;
import com.cris.modworkers.city.CityManager;
import com.cris.modworkers.init.ModBlockEntities;

import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;

public class CityHeartBlock extends BaseEntityBlock {

    public static final MapCodec<CityHeartBlock> CODEC = simpleCodec(CityHeartBlock::new);

    public CityHeartBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CityHeartBlockEntity(pos, state);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Level level = context.getLevel();
        if (level instanceof ServerLevel serverLevel) {
            CityManager cm = CityManager.get(serverLevel);
            if (cm.hasHeart()) {
                Player player = context.getPlayer();
                if (player != null) {
                    player.sendSystemMessage(Component.translatable("message.modworkers.one_heart_only")
                            .withStyle(ChatFormatting.RED));
                }
                return null;
            }
        }
        return super.getStateForPlacement(context);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide) return null;
        return createTickerHelper(type, ModBlockEntities.CITY_HEART.get(),
                (lvl, pos, st, be) -> be.tickServer((ServerLevel) lvl));
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level instanceof ServerLevel serverLevel) {
            CityManager.get(serverLevel).setHeartPos(pos);
        }
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof CityHeartBlockEntity cityHeart) {
                if (level instanceof ServerLevel sl) {
                    cityHeart.releaseAllChunks(sl);
                }
                cityHeart.dropContents(level, pos);
            }
            if (level instanceof ServerLevel serverLevel) {
                CityManager.get(serverLevel).setHeartPos(null);
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
