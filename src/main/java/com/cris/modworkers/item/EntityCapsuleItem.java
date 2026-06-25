package com.cris.modworkers.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;

public class EntityCapsuleItem extends Item {

    public EntityCapsuleItem(Properties props) {
        super(props);
    }

    private boolean hasEntity(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && !data.isEmpty();
    }

    private static boolean isCaptureable(Entity entity) {
        if (entity instanceof Player) return false;
        if (entity.isPassenger()) return false;
        return entity instanceof Animal
                || entity instanceof AbstractVillager
                || entity instanceof com.cris.modworkers.entity.WorkerEntity;
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (player.level().isClientSide) return InteractionResult.PASS;
        if (hasEntity(stack)) return InteractionResult.PASS;
        if (!isCaptureable(target)) return InteractionResult.PASS;

        CompoundTag entityTag = new CompoundTag();
        entityTag.putString("id", EntityType.getKey(target.getType()).toString());
        target.saveWithoutId(entityTag);

        String name = target.hasCustomName()
                ? target.getCustomName().getString()
                : target.getType().getDescription().getString();
        entityTag.putString("CapsuleDisplayName", name);

        ItemStack capsule = new ItemStack(this);
        capsule.set(DataComponents.CUSTOM_DATA, CustomData.of(entityTag));
        capsule.set(DataComponents.CUSTOM_NAME,
                Component.literal(name).withStyle(ChatFormatting.GREEN));

        target.remove(Entity.RemovalReason.UNLOADED_WITH_PLAYER);

        stack.shrink(1);
        if (!player.getInventory().add(capsule)) {
            player.drop(capsule, false);
        }

        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getLevel().isClientSide) return InteractionResult.PASS;
        ItemStack stack = context.getItemInHand();
        if (!hasEntity(stack)) return InteractionResult.PASS;

        ServerLevel level = (ServerLevel) context.getLevel();
        Player player = context.getPlayer();
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag entityTag = customData.copyTag();

        BlockPos targetPos = context.getClickedPos().relative(context.getClickedFace());
        BlockState targetState = level.getBlockState(targetPos);
        Vec3 placePos;
        if (targetState.isAir() || targetState.canBeReplaced()) {
            placePos = Vec3.atBottomCenterOf(targetPos);
        } else {
            placePos = player != null ? player.position() : Vec3.atBottomCenterOf(context.getClickedPos());
        }

        Optional<Entity> opt = EntityType.create(entityTag, level);
        if (opt.isPresent()) {
            Entity entity = opt.get();
            entity.moveTo(placePos.x, placePos.y, placePos.z,
                    player != null ? player.getYRot() : 0, 0);
            level.addFreshEntity(entity);
            stack.shrink(1);
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.FAIL;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        if (hasEntity(stack)) {
            CustomData data = stack.get(DataComponents.CUSTOM_DATA);
            CompoundTag tag = data.copyTag();
            String name = tag.getString("CapsuleDisplayName");
            if (!name.isEmpty()) {
                tooltip.add(Component.literal(name).withStyle(ChatFormatting.GREEN));
            }
        } else {
            tooltip.add(Component.translatable("tooltip.modworkers.capsule_empty")
                    .withStyle(ChatFormatting.GRAY));
        }
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return hasEntity(stack);
    }
}
