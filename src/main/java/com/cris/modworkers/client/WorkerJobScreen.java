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
    private static final int PANEL_WIDTH = 180;
    private static final int PANEL_HEIGHT = 140;

    public WorkerJobScreen(WorkerEntity worker) {
        super(Component.translatable("gui.modworkers.worker_job_title"));
        this.worker = worker;
    }

    @Override
    protected void init() {
        super.init();

        int x = (this.width - PANEL_WIDTH) / 2;
        int y = (this.height - PANEL_HEIGHT) / 2;

        int btnY = y + 70;
        WorkerJob currentJob = worker.getWorkerJob();

        Button noneBtn = Button.builder(Component.translatable("gui.modworkers.job.none"), b -> assignJob(WorkerJob.NONE))
                .bounds(x + 10, btnY, 75, 20).build();
        noneBtn.active = currentJob != WorkerJob.NONE;
        noneBtn.setTooltip(Tooltip.create(Component.translatable("gui.modworkers.job.none.tooltip")));
        addRenderableWidget(noneBtn);

        Button fisherBtn = Button.builder(Component.translatable("gui.modworkers.job.fisher"), b -> assignJob(WorkerJob.FISHER))
                .bounds(x + 95, btnY, 75, 20).build();
        fisherBtn.active = currentJob != WorkerJob.FISHER;
        fisherBtn.setTooltip(Tooltip.create(Component.translatable("gui.modworkers.job.fisher.tooltip")));
        addRenderableWidget(fisherBtn);

        addRenderableWidget(Button.builder(Component.translatable("gui.modworkers.close"), b -> onClose())
                .bounds(x + 40, btnY + 30, 100, 20).build());
    }

    private void assignJob(WorkerJob job) {
        PacketDistributor.sendToServer(new AssignJobPayload(worker.getId(), job.ordinal()));
        onClose();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int x = (this.width - PANEL_WIDTH) / 2;
        int y = (this.height - PANEL_HEIGHT) / 2;

        // Solid dark panel
        graphics.fill(x, y, x + PANEL_WIDTH, y + PANEL_HEIGHT, 0xFF2B2B2B);
        graphics.fill(x, y, x + PANEL_WIDTH, y + 1, 0xFF555555);
        graphics.fill(x, y, x + 1, y + PANEL_HEIGHT, 0xFF555555);
        graphics.fill(x + PANEL_WIDTH - 1, y, x + PANEL_WIDTH, y + PANEL_HEIGHT, 0xFF555555);
        graphics.fill(x, y + PANEL_HEIGHT - 1, x + PANEL_WIDTH, y + PANEL_HEIGHT, 0xFF555555);
        // Title bar
        graphics.fill(x + 1, y + 1, x + PANEL_WIDTH - 1, y + 22, 0xFF3C3C3C);

        // Worker name
        Component name = worker.getCustomName() != null ? worker.getCustomName() : Component.literal("???");
        graphics.drawCenteredString(this.font, name, x + PANEL_WIDTH / 2, y + 7, 0xFFFFFF);

        // Current job
        Component jobName = Component.translatable("gui.modworkers.job." + worker.getWorkerJob().getId());
        graphics.drawString(this.font,
                Component.translatable("gui.modworkers.current_job", jobName),
                x + 10, y + 30, 0xAAAAAA, false);

        // Work target info
        if (worker.getWorkTargetPos() != null) {
            var pos = worker.getWorkTargetPos();
            graphics.drawString(this.font,
                    Component.translatable("gui.modworkers.work_target",
                            pos.getX(), pos.getY(), pos.getZ()),
                    x + 10, y + 42, 0x808080, false);
        }

        // Inventory info
        int itemCount = 0;
        for (int i = 0; i < WorkerEntity.INVENTORY_SIZE; i++) {
            if (!worker.getInventory().getStackInSlot(i).isEmpty()) itemCount++;
        }
        graphics.drawString(this.font,
                Component.translatable("gui.modworkers.inventory_slots", itemCount, WorkerEntity.INVENTORY_SIZE),
                x + 10, y + 54, 0x808080, false);

        // Assign label
        graphics.drawString(this.font,
                Component.translatable("gui.modworkers.assign_job"),
                x + 10, y + 60, 0xAAAAAA, false);

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
