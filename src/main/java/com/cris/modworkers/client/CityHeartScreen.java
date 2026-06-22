package com.cris.modworkers.client;

import com.cris.modworkers.ModWorkers;
import com.cris.modworkers.blockentity.CityHeartBlockEntity;
import com.cris.modworkers.menu.CityHeartMenu;
import com.cris.modworkers.network.HireWorkerPayload;
import com.cris.modworkers.worker.WorkerJob;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

public class CityHeartScreen extends AbstractContainerScreen<CityHeartMenu> {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(ModWorkers.MODID, "textures/gui/city_heart.png");

    private enum Tab { UPGRADE, HIRE, ZONES }
    private Tab currentTab = Tab.UPGRADE;

    // Upgrade tab widgets
    private Button upgradeButton;

    // Hire tab widgets
    private EditBox nameField;
    private Button hireButton;

    // Tab buttons
    private Button tabUpgrade;
    private Button tabHire;
    private Button tabZones;

    public CityHeartScreen(CityHeartMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 166;
    }

    @Override
    protected void init() {
        super.init();

        int x = (this.width - this.imageWidth) / 2;
        int y = (this.height - this.imageHeight) / 2;

        // Tab buttons along the top
        tabUpgrade = Button.builder(Component.translatable("gui.modworkers.tab.upgrade"), b -> switchTab(Tab.UPGRADE))
                .bounds(x, y - 20, 58, 20).build();
        tabHire = Button.builder(Component.translatable("gui.modworkers.tab.hire"), b -> switchTab(Tab.HIRE))
                .bounds(x + 59, y - 20, 58, 20).build();
        tabZones = Button.builder(Component.translatable("gui.modworkers.tab.zones"), b -> {})
                .bounds(x + 118, y - 20, 58, 20).build();
        tabZones.active = false; // Disabled until M4

        addRenderableWidget(tabUpgrade);
        addRenderableWidget(tabHire);
        addRenderableWidget(tabZones);

        // Upgrade button
        upgradeButton = Button.builder(Component.translatable("gui.modworkers.upgrade"), b -> {
            if (this.menu.clickMenuButton(this.minecraft.player, CityHeartMenu.BTN_UPGRADE)) {
                this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, CityHeartMenu.BTN_UPGRADE);
            }
        }).bounds(x + 62, y + 62, 72, 18).build();
        addRenderableWidget(upgradeButton);

        // Name field for hire tab
        nameField = new EditBox(this.font, x + 30, y + 30, 116, 16,
                Component.translatable("gui.modworkers.name_field"));
        nameField.setMaxLength(32);
        nameField.setVisible(false);
        addRenderableWidget(nameField);

        // Hire button
        hireButton = Button.builder(Component.translatable("gui.modworkers.hire"), b -> {
            String name = nameField.getValue().trim();
            if (!name.isEmpty()) {
                PacketDistributor.sendToServer(new HireWorkerPayload(
                        this.menu.getBlockEntity().getBlockPos(),
                        name,
                        WorkerJob.NONE.ordinal()
                ));
                nameField.setValue("");
            }
        }).bounds(x + 62, y + 55, 72, 18).build();
        hireButton.visible = false;
        addRenderableWidget(hireButton);

        switchTab(Tab.UPGRADE);
    }

    private void switchTab(Tab tab) {
        this.currentTab = tab;

        // Toggle visibility
        boolean isUpgrade = tab == Tab.UPGRADE;
        boolean isHire = tab == Tab.HIRE;

        upgradeButton.visible = isUpgrade;

        nameField.setVisible(isHire);
        hireButton.visible = isHire;

        // Toggle deposit slots visibility
        this.menu.setDepositSlotsActive(isUpgrade);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = (this.width - this.imageWidth) / 2;
        int y = (this.height - this.imageHeight) / 2;

        // Draw a vanilla-style container background
        graphics.blit(ResourceLocation.withDefaultNamespace("textures/gui/container/generic_54.png"),
                x, y, 0, 0, this.imageWidth, this.imageHeight);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        CityHeartBlockEntity be = this.menu.getBlockEntity();

        switch (currentTab) {
            case UPGRADE -> {
                String levelText = Component.translatable("gui.modworkers.level",
                        be.getHeartLevel(), CityHeartBlockEntity.MAX_LEVEL).getString();
                graphics.drawString(this.font, levelText, 8, 8, 0x404040, false);

                if (be.canUpgrade()) {
                    var req = be.getRequiredMaterials();
                    int yPos = 50;
                    graphics.drawString(this.font,
                            Component.translatable("gui.modworkers.required").getString(),
                            8, yPos, 0x404040, false);
                } else {
                    graphics.drawString(this.font,
                            Component.translatable("gui.modworkers.max_level").getString(),
                            8, 50, 0x404040, false);
                    upgradeButton.active = false;
                }
            }
            case HIRE -> {
                int cost = be.getHiringCostLevels();
                int hired = be.getHiredCount();
                graphics.drawString(this.font,
                        Component.translatable("gui.modworkers.hire_info", hired).getString(),
                        8, 8, 0x404040, false);
                graphics.drawString(this.font,
                        Component.translatable("gui.modworkers.hire_cost", cost).getString(),
                        8, 20, 0x404040, false);
            }
            case ZONES -> {
                graphics.drawString(this.font,
                        Component.translatable("gui.modworkers.zones_placeholder").getString(),
                        8, 8, 0x808080, false);
            }
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        this.renderTooltip(graphics, mouseX, mouseY);
    }
}
