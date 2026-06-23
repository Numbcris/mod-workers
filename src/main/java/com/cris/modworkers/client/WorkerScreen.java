package com.cris.modworkers.client;

import com.cris.modworkers.entity.WorkerEntity;
import com.cris.modworkers.menu.WorkerMenu;
import com.cris.modworkers.network.AssignJobPayload;
import com.cris.modworkers.worker.WorkerJob;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.neoforged.neoforge.network.PacketDistributor;

public class WorkerScreen extends AbstractContainerScreen<WorkerMenu> {

    private enum Tab { JOB, INVENTORY }
    private Tab currentTab = Tab.INVENTORY;

    private Button tabJob;
    private Button tabInventory;

    // Job tab buttons
    private Button noneBtn;
    private Button fisherBtn;
    private Button loggerBtn;
    private Button foresterBtn;
    private Button farmerBtn;
    private Button minerBtn;

    public WorkerScreen(WorkerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 166;
        this.inventoryLabelY = 72;
        this.titleLabelY = -100;
    }

    @Override
    protected void init() {
        super.init();

        int x = this.leftPos;
        int y = this.topPos;

        // Tab buttons
        tabJob = Button.builder(Component.translatable("gui.modworkers.tab.job"), b -> switchTab(Tab.JOB))
                .bounds(x, y - 22, 88, 20).build();
        tabInventory = Button.builder(Component.translatable("gui.modworkers.tab.inventory"), b -> switchTab(Tab.INVENTORY))
                .bounds(x + 88, y - 22, 88, 20).build();
        addRenderableWidget(tabJob);
        addRenderableWidget(tabInventory);

        // Job tab buttons
        WorkerJob currentJob = this.menu.getWorker().getWorkerJob();

        int btnW = 50;
        int gap = 3;
        int row1Y = y + 48;
        int row2Y = y + 70;

        noneBtn = Button.builder(Component.translatable("gui.modworkers.job.none"), b -> assignJob(WorkerJob.NONE))
                .bounds(x + 10, row1Y, btnW, 18).build();
        noneBtn.setTooltip(Tooltip.create(Component.translatable("gui.modworkers.job.none.tooltip")));
        addRenderableWidget(noneBtn);

        fisherBtn = Button.builder(Component.translatable("gui.modworkers.job.fisher"), b -> assignJob(WorkerJob.FISHER))
                .bounds(x + 10 + btnW + gap, row1Y, btnW, 18).build();
        fisherBtn.setTooltip(Tooltip.create(Component.translatable("gui.modworkers.job.fisher.tooltip")));
        addRenderableWidget(fisherBtn);

        loggerBtn = Button.builder(Component.translatable("gui.modworkers.job.logger"), b -> assignJob(WorkerJob.LOGGER))
                .bounds(x + 10 + (btnW + gap) * 2, row1Y, btnW, 18).build();
        loggerBtn.setTooltip(Tooltip.create(Component.translatable("gui.modworkers.job.logger.tooltip")));
        addRenderableWidget(loggerBtn);

        foresterBtn = Button.builder(Component.translatable("gui.modworkers.job.forester"), b -> assignJob(WorkerJob.FORESTER))
                .bounds(x + 10, row2Y, btnW, 18).build();
        foresterBtn.setTooltip(Tooltip.create(Component.translatable("gui.modworkers.job.forester.tooltip")));
        addRenderableWidget(foresterBtn);

        farmerBtn = Button.builder(Component.translatable("gui.modworkers.job.farmer"), b -> assignJob(WorkerJob.FARMER))
                .bounds(x + 10 + btnW + gap, row2Y, btnW, 18).build();
        farmerBtn.setTooltip(Tooltip.create(Component.translatable("gui.modworkers.job.farmer.tooltip")));
        addRenderableWidget(farmerBtn);

        minerBtn = Button.builder(Component.translatable("gui.modworkers.job.miner"), b -> assignJob(WorkerJob.MINER))
                .bounds(x + 10 + (btnW + gap) * 2, row2Y, btnW, 18).build();
        minerBtn.setTooltip(Tooltip.create(Component.translatable("gui.modworkers.job.miner.tooltip")));
        addRenderableWidget(minerBtn);

        switchTab(Tab.INVENTORY);
    }

    private void switchTab(Tab tab) {
        this.currentTab = tab;
        boolean isJob = tab == Tab.JOB;
        boolean isInv = tab == Tab.INVENTORY;

        noneBtn.visible = isJob;
        fisherBtn.visible = isJob;
        loggerBtn.visible = isJob;
        foresterBtn.visible = isJob;
        farmerBtn.visible = isJob;
        minerBtn.visible = isJob;

        this.menu.setWorkerSlotsActive(isInv);
    }

    private void assignJob(WorkerJob job) {
        PacketDistributor.sendToServer(new AssignJobPayload(this.menu.getWorker().getId(), job.ordinal()));
        this.minecraft.player.closeContainer();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (currentTab == Tab.JOB) {
            WorkerJob job = WorkerJob.fromOrdinal(this.menu.getWorkerJob());
            noneBtn.active = job != WorkerJob.NONE;
            fisherBtn.active = job != WorkerJob.FISHER;
            loggerBtn.active = job != WorkerJob.LOGGER;
            foresterBtn.active = job != WorkerJob.FORESTER;
            farmerBtn.active = job != WorkerJob.FARMER;
            minerBtn.active = job != WorkerJob.MINER;
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = this.leftPos;
        int y = this.topPos;

        // Panel background
        graphics.fill(x, y, x + imageWidth, y + imageHeight, 0xFFC6C6C6);
        graphics.fill(x, y, x + imageWidth - 1, y + 1, 0xFFFFFFFF);
        graphics.fill(x, y, x + 1, y + imageHeight - 1, 0xFFFFFFFF);
        graphics.fill(x + 1, y + imageHeight - 1, x + imageWidth, y + imageHeight, 0xFF555555);
        graphics.fill(x + imageWidth - 1, y + 1, x + imageWidth, y + imageHeight, 0xFF555555);

        if (currentTab == Tab.INVENTORY) {
            // Tool slot (slot 0) with highlighted border
            Slot toolSlot = this.menu.getSlot(0);
            if (toolSlot.isActive()) {
                // Gold border around tool slot
                int tsx = x + toolSlot.x - 2;
                int tsy = y + toolSlot.y - 2;
                graphics.fill(tsx, tsy, tsx + 20, tsy + 20, 0xFFC8A832);
                drawSlotBg(graphics, x + toolSlot.x - 1, y + toolSlot.y - 1);
            }

            // Regular inventory slots (1-8)
            for (int i = 1; i < WorkerEntity.INVENTORY_SIZE; i++) {
                Slot slot = this.menu.getSlot(i);
                if (slot.isActive()) {
                    drawSlotBg(graphics, x + slot.x - 1, y + slot.y - 1);
                }
            }

            // Vertical separator between tool and inventory
            graphics.fill(x + 29, y + 32, x + 30, y + 68, 0xFF555555);
            graphics.fill(x + 30, y + 32, x + 31, y + 68, 0xFFFFFFFF);
        }

        // Player inventory slot backgrounds
        int invStart = WorkerEntity.INVENTORY_SIZE;
        for (int i = invStart; i < this.menu.slots.size(); i++) {
            Slot slot = this.menu.getSlot(i);
            drawSlotBg(graphics, x + slot.x - 1, y + slot.y - 1);
        }

        // Separator
        graphics.fill(x + 7, y + 69, x + imageWidth - 7, y + 70, 0xFF555555);
        graphics.fill(x + 7, y + 70, x + imageWidth - 7, y + 71, 0xFFFFFFFF);
    }

    private void drawSlotBg(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 18, y + 1, 0xFF373737);
        g.fill(x, y, x + 1, y + 18, 0xFF373737);
        g.fill(x + 1, y + 1, x + 17, y + 17, 0xFF8B8B8B);
        g.fill(x + 1, y + 17, x + 18, y + 18, 0xFFFFFFFF);
        g.fill(x + 17, y + 1, x + 18, y + 18, 0xFFFFFFFF);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        WorkerEntity worker = this.menu.getWorker();
        Component name = worker.getCustomName() != null ? worker.getCustomName() : Component.literal("???");
        WorkerJob job = WorkerJob.fromOrdinal(this.menu.getWorkerJob());
        Component jobName = Component.translatable("gui.modworkers.job." + job.getId());

        // Worker name + job
        graphics.drawString(this.font, name, 8, 6, 0x404040, false);
        graphics.drawString(this.font,
                Component.translatable("gui.modworkers.current_job", jobName),
                8, 16, 0x808080, false);

        if (currentTab == Tab.JOB) {
            // Storage status
            boolean hasOutput = this.menu.hasOutputStorage();
            if (hasOutput) {
                graphics.drawString(this.font,
                        Component.translatable("gui.modworkers.storage_assigned"),
                        8, 28, 0x608060, false);
            } else {
                graphics.drawString(this.font,
                        Component.translatable("gui.modworkers.storage_not_assigned"),
                        8, 28, 0xAA4040, false);
            }

            graphics.drawString(this.font,
                    Component.translatable("gui.modworkers.assign_job"),
                    8, 38, 0x404040, false);
        } else if (currentTab == Tab.INVENTORY) {
            graphics.drawString(this.font,
                    Component.translatable("gui.modworkers.tool_label"),
                    8, 28, 0x404040, false);
        }

        // Player inventory label
        graphics.drawString(this.font, this.playerInventoryTitle, 8, this.inventoryLabelY, 0x404040, false);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        this.renderTooltip(graphics, mouseX, mouseY);
    }
}
