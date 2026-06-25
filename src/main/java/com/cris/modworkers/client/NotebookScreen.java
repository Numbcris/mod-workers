package com.cris.modworkers.client;

import com.cris.modworkers.network.DismissAlertPayload;
import com.cris.modworkers.network.MarkAlertResolvedPayload;
import com.cris.modworkers.network.OpenLinkedStoragePayload;
import com.cris.modworkers.network.OpenWorkerMenuPayload;
import com.cris.modworkers.network.RequestStorageItemsPayload;
import com.cris.modworkers.network.SyncEventsPayload;
import com.cris.modworkers.network.TeleportToWorkerPayload;
import com.cris.modworkers.network.UnlinkStoragePayload;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;

import java.util.List;

public class NotebookScreen extends Screen {

    private final List<SyncEventsPayload.AlertData> alerts;
    private final List<SyncEventsPayload.WorkerStatus> workers;
    private final int heartLevel;
    private final List<Long> linkedStorages;

    private enum Tab { ALERTS, WORKERS, STORAGE }
    private Tab currentTab = Tab.WORKERS;

    private int scrollOffset = 0;
    private int lastMouseX, lastMouseY;

    // Pending tooltip to render after super.render()
    private Component pendingTooltip = null;

    private static final int PANEL_WIDTH  = 320;
    private static final int PANEL_HEIGHT = 240;
    private static final int LINE_HEIGHT  = 14;
    private static final int VISIBLE_LINES = 13;

    private static final int BTN_W = 10;
    private static final int ALERTS_BTN_DISMISS  = 14;
    private static final int ALERTS_BTN_RESOLVE  = 27;
    private static final int ALERTS_BTN_TELEPORT = 40;
    private static final int WORKERS_BTN_MANAGE  = 14;
    private static final int STORAGE_BTN_UNLINK  = 14;
    private static final int STORAGE_BTN_OPEN    = 27;

    private Button workbenchBtn;

    public NotebookScreen(List<SyncEventsPayload.AlertData> alerts,
                          List<SyncEventsPayload.WorkerStatus> workers,
                          int heartLevel,
                          List<Long> linkedStorages) {
        super(Component.translatable("gui.modworkers.notebook_title"));
        this.alerts         = alerts;
        this.workers        = workers;
        this.heartLevel     = heartLevel;
        this.linkedStorages = linkedStorages;
        if (!alerts.isEmpty()) currentTab = Tab.ALERTS;
    }

    @Override
    protected void init() {
        super.init();
        int x = (this.width - PANEL_WIDTH) / 2;
        int y = (this.height - PANEL_HEIGHT) / 2;
        int tabW = (PANEL_WIDTH - 16) / 3;

        addRenderableWidget(Button.builder(
                Component.translatable("gui.modworkers.tab_alerts", alerts.size()),
                b -> { currentTab = Tab.ALERTS; scrollOffset = 0; }
        ).bounds(x + 4, y + 4, tabW, 18).build());

        addRenderableWidget(Button.builder(
                Component.translatable("gui.modworkers.tab_workers", workers.size()),
                b -> { currentTab = Tab.WORKERS; scrollOffset = 0; }
        ).bounds(x + 4 + tabW + 3, y + 4, tabW, 18).build());

        addRenderableWidget(Button.builder(
                Component.translatable("gui.modworkers.tab_storage", linkedStorages.size()),
                b -> { currentTab = Tab.STORAGE; scrollOffset = 0; }
        ).bounds(x + 4 + (tabW + 3) * 2, y + 4, tabW, 18).build());

        addRenderableWidget(Button.builder(Component.translatable("gui.modworkers.close"), b -> onClose())
                .bounds(x + PANEL_WIDTH / 2 - 40, y + PANEL_HEIGHT - 24, 80, 20).build());

        workbenchBtn = Button.builder(
                Component.translatable("gui.modworkers.open_workbench"),
                b -> { PacketDistributor.sendToServer(new RequestStorageItemsPayload()); onClose(); }
        ).bounds(x + 4, y + PANEL_HEIGHT - 46, 110, 16).build();
        addRenderableWidget(workbenchBtn);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int maxItems = switch (currentTab) {
            case ALERTS  -> alerts.size();
            case WORKERS -> workers.size();
            case STORAGE -> linkedStorages.size();
        };
        if (scrollY > 0) scrollOffset = Math.max(0, scrollOffset - 2);
        else if (scrollY < 0) scrollOffset = Math.min(Math.max(0, maxItems - VISIBLE_LINES), scrollOffset + 2);
        return true;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {}

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        pendingTooltip = null;

        graphics.fill(0, 0, this.width, this.height, 0xC0000000);

        int x = (this.width - PANEL_WIDTH) / 2;
        int y = (this.height - PANEL_HEIGHT) / 2;

        ModTheme.drawPanel(graphics, x, y, PANEL_WIDTH, PANEL_HEIGHT);

        int contentY = y + 28;
        workbenchBtn.visible = currentTab == Tab.STORAGE && heartLevel >= 3 && !linkedStorages.isEmpty();

        switch (currentTab) {
            case ALERTS  -> renderAlerts(graphics, x, contentY);
            case WORKERS -> renderWorkers(graphics, x, contentY);
            case STORAGE -> renderStorage(graphics, x, contentY);
        }

        // Scroll bar
        int maxItems = switch (currentTab) {
            case ALERTS -> alerts.size();
            case WORKERS -> workers.size();
            case STORAGE -> linkedStorages.size();
        };
        if (maxItems > VISIBLE_LINES) {
            int barH = PANEL_HEIGHT - 56;
            int thumbH = Math.max(15, barH * VISIBLE_LINES / maxItems);
            int thumbY = contentY + (barH - thumbH) * scrollOffset / Math.max(1, maxItems - VISIBLE_LINES);
            graphics.fill(x + PANEL_WIDTH - 8, contentY, x + PANEL_WIDTH - 4, contentY + barH, 0x30000000);
            graphics.fill(x + PANEL_WIDTH - 8, thumbY, x + PANEL_WIDTH - 4, thumbY + thumbH, 0x80000000);
        }

        super.render(graphics, mouseX, mouseY, partialTick);

        if (pendingTooltip != null) {
            graphics.renderTooltip(font, pendingTooltip, mouseX, mouseY);
        }
    }

    // --- Alerts ---

    private void renderAlerts(GuiGraphics g, int x, int startY) {
        if (alerts.isEmpty()) {
            g.drawString(font, Component.translatable("gui.modworkers.no_alerts"),
                    x + 10, startY + 4, ModTheme.TEXT_GREEN, false);
            return;
        }

        for (int i = 0; i < VISIBLE_LINES && scrollOffset + i < alerts.size(); i++) {
            SyncEventsPayload.AlertData alert = alerts.get(scrollOffset + i);
            int lineY = startY + 4 + i * LINE_HEIGHT;
            boolean resolved = alert.resolved();
            int textColor = resolved ? 0xFF666666 : ModTheme.TEXT_LIGHT;

            g.drawString(font, resolved ? "✓" : "!", x + 6, lineY,
                    resolved ? 0xFF44BB44 : ModTheme.TEXT_RED, false);

            long day = alert.gameTime() / 24000 + 1;
            g.drawString(font, "D" + day, x + 14, lineY, textColor, false);

            String fullText = alert.workerName() + ": "
                    + Component.translatable("alert.modworkers." + alert.alertKey(), alert.detail()).getString();
            int maxW = PANEL_WIDTH - 60 - ALERTS_BTN_TELEPORT;
            g.drawString(font, font.plainSubstrByWidth(fullText, maxW), x + 42, lineY,
                    resolved ? 0xFF555555 : ModTheme.TEXT_GREEN, false);

            int xDismiss  = x + PANEL_WIDTH - ALERTS_BTN_DISMISS;
            int xResolve  = x + PANEL_WIDTH - ALERTS_BTN_RESOLVE;
            int xTeleport = x + PANEL_WIDTH - ALERTS_BTN_TELEPORT;
            boolean hasUUID = !alert.workerUUID().isEmpty();

            boolean hD = isHovered(xDismiss,  lineY);
            boolean hR = isHovered(xResolve,  lineY);
            boolean hT = isHovered(xTeleport, lineY);

            g.drawString(font, "✕", xDismiss, lineY,  hD ? 0xFFFFFFFF : ModTheme.TEXT_LIGHT, false);
            g.drawString(font, resolved ? "○" : "✓", xResolve, lineY,
                    hR ? 0xFFFFFFFF : (resolved ? 0xFF888888 : 0xFF44BB44), false);
            g.drawString(font, "→", xTeleport, lineY,
                    hT && hasUUID ? 0xFFFFFFFF : (hasUUID ? 0xFF44AAFF : 0xFF444444), false);

            if (hD) pendingTooltip = Component.translatable("tooltip.modworkers.dismiss_alert");
            else if (hR) pendingTooltip = Component.translatable(resolved ? "tooltip.modworkers.mark_unresolved" : "tooltip.modworkers.mark_resolved");
            else if (hT && hasUUID) pendingTooltip = Component.translatable("tooltip.modworkers.teleport");
        }
    }

    // --- Workers ---

    private void renderWorkers(GuiGraphics g, int x, int startY) {
        if (workers.isEmpty()) {
            g.drawString(font, Component.translatable("gui.modworkers.no_workers_found"),
                    x + 10, startY + 4, ModTheme.TEXT_LIGHT, false);
            return;
        }

        for (int i = 0; i < VISIBLE_LINES && scrollOffset + i < workers.size(); i++) {
            SyncEventsPayload.WorkerStatus w = workers.get(scrollOffset + i);
            int lineY = startY + 4 + i * LINE_HEIGHT;

            boolean hasProblem = !w.problem().isEmpty()
                    && !w.problem().equals("no_work")
                    && !w.problem().equals("patrolling")
                    && !w.problem().equals("guarding");

            if (hasProblem) g.drawString(font, "!", x + 6, lineY, ModTheme.TEXT_RED, false);

            g.drawString(font, w.name(), x + 14, lineY, ModTheme.TEXT_GREEN, false);
            int nameW = font.width(w.name());

            String jobStr = "[" + Component.translatable("gui.modworkers.job." + w.job()).getString() + "]";
            g.drawString(font, jobStr, x + 17 + nameW, lineY, ModTheme.TEXT_MID, false);
            int jobW = font.width(jobStr);

            int manageX    = x + PANEL_WIDTH - WORKERS_BTN_MANAGE;
            int statusX    = x + 20 + nameW + jobW;
            int maxStatusW = manageX - 4 - statusX;

            if (hasProblem) {
                String txt = font.plainSubstrByWidth(
                        Component.translatable("problem.modworkers." + w.problem()).getString(), maxStatusW);
                g.drawString(font, txt, statusX, lineY, ModTheme.TEXT_RED, false);
            } else {
                String txt = font.plainSubstrByWidth(
                        Component.translatable("status.modworkers." + w.status()).getString(), maxStatusW);
                g.drawString(font, txt, statusX, lineY,
                        w.status().equals("working") ? ModTheme.TEXT_GREEN : ModTheme.TEXT_LIGHT, false);
            }

            boolean hM = isHovered(manageX, lineY);
            g.drawString(font, "▶", manageX, lineY, hM ? 0xFFFFFFFF : ModTheme.TEXT_MID, false);
            if (hM) pendingTooltip = Component.translatable("tooltip.modworkers.manage_worker");
        }
    }

    // --- Storage ---

    private void renderStorage(GuiGraphics g, int x, int startY) {
        if (heartLevel < 3) {
            g.drawString(font, Component.translatable("gui.modworkers.storage_requires_level"),
                    x + 10, startY + 4, ModTheme.TEXT_RED, false);
            return;
        }

        if (linkedStorages.isEmpty()) {
            g.drawString(font, Component.translatable("gui.modworkers.no_linked_storages"),
                    x + 10, startY + 4, ModTheme.TEXT_LIGHT, false);
            g.drawString(font, Component.translatable("gui.modworkers.link_storage_hint"),
                    x + 10, startY + 4 + LINE_HEIGHT, ModTheme.TEXT_MID, false);
            return;
        }

        for (int i = 0; i < VISIBLE_LINES && scrollOffset + i < linkedStorages.size(); i++) {
            BlockPos pos = BlockPos.of(linkedStorages.get(scrollOffset + i));
            int lineY = startY + 4 + i * LINE_HEIGHT;

            int unlinkX = x + PANEL_WIDTH - STORAGE_BTN_UNLINK;
            int openX   = x + PANEL_WIDTH - STORAGE_BTN_OPEN;
            int maxW    = openX - 6 - (x + 10);

            String label = "(" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + ")";
            g.drawString(font, font.plainSubstrByWidth(label, maxW), x + 10, lineY, ModTheme.TEXT_LIGHT, false);

            boolean hOpen   = isHovered(openX,   lineY);
            boolean hUnlink = isHovered(unlinkX, lineY);

            g.drawString(font, "↗", openX,   lineY, hOpen   ? 0xFFFFFFFF : 0xFF44AAFF, false);
            g.drawString(font, "✕", unlinkX, lineY, hUnlink ? 0xFFFFFFFF : ModTheme.TEXT_LIGHT, false);

            if (hOpen)   pendingTooltip = Component.translatable("tooltip.modworkers.open_storage");
            if (hUnlink) pendingTooltip = Component.translatable("tooltip.modworkers.unlink_storage");
        }
    }

    // --- Helpers ---

    private boolean isHovered(int btnX, int lineY) {
        return lastMouseX >= btnX && lastMouseX < btnX + BTN_W
                && lastMouseY >= lineY && lastMouseY < lineY + LINE_HEIGHT;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);

        int x = (this.width - PANEL_WIDTH) / 2;
        int contentY = (this.height - PANEL_HEIGHT) / 2 + 28;

        if (currentTab == Tab.ALERTS && !alerts.isEmpty()) {
            int xDismiss  = x + PANEL_WIDTH - ALERTS_BTN_DISMISS;
            int xResolve  = x + PANEL_WIDTH - ALERTS_BTN_RESOLVE;
            int xTeleport = x + PANEL_WIDTH - ALERTS_BTN_TELEPORT;

            for (int i = 0; i < VISIBLE_LINES && scrollOffset + i < alerts.size(); i++) {
                int lineY = contentY + 4 + i * LINE_HEIGHT;
                if (mouseY < lineY || mouseY >= lineY + LINE_HEIGHT) continue;
                int idx = scrollOffset + i;
                SyncEventsPayload.AlertData alert = alerts.get(idx);

                if (mouseX >= xDismiss && mouseX < xDismiss + BTN_W) {
                    PacketDistributor.sendToServer(new DismissAlertPayload(idx));
                    alerts.remove(idx);
                    return true;
                }
                if (mouseX >= xResolve && mouseX < xResolve + BTN_W) {
                    boolean newState = !alert.resolved();
                    PacketDistributor.sendToServer(new MarkAlertResolvedPayload(idx, newState));
                    alerts.set(idx, new SyncEventsPayload.AlertData(
                            alert.gameTime(), alert.workerName(), alert.alertKey(), alert.detail(),
                            alert.workerUUID(), newState));
                    return true;
                }
                if (mouseX >= xTeleport && mouseX < xTeleport + BTN_W && !alert.workerUUID().isEmpty()) {
                    PacketDistributor.sendToServer(new TeleportToWorkerPayload(alert.workerUUID()));
                    onClose();
                    return true;
                }
            }
        }

        if (currentTab == Tab.WORKERS && !workers.isEmpty()) {
            int manageX = x + PANEL_WIDTH - WORKERS_BTN_MANAGE;
            for (int i = 0; i < VISIBLE_LINES && scrollOffset + i < workers.size(); i++) {
                int lineY = contentY + 4 + i * LINE_HEIGHT;
                if (mouseY < lineY || mouseY >= lineY + LINE_HEIGHT) continue;
                SyncEventsPayload.WorkerStatus w = workers.get(scrollOffset + i);
                if (mouseX >= manageX && mouseX < manageX + BTN_W && !w.workerUUID().isEmpty()) {
                    PacketDistributor.sendToServer(new OpenWorkerMenuPayload(w.workerUUID()));
                    onClose();
                    return true;
                }
            }
        }

        if (currentTab == Tab.STORAGE && !linkedStorages.isEmpty()) {
            int unlinkX = x + PANEL_WIDTH - STORAGE_BTN_UNLINK;
            int openX   = x + PANEL_WIDTH - STORAGE_BTN_OPEN;
            for (int i = 0; i < VISIBLE_LINES && scrollOffset + i < linkedStorages.size(); i++) {
                int lineY = contentY + 4 + i * LINE_HEIGHT;
                if (mouseY < lineY || mouseY >= lineY + LINE_HEIGHT) continue;
                BlockPos pos = BlockPos.of(linkedStorages.get(scrollOffset + i));

                if (mouseX >= unlinkX && mouseX < unlinkX + BTN_W) {
                    PacketDistributor.sendToServer(new UnlinkStoragePayload(pos));
                    linkedStorages.remove(scrollOffset + i);
                    return true;
                }
                if (mouseX >= openX && mouseX < openX + BTN_W) {
                    PacketDistributor.sendToServer(new OpenLinkedStoragePayload(pos));
                    onClose();
                    return true;
                }
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
