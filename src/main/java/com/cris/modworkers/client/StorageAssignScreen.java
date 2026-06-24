package com.cris.modworkers.client;

import com.cris.modworkers.client.ModTheme;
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
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, this.width, this.height, 0xC0000000);

        int x = (this.width - PANEL_WIDTH) / 2;
        int y = (this.height - PANEL_HEIGHT) / 2;

        ModTheme.drawPanel(graphics, x, y, PANEL_WIDTH, PANEL_HEIGHT);

        // Title
        Component title = Component.translatable("gui.modworkers.storage_for", workerName);
        graphics.drawString(this.font, title, x + (PANEL_WIDTH - this.font.width(title)) / 2, y + 7, ModTheme.TEXT_DARK, false);

        // Instruction
        Component mode = Component.translatable("gui.modworkers.storage_mode");
        graphics.drawString(this.font, mode, x + (PANEL_WIDTH - this.font.width(mode)) / 2, y + 30, ModTheme.TEXT_MID, false);

        // Storage position info
        Component posText = Component.literal("@ " + storagePos.getX() + ", " + storagePos.getY() + ", " + storagePos.getZ());
        graphics.drawString(this.font, posText, x + (PANEL_WIDTH - this.font.width(posText)) / 2, y + 42, ModTheme.TEXT_LIGHT, false);

        // Render widgets (buttons) on top
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
