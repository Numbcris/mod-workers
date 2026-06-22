package com.cris.modworkers.client;

import com.cris.modworkers.entity.WorkerEntity;
import com.cris.modworkers.network.AssignJobPayload;
import com.cris.modworkers.worker.WorkerJob;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

public class WorkerJobScreen extends Screen {

    private final WorkerEntity worker;
    private static final int PANEL_WIDTH = 160;
    private static final int PANEL_HEIGHT = 120;

    public WorkerJobScreen(WorkerEntity worker) {
        super(Component.translatable("gui.modworkers.worker_job_title"));
        this.worker = worker;
    }

    @Override
    protected void init() {
        super.init();

        int x = (this.width - PANEL_WIDTH) / 2;
        int y = (this.height - PANEL_HEIGHT) / 2;

        int btnY = y + 50;
        WorkerJob currentJob = worker.getWorkerJob();

        // Job buttons
        Button noneBtn = Button.builder(Component.translatable("gui.modworkers.job.none"), b -> assignJob(WorkerJob.NONE))
                .bounds(x + 10, btnY, 65, 20).build();
        noneBtn.active = currentJob != WorkerJob.NONE;
        noneBtn.setTooltip(Tooltip.create(Component.translatable("gui.modworkers.job.none.tooltip")));
        addRenderableWidget(noneBtn);

        Button fisherBtn = Button.builder(Component.translatable("gui.modworkers.job.fisher"), b -> assignJob(WorkerJob.FISHER))
                .bounds(x + 85, btnY, 65, 20).build();
        fisherBtn.active = currentJob != WorkerJob.FISHER;
        fisherBtn.setTooltip(Tooltip.create(Component.translatable("gui.modworkers.job.fisher.tooltip")));
        addRenderableWidget(fisherBtn);

        // Close button
        addRenderableWidget(Button.builder(Component.translatable("gui.modworkers.close"), b -> onClose())
                .bounds(x + 40, btnY + 30, 80, 20).build());
    }

    private void assignJob(WorkerJob job) {
        PacketDistributor.sendToServer(new AssignJobPayload(worker.getId(), job.ordinal()));
        onClose();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int x = (this.width - PANEL_WIDTH) / 2;
        int y = (this.height - PANEL_HEIGHT) / 2;

        // Panel background
        graphics.fill(x, y, x + PANEL_WIDTH, y + PANEL_HEIGHT, 0xFFC6C6C6);
        graphics.fill(x, y, x + PANEL_WIDTH - 1, y + 1, 0xFFFFFFFF);
        graphics.fill(x, y, x + 1, y + PANEL_HEIGHT - 1, 0xFFFFFFFF);
        graphics.fill(x + 1, y + PANEL_HEIGHT - 1, x + PANEL_WIDTH, y + PANEL_HEIGHT, 0xFF555555);
        graphics.fill(x + PANEL_WIDTH - 1, y + 1, x + PANEL_WIDTH, y + PANEL_HEIGHT, 0xFF555555);

        // Worker name
        Component name = worker.getCustomName() != null ? worker.getCustomName() : Component.literal("???");
        graphics.drawCenteredString(this.font, name, x + PANEL_WIDTH / 2, y + 8, 0xFFFFFF);

        // Current job
        Component jobText = Component.translatable("gui.modworkers.current_job",
                Component.translatable("gui.modworkers.job." + worker.getWorkerJob().getId()));
        graphics.drawCenteredString(this.font, jobText, x + PANEL_WIDTH / 2, y + 24, 0xE0E0E0);

        // "Assign job:" label
        graphics.drawString(this.font, Component.translatable("gui.modworkers.assign_job"),
                x + 10, y + 40, 0x404040, false);

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
