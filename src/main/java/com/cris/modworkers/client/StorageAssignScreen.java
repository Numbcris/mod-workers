package com.cris.modworkers.client;

import com.cris.modworkers.network.AssignStoragePayload;
import com.cris.modworkers.client.StorageLabelRenderer;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.UUID;

public class StorageAssignScreen extends Screen {

    private final UUID workerUUID;
    private final Component workerName;
    private final BlockPos storagePos;
    private static final int PANEL_WIDTH = 180;
    private static final int PANEL_HEIGHT = 130;

    public StorageAssignScreen(UUID workerUUID, Component workerName, BlockPos storagePos) {
        super(Component.translatable("gui.modworkers.storage_assign_title"));
        this.workerUUID = workerUUID;
        this.workerName = workerName;
        this.storagePos = storagePos;
    }

    @Override
    protected void init() {
        super.init();

        int x = (this.width - PANEL_WIDTH) / 2;
        int y = (this.height - PANEL_HEIGHT) / 2;

        int btnY = y + 52;
        int btnW = 50;

        Button inputBtn = Button.builder(Component.translatable("gui.modworkers.storage.input"), b -> assign(AssignStoragePayload.MODE_INPUT))
                .bounds(x + 8, btnY, btnW, 20).build();
        inputBtn.setTooltip(Tooltip.create(Component.translatable("gui.modworkers.storage.input.tooltip")));
        addRenderableWidget(inputBtn);

        Button outputBtn = Button.builder(Component.translatable("gui.modworkers.storage.output"), b -> assign(AssignStoragePayload.MODE_OUTPUT))
                .bounds(x + 64, btnY, btnW, 20).build();
        outputBtn.setTooltip(Tooltip.create(Component.translatable("gui.modworkers.storage.output.tooltip")));
        addRenderableWidget(outputBtn);

        Button bothBtn = Button.builder(Component.translatable("gui.modworkers.storage.both"), b -> assign(AssignStoragePayload.MODE_BOTH))
                .bounds(x + 120, btnY, btnW, 20).build();
        bothBtn.setTooltip(Tooltip.create(Component.translatable("gui.modworkers.storage.both.tooltip")));
        addRenderableWidget(bothBtn);

        Button clearBtn = Button.builder(Component.translatable("gui.modworkers.storage.clear"), b -> assign(AssignStoragePayload.MODE_CLEAR))
                .bounds(x + 30, btnY + 28, 120, 20).build();
        clearBtn.setTooltip(Tooltip.create(Component.translatable("gui.modworkers.storage.clear.tooltip")));
        addRenderableWidget(clearBtn);

        addRenderableWidget(Button.builder(Component.translatable("gui.modworkers.cancel"), b -> onClose())
                .bounds(x + 50, btnY + 54, 80, 20).build());
    }

    private void assign(int mode) {
        PacketDistributor.sendToServer(new AssignStoragePayload(
                workerUUID.getMostSignificantBits(),
                workerUUID.getLeastSignificantBits(),
                storagePos, mode));
        if (mode == AssignStoragePayload.MODE_CLEAR) {
            StorageLabelRenderer.unregisterStorage(storagePos);
        } else {
            StorageLabelRenderer.registerStorage(storagePos, workerName);
            net.minecraft.client.Minecraft.getInstance().player.displayClientMessage(
                    net.minecraft.network.chat.Component.literal("Storage label set: " + workerName.getString() + " at " + storagePos),
                    false);
        }
        onClose();
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, this.width, this.height, 0xA0000000);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int x = (this.width - PANEL_WIDTH) / 2;
        int y = (this.height - PANEL_HEIGHT) / 2;

        // Solid opaque panel
        graphics.fill(x, y, x + PANEL_WIDTH, y + PANEL_HEIGHT, 0xFF2B2B2B);
        graphics.fill(x, y, x + PANEL_WIDTH, y + 1, 0xFF555555);
        graphics.fill(x, y, x + 1, y + PANEL_HEIGHT, 0xFF555555);
        graphics.fill(x + PANEL_WIDTH - 1, y, x + PANEL_WIDTH, y + PANEL_HEIGHT, 0xFF555555);
        graphics.fill(x, y + PANEL_HEIGHT - 1, x + PANEL_WIDTH, y + PANEL_HEIGHT, 0xFF555555);
        graphics.fill(x + 1, y + 1, x + PANEL_WIDTH - 1, y + 22, 0xFF3C3C3C);

        // Title
        graphics.drawCenteredString(this.font,
                Component.translatable("gui.modworkers.storage_for", workerName),
                x + PANEL_WIDTH / 2, y + 7, 0xFFFFFF);

        // Instruction
        graphics.drawCenteredString(this.font,
                Component.translatable("gui.modworkers.storage_mode"),
                x + PANEL_WIDTH / 2, y + 30, 0xAAAAAA);

        // Storage position info
        graphics.drawCenteredString(this.font,
                Component.literal("@ " + storagePos.getX() + ", " + storagePos.getY() + ", " + storagePos.getZ()),
                x + PANEL_WIDTH / 2, y + 42, 0x808080);

        // Render widgets (buttons) on top
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
