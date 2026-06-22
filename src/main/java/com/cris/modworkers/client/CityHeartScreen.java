package com.cris.modworkers.client;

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
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

public class CityHeartScreen extends AbstractContainerScreen<CityHeartMenu> {

    private static final ResourceLocation INVENTORY_TEXTURE =
            ResourceLocation.withDefaultNamespace("textures/gui/container/inventory.png");

    private enum Tab { UPGRADE, HIRE, ZONES }
    private Tab currentTab = Tab.UPGRADE;

    private Button upgradeButton;
    private EditBox nameField;
    private Button hireButton;
    private Button tabUpgrade;
    private Button tabHire;
    private Button tabZones;

    public CityHeartScreen(CityHeartMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 166;
        this.inventoryLabelY = this.imageHeight - 94;
        this.titleLabelY = -100; // hide default title
    }

    @Override
    protected void init() {
        super.init();

        int x = this.leftPos;
        int y = this.topPos;

        // Tab buttons along the top
        tabUpgrade = Button.builder(Component.translatable("gui.modworkers.tab.upgrade"), b -> switchTab(Tab.UPGRADE))
                .bounds(x, y - 22, 58, 20).build();
        tabHire = Button.builder(Component.translatable("gui.modworkers.tab.hire"), b -> switchTab(Tab.HIRE))
                .bounds(x + 59, y - 22, 58, 20).build();
        tabZones = Button.builder(Component.translatable("gui.modworkers.tab.zones"), b -> {})
                .bounds(x + 118, y - 22, 58, 20).build();
        tabZones.active = false;

        addRenderableWidget(tabUpgrade);
        addRenderableWidget(tabHire);
        addRenderableWidget(tabZones);

        // Upgrade tab: confirm button
        upgradeButton = Button.builder(Component.translatable("gui.modworkers.upgrade"), b -> {
            this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, CityHeartMenu.BTN_UPGRADE);
        }).bounds(x + 108, y + 56, 60, 18).build();
        addRenderableWidget(upgradeButton);

        // Hire tab: name field + hire button
        nameField = new EditBox(this.font, x + 30, y + 36, 116, 16,
                Component.translatable("gui.modworkers.name_field"));
        nameField.setMaxLength(32);
        nameField.setHint(Component.translatable("gui.modworkers.name_hint"));
        nameField.setVisible(false);
        addRenderableWidget(nameField);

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
        }).bounds(x + 52, y + 58, 72, 20).build();
        hireButton.visible = false;
        addRenderableWidget(hireButton);

        switchTab(Tab.UPGRADE);
    }

    private void switchTab(Tab tab) {
        this.currentTab = tab;

        boolean isUpgrade = tab == Tab.UPGRADE;
        boolean isHire = tab == Tab.HIRE;

        upgradeButton.visible = isUpgrade;
        upgradeButton.active = isUpgrade && this.menu.getBlockEntity().canUpgrade();

        nameField.setVisible(isHire);
        nameField.setFocused(isHire);
        hireButton.visible = isHire;

        this.menu.setDepositSlotsActive(isUpgrade);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (nameField != null && nameField.isVisible() && nameField.isFocused()) {
            if (keyCode == 256) { // Escape
                this.minecraft.player.closeContainer();
                return true;
            }
            return nameField.keyPressed(keyCode, scanCode, modifiers) || nameField.canConsumeInput();
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = this.leftPos;
        int y = this.topPos;

        // Main panel background (Minecraft-style 3D panel)
        drawPanel(graphics, x, y, imageWidth, imageHeight);

        // Draw slot backgrounds for active deposit slots
        if (currentTab == Tab.UPGRADE) {
            for (int i = 0; i < CityHeartBlockEntity.DEPOSIT_SLOTS; i++) {
                Slot slot = this.menu.getSlot(i);
                if (slot.isActive()) {
                    drawSlotBg(graphics, x + slot.x - 1, y + slot.y - 1);
                }
            }
        }

        // Draw player inventory slot backgrounds
        int invStart = CityHeartBlockEntity.DEPOSIT_SLOTS;
        for (int i = invStart; i < this.menu.slots.size(); i++) {
            Slot slot = this.menu.getSlot(i);
            drawSlotBg(graphics, x + slot.x - 1, y + slot.y - 1);
        }
    }

    private void drawPanel(GuiGraphics g, int x, int y, int w, int h) {
        // Fill
        g.fill(x, y, x + w, y + h, 0xFFC6C6C6);
        // Top highlight
        g.fill(x, y, x + w - 1, y + 1, 0xFFFFFFFF);
        g.fill(x, y, x + 1, y + h - 1, 0xFFFFFFFF);
        // Bottom shadow
        g.fill(x + 1, y + h - 1, x + w, y + h, 0xFF555555);
        g.fill(x + w - 1, y + 1, x + w, y + h, 0xFF555555);
        // Inner border
        g.fill(x + 1, y + 1, x + w - 1, y + 2, 0xFFDBDBDB);
        g.fill(x + 1, y + 1, x + 2, y + h - 1, 0xFFDBDBDB);
        g.fill(x + 2, y + h - 2, x + w - 1, y + h - 1, 0xFF8B8B8B);
        g.fill(x + w - 2, y + 2, x + w - 1, y + h - 1, 0xFF8B8B8B);
    }

    private void drawSlotBg(GuiGraphics g, int x, int y) {
        // Sunken slot (dark top-left, light bottom-right)
        g.fill(x, y, x + 18, y + 18, 0xFF8B8B8B);
        g.fill(x + 1, y + 1, x + 17, y + 17, 0xFF373737);
        g.fill(x + 1, y + 1, x + 17, y + 17, 0xFF8B8B8B);
        // Inner dark
        g.fill(x, y, x + 17, y + 1, 0xFF373737);
        g.fill(x, y, x + 1, y + 17, 0xFF373737);
        // Inner fill
        g.fill(x + 1, y + 1, x + 17, y + 17, 0xFF8B8B8B);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        CityHeartBlockEntity be = this.menu.getBlockEntity();

        // Separator line above player inventory
        graphics.fill(7, imageHeight - 96, imageWidth - 7, imageHeight - 95, 0xFF555555);

        switch (currentTab) {
            case UPGRADE -> renderUpgradeTab(graphics, be);
            case HIRE -> renderHireTab(graphics, be);
            case ZONES -> graphics.drawString(this.font,
                    Component.translatable("gui.modworkers.zones_placeholder"),
                    8, 8, 0x808080, false);
        }

        // Player inventory label
        graphics.drawString(this.font, this.playerInventoryTitle, 8, this.inventoryLabelY, 0x404040, false);
    }

    private void renderUpgradeTab(GuiGraphics graphics, CityHeartBlockEntity be) {
        // Title
        graphics.drawString(this.font,
                Component.translatable("gui.modworkers.city_heart_title"),
                8, 6, 0x404040, false);

        // Level
        graphics.drawString(this.font,
                Component.translatable("gui.modworkers.level", be.getHeartLevel(), CityHeartBlockEntity.MAX_LEVEL),
                8, 18, 0x404040, false);

        if (be.canUpgrade()) {
            // Required materials label
            graphics.drawString(this.font,
                    Component.translatable("gui.modworkers.next_level_requires"),
                    8, 48, 0x404040, false);

            // Show required materials as item icons with counts
            var req = be.getRequiredMaterials();
            int iconX = 8;
            for (ItemStack stack : req.items()) {
                graphics.renderItem(stack, iconX, 58);
                graphics.renderItemDecorations(this.font, stack, iconX, 58);
                iconX += 20;
            }
        } else {
            graphics.drawString(this.font,
                    Component.translatable("gui.modworkers.max_level"),
                    8, 48, 0x206020, false);
        }
    }

    private void renderHireTab(GuiGraphics graphics, CityHeartBlockEntity be) {
        int hired = be.getHiredCount();
        int cost = be.getHiringCostLevels();

        graphics.drawString(this.font,
                Component.translatable("gui.modworkers.hire_info", hired),
                8, 6, 0x404040, false);

        graphics.drawString(this.font,
                Component.translatable("gui.modworkers.hire_cost", cost),
                8, 18, 0x404040, false);

        // Label above the name field
        graphics.drawString(this.font,
                Component.translatable("gui.modworkers.name_label"),
                8, 28, 0x404040, false);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        this.renderTooltip(graphics, mouseX, mouseY);
    }
}
