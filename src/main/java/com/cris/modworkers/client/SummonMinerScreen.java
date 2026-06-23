package com.cris.modworkers.client;

import com.cris.modworkers.network.SummonMinerPayload;
import com.cris.modworkers.network.SyncMinersPayload;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

public class SummonMinerScreen extends Screen {

    private final BlockPos bannerPos;
    private final List<SyncMinersPayload.MinerEntry> miners;
    private static final int PANEL_WIDTH = 180;

    public SummonMinerScreen(BlockPos bannerPos, List<SyncMinersPayload.MinerEntry> miners) {
        super(Component.translatable("gui.modworkers.summon_miner_title"));
        this.bannerPos = bannerPos;
        this.miners = miners;
    }

    @Override
    protected void init() {
        super.init();

        int panelHeight = 50 + miners.size() * 24 + 30;
        int x = (this.width - PANEL_WIDTH) / 2;
        int y = (this.height - panelHeight) / 2;

        if (miners.isEmpty()) {
            addRenderableWidget(Button.builder(Component.translatable("gui.modworkers.close"), b -> onClose())
                    .bounds(x + 40, y + 40, 100, 20).build());
            return;
        }

        for (int i = 0; i < miners.size(); i++) {
            SyncMinersPayload.MinerEntry miner = miners.get(i);
            addRenderableWidget(Button.builder(Component.literal(miner.name()), b -> {
                PacketDistributor.sendToServer(new SummonMinerPayload(miner.entityId(), bannerPos));
                onClose();
            }).bounds(x + 10, y + 40 + i * 24, PANEL_WIDTH - 20, 20).build());
        }

        addRenderableWidget(Button.builder(Component.translatable("gui.modworkers.cancel"), b -> onClose())
                .bounds(x + 40, y + 44 + miners.size() * 24, 100, 20).build());
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, this.width, this.height, 0xA0000000);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int panelHeight = 50 + Math.max(1, miners.size()) * 24 + 30;
        int x = (this.width - PANEL_WIDTH) / 2;
        int y = (this.height - panelHeight) / 2;

        graphics.fill(x, y, x + PANEL_WIDTH, y + panelHeight, 0xFF2B2B2B);
        // Border
        graphics.fill(x, y, x + PANEL_WIDTH, y + 1, 0xFF555555);
        graphics.fill(x, y + panelHeight - 1, x + PANEL_WIDTH, y + panelHeight, 0xFF555555);
        graphics.fill(x, y, x + 1, y + panelHeight, 0xFF555555);
        graphics.fill(x + PANEL_WIDTH - 1, y, x + PANEL_WIDTH, y + panelHeight, 0xFF555555);

        // Title
        graphics.drawCenteredString(this.font, this.title, x + PANEL_WIDTH / 2, y + 8, 0xFFFFFF);

        if (miners.isEmpty()) {
            graphics.drawCenteredString(this.font,
                    Component.translatable("message.modworkers.no_available_miner"),
                    x + PANEL_WIDTH / 2, y + 24, 0xFF6666);
        } else {
            graphics.drawString(this.font,
                    Component.translatable("gui.modworkers.select_miner"),
                    x + 10, y + 24, 0xAAAAAA, false);
        }

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
