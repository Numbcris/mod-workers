package com.cris.modworkers.blockentity;

import com.cris.modworkers.init.ModBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.UUID;

public class FishingBannerBlockEntity extends BlockEntity {

    @Nullable
    private UUID assignedWorker;

    public FishingBannerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.FISHING_BANNER.get(), pos, state);
    }

    @Nullable
    public UUID getAssignedWorker() {
        return assignedWorker;
    }

    public void setAssignedWorker(@Nullable UUID worker) {
        this.assignedWorker = worker;
        syncToClient();
    }

    private void syncToClient() {
        if (level != null && !level.isClientSide) {
            setChanged();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (assignedWorker != null) {
            tag.putUUID("AssignedWorker", assignedWorker);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        assignedWorker = tag.hasUUID("AssignedWorker") ? tag.getUUID("AssignedWorker") : null;
    }
}
