package com.cris.modworkers.client;

import com.cris.modworkers.client.ModTheme;
import com.cris.modworkers.network.DismissAlertPayload;
import com.cris.modworkers.network.SyncEventsPayload;
import net.neoforged.neoforge.network.PacketDistributor;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

public class NotebookScreen extends Screen {

    private final List<SyncEventsPayload.AlertData> alerts;
    private final List<SyncEventsPayload.WorkerStatus> workers;

    private enum Tab { ALERTS, WORKERS }
    private Tab currentTab = Tab.WORKERS;

    private int scrollOffset = 0;
    private int lastMouseX, lastMouseY;
    private static final int PANEL_WIDTH = 320;
    private static final int PANEL_HEIGHT = 240;
    private static final int LINE_HEIGHT = 14;
    private static final int VISIBLE_LINES = 13;

    public NotebookScreen(List<SyncEventsPayload.AlertData> alerts,
                          List<SyncEventsPayload.WorkerStatus> workers) {
        super(Component.translatable("gui.modworkers.notebook_title"));
        this.alerts = alerts;
        this.workers = workers;
        if (!alerts.isEmpty()) currentTab = Tab.ALERTS;
    }

    @Override
    protected void init() {
        super.init();
        int x = (this.width - PANEL_WIDTH) / 2;
        int y = (this.height - PANEL_HEIGHT) / 2;

        addRenderableWidget(Button.builder(
                Component.translatable("gui.modworkers.tab_alerts", alerts.size()),
                b -> { currentTab = Tab.ALERTS; scrollOffset = 0; }
        ).bounds(x + 4, y + 4, PANEL_WIDTH / 2 - 6, 18).build());

        addRenderableWidget(Button.builder(
                Component.translatable("gui.modworkers.tab_workers", workers.size()),
                b -> { currentTab = Tab.WORKERS; scrollOffset = 0; }
        ).bounds(x + PANEL_WIDTH / 2 + 2, y + 4, PANEL_WIDTH / 2 - 6, 18).build());

        addRenderableWidget(Button.builder(Component.translatable("gui.modworkers.close"), b -> onClose())
                .bounds(x + PANEL_WIDTH / 2 - 40, y + PANEL_HEIGHT - 24, 80, 20).build());
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int maxItems = currentTab == Tab.ALERTS ? alerts.size() : workers.size();
        if (scrollY > 0) scrollOffset = Math.max(0, scrollOffset - 2);
        else if (scrollY < 0) scrollOffset = Math.min(Math.max(0, maxItems - VISIBLE_LINES), scrollOffset + 2);
        return true;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        graphics.fill(0, 0, this.width, this.height, 0xC0000000);

        int x = (this.width - PANEL_WIDTH) / 2;
        int y = (this.height - PANEL_HEIGHT) / 2;

        ModTheme.drawPanel(graphics, x, y, PANEL_WIDTH, PANEL_HEIGHT);

        int contentY = y + 28;

        if (currentTab == Tab.ALERTS) {
            renderAlerts(graphics, x, contentY);
        } else {
            renderWorkers(graphics, x, contentY);
        }

        // Scroll bar
        int maxItems = currentTab == Tab.ALERTS ? alerts.size() : workers.size();
        if (maxItems > VISIBLE_LINES) {
            int barH = PANEL_HEIGHT - 56;
            int thumbH = Math.max(15, barH * VISIBLE_LINES / maxItems);
            int thumbY = contentY + (barH - thumbH) * scrollOffset / Math.max(1, maxItems - VISIBLE_LINES);
            graphics.fill(x + PANEL_WIDTH - 8, contentY, x + PANEL_WIDTH - 4, contentY + barH, 0x30000000);
            graphics.fill(x + PANEL_WIDTH - 8, thumbY, x + PANEL_WIDTH - 4, thumbY + thumbH, 0x80000000);
        }

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private void renderAlerts(GuiGraphics graphics, int x, int startY) {
        if (alerts.isEmpty()) {
            graphics.drawString(this.font, Component.translatable("gui.modworkers.no_alerts"),
                    x + 10, startY + 4, ModTheme.TEXT_GREEN, false);
            return;
        }

        for (int i = 0; i < VISIBLE_LINES && scrollOffset + i < alerts.size(); i++) {
            SyncEventsPayload.AlertData alert = alerts.get(scrollOffset + i);
            int lineY = startY + 4 + i * LINE_HEIGHT;

            long day = alert.gameTime() / 24000 + 1;

            // Red exclamation
            graphics.drawString(this.font, "!", x + 6, lineY, ModTheme.TEXT_RED, false);

            // Day
            graphics.drawString(this.font, "D" + day, x + 14, lineY, ModTheme.TEXT_LIGHT, false);

            // Worker name
            graphics.drawString(this.font, alert.workerName(), x + 42, lineY, ModTheme.TEXT_GREEN, false);

            // Alert description
            int nameW = this.font.width(alert.workerName());
            Component desc = Component.translatable("alert.modworkers." + alert.alertKey(), alert.detail());
            graphics.drawString(this.font, desc, x + 45 + nameW, lineY, ModTheme.TEXT_RED, false);

            // Dismiss X button
            int xBtnX = x + PANEL_WIDTH - 18;
            boolean xHovered = lastMouseX >= xBtnX && lastMouseX < xBtnX + 10
                    && lastMouseY >= lineY && lastMouseY < lineY + LINE_HEIGHT;
            graphics.drawString(this.font, "✕", xBtnX, lineY, xHovered ? 0xFF000000 : ModTheme.TEXT_LIGHT, false);
        }
    }

    private void renderWorkers(GuiGraphics graphics, int x, int startY) {
        if (workers.isEmpty()) {
            graphics.drawString(this.font, Component.translatable("gui.modworkers.no_workers_found"),
                    x + 10, startY + 4, ModTheme.TEXT_LIGHT, false);
            return;
        }

        for (int i = 0; i < VISIBLE_LINES && scrollOffset + i < workers.size(); i++) {
            SyncEventsPayload.WorkerStatus w = workers.get(scrollOffset + i);
            int lineY = startY + 4 + i * LINE_HEIGHT;

            boolean hasProblem = !w.problem().isEmpty() && !w.problem().equals("no_work")
                    && !w.problem().equals("patrolling") && !w.problem().equals("guarding");

            // Exclamation if problem
            if (hasProblem) {
                graphics.drawString(this.font, "!", x + 6, lineY, ModTheme.TEXT_RED, false);
            }

            // Name
            graphics.drawString(this.font, w.name(), x + 14, lineY, ModTheme.TEXT_GREEN, false);
            int nameW = this.font.width(w.name());

            // Job
            Component jobName = Component.translatable("gui.modworkers.job." + w.job());
            graphics.drawString(this.font, "[" + jobName.getString() + "]",
                    x + 17 + nameW, lineY, ModTheme.TEXT_MID, false);
            int jobW = this.font.width("[" + jobName.getString() + "]");

            // Status
            int statusX = x + 20 + nameW + jobW;
            if (hasProblem) {
                Component problemDesc = Component.translatable("problem.modworkers." + w.problem());
                graphics.drawString(this.font, problemDesc, statusX, lineY, ModTheme.TEXT_RED, false);
            } else {
                Component statusDesc = Component.translatable("status.modworkers." + w.status());
                int statusColor = w.status().equals("working") ? ModTheme.TEXT_GREEN : ModTheme.TEXT_LIGHT;
                graphics.drawString(this.font, statusDesc, statusX, lineY, statusColor, false);
            }
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && currentTab == Tab.ALERTS && !alerts.isEmpty()) {
            int x = (this.width - PANEL_WIDTH) / 2;
            int contentY = (this.height - PANEL_HEIGHT) / 2 + 28;
            int xBtnX = x + PANEL_WIDTH - 18;

            for (int i = 0; i < VISIBLE_LINES && scrollOffset + i < alerts.size(); i++) {
                int lineY = contentY + 4 + i * LINE_HEIGHT;
                if (mouseX >= xBtnX && mouseX < xBtnX + 10
                        && mouseY >= lineY && mouseY < lineY + LINE_HEIGHT) {
                    int alertIdx = scrollOffset + i;
                    PacketDistributor.sendToServer(new DismissAlertPayload(alertIdx));
                    alerts.remove(alertIdx);
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
