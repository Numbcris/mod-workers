package com.cris.modworkers.client;

import com.cris.modworkers.network.AssignStoragePayload;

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
    private static final int PANEL_WIDTH = 160;
    private static final int PANEL_HEIGHT = 120;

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

        int btnY = y + 45;

        Button inputBtn = Button.builder(Component.translatable("gui.modworkers.storage.input"), b -> assign(AssignStoragePayload.MODE_INPUT))
                .bounds(x + 5, btnY, 46, 20).build();
        inputBtn.setTooltip(Tooltip.create(Component.translatable("gui.modworkers.storage.input.tooltip")));
        addRenderableWidget(inputBtn);

        Button outputBtn = Button.builder(Component.translatable("gui.modworkers.storage.output"), b -> assign(AssignStoragePayload.MODE_OUTPUT))
                .bounds(x + 57, btnY, 46, 20).build();
        outputBtn.setTooltip(Tooltip.create(Component.translatable("gui.modworkers.storage.output.tooltip")));
        addRenderableWidget(outputBtn);

        Button bothBtn = Button.builder(Component.translatable("gui.modworkers.storage.both"), b -> assign(AssignStoragePayload.MODE_BOTH))
                .bounds(x + 109, btnY, 46, 20).build();
        bothBtn.setTooltip(Tooltip.create(Component.translatable("gui.modworkers.storage.both.tooltip")));
        addRenderableWidget(bothBtn);

        Button clearBtn = Button.builder(Component.translatable("gui.modworkers.storage.clear"), b -> assign(AssignStoragePayload.MODE_CLEAR))
                .bounds(x + 30, btnY + 26, 100, 20).build();
        clearBtn.setTooltip(Tooltip.create(Component.translatable("gui.modworkers.storage.clear.tooltip")));
        addRenderableWidget(clearBtn);

        addRenderableWidget(Button.builder(Component.translatable("gui.modworkers.cancel"), b -> onClose())
                .bounds(x + 40, btnY + 52, 80, 20).build());
    }

    private void assign(int mode) {
        PacketDistributor.sendToServer(new AssignStoragePayload(
                workerUUID.getMostSignificantBits(),
                workerUUID.getLeastSignificantBits(),
                storagePos, mode));
        onClose();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int x = (this.width - PANEL_WIDTH) / 2;
        int y = (this.height - PANEL_HEIGHT) / 2;

        // Panel
        graphics.fill(x, y, x + PANEL_WIDTH, y + PANEL_HEIGHT, 0xFFC6C6C6);
        graphics.fill(x, y, x + PANEL_WIDTH - 1, y + 1, 0xFFFFFFFF);
        graphics.fill(x, y, x + 1, y + PANEL_HEIGHT - 1, 0xFFFFFFFF);
        graphics.fill(x + 1, y + PANEL_HEIGHT - 1, x + PANEL_WIDTH, y + PANEL_HEIGHT, 0xFF555555);
        graphics.fill(x + PANEL_WIDTH - 1, y + 1, x + PANEL_WIDTH, y + PANEL_HEIGHT, 0xFF555555);

        // Title
        graphics.drawCenteredString(this.font,
                Component.translatable("gui.modworkers.storage_for", workerName),
                x + PANEL_WIDTH / 2, y + 8, 0xFFFFFF);

        // Instruction
        graphics.drawCenteredString(this.font,
                Component.translatable("gui.modworkers.storage_mode"),
                x + PANEL_WIDTH / 2, y + 24, 0xE0E0E0);

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
