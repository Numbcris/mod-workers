package com.cris.modworkers.client;

import com.cris.modworkers.blockentity.CityHeartBlockEntity;
import com.cris.modworkers.menu.CityHeartMenu;
import com.cris.modworkers.network.HireWorkerPayload;
import com.cris.modworkers.worker.WorkerJob;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import com.cris.modworkers.client.RangeRenderer;

public class CityHeartScreen extends AbstractContainerScreen<CityHeartMenu> {

    private enum Tab { UPGRADE, HIRE, ZONES }
    private Tab currentTab = Tab.UPGRADE;

    private Button upgradeButton;
    private EditBox nameField;
    private Button hireButton;
    private Button tabUpgrade;
    private Button tabHire;
    private Button tabZones;

    private Component statusMessage = Component.empty();
    private int statusTimer = 0;
    private boolean statusIsError = false;

    public CityHeartScreen(CityHeartMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 190;
        this.inventoryLabelY = 96;
        this.titleLabelY = -100;
    }

    @Override
    protected void init() {
        super.init();

        int x = this.leftPos;
        int y = this.topPos;

        // --- Tab buttons ---
        tabUpgrade = Button.builder(Component.translatable("gui.modworkers.tab.upgrade"), b -> switchTab(Tab.UPGRADE))
                .bounds(x, y - 22, 58, 20).build();
        tabUpgrade.setTooltip(Tooltip.create(Component.translatable("gui.modworkers.tab.upgrade.tooltip")));

        tabHire = Button.builder(Component.translatable("gui.modworkers.tab.hire"), b -> switchTab(Tab.HIRE))
                .bounds(x + 59, y - 22, 58, 20).build();
        tabHire.setTooltip(Tooltip.create(Component.translatable("gui.modworkers.tab.hire.tooltip")));

        tabZones = Button.builder(Component.translatable("gui.modworkers.tab.zones"), b -> {})
                .bounds(x + 118, y - 22, 58, 20).build();
        tabZones.active = false;
        tabZones.setTooltip(Tooltip.create(Component.translatable("gui.modworkers.tab.zones.tooltip")));

        addRenderableWidget(tabUpgrade);
        addRenderableWidget(tabHire);
        addRenderableWidget(tabZones);

        // --- Upgrade tab: Confirm button to the right of deposit slots ---
        upgradeButton = Button.builder(Component.translatable("gui.modworkers.upgrade"), b -> {
            this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, CityHeartMenu.BTN_UPGRADE);
        }).bounds(x + 88, y + 48, 80, 20).build();
        upgradeButton.setTooltip(Tooltip.create(Component.translatable("gui.modworkers.upgrade.tooltip")));
        addRenderableWidget(upgradeButton);

        // Show Range toggle
        Button rangeButton = Button.builder(
                Component.translatable(RangeRenderer.isActive() ? "gui.modworkers.hide_range" : "gui.modworkers.show_range"),
                b -> {
                    CityHeartBlockEntity be = this.menu.getBlockEntity();
                    RangeRenderer.toggle(be.getBlockPos(), be.getChunkRadius());
                    b.setMessage(Component.translatable(
                            RangeRenderer.isActive() ? "gui.modworkers.hide_range" : "gui.modworkers.show_range"));
                }
        ).bounds(x + 88, y + 70, 80, 20).build();
        rangeButton.setTooltip(Tooltip.create(Component.translatable("gui.modworkers.range.tooltip")));
        addRenderableWidget(rangeButton);

        // --- Hire tab ---
        nameField = new EditBox(this.font, x + 8, y + 44, 158, 16,
                Component.translatable("gui.modworkers.name_field"));
        nameField.setMaxLength(32);
        nameField.setHint(Component.translatable("gui.modworkers.name_hint"));
        nameField.setVisible(false);
        addRenderableWidget(nameField);

        hireButton = Button.builder(Component.translatable("gui.modworkers.hire"), b -> {
            String name = nameField.getValue().trim();
            if (name.isEmpty()) {
                setStatus(Component.translatable("gui.modworkers.error.no_name"), true);
                return;
            }
            PacketDistributor.sendToServer(new HireWorkerPayload(
                    this.menu.getBlockEntity().getBlockPos(),
                    name,
                    WorkerJob.NONE.ordinal()
            ));
            setStatus(Component.translatable("gui.modworkers.hired_success", name), false);
            nameField.setValue("");
        }).bounds(x + 40, y + 66, 96, 20).build();
        hireButton.visible = false;
        hireButton.setTooltip(Tooltip.create(Component.translatable("gui.modworkers.hire.tooltip")));
        addRenderableWidget(hireButton);

        switchTab(Tab.UPGRADE);
    }

    private void setStatus(Component message, boolean isError) {
        this.statusMessage = message;
        this.statusIsError = isError;
        this.statusTimer = 60;
    }

    private void switchTab(Tab tab) {
        this.currentTab = tab;

        boolean isUpgrade = tab == Tab.UPGRADE;
        boolean isHire = tab == Tab.HIRE;

        upgradeButton.visible = isUpgrade;
        upgradeButton.active = isUpgrade && this.menu.hasRequiredMaterials();

        nameField.setVisible(isHire);
        nameField.setFocused(isHire);
        hireButton.visible = isHire;

        this.menu.setDepositSlotsActive(isUpgrade);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (nameField != null && nameField.isVisible() && nameField.isFocused()) {
            if (keyCode == 256) {
                this.minecraft.player.closeContainer();
                return true;
            }
            return nameField.keyPressed(keyCode, scanCode, modifiers) || nameField.canConsumeInput();
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (statusTimer > 0) statusTimer--;
        if (currentTab == Tab.UPGRADE) {
            upgradeButton.active = this.menu.hasRequiredMaterials();
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = this.leftPos;
        int y = this.topPos;

        drawPanel(graphics, x, y, imageWidth, imageHeight);

        // Deposit slot backgrounds (only on upgrade tab)
        if (currentTab == Tab.UPGRADE) {
            for (int i = 0; i < CityHeartBlockEntity.DEPOSIT_SLOTS; i++) {
                Slot slot = this.menu.getSlot(i);
                if (slot.isActive()) {
                    drawSlotBg(graphics, x + slot.x - 1, y + slot.y - 1);
                }
            }
        }

        // Player inventory slot backgrounds
        int invStart = CityHeartBlockEntity.DEPOSIT_SLOTS;
        for (int i = invStart; i < this.menu.slots.size(); i++) {
            Slot slot = this.menu.getSlot(i);
            drawSlotBg(graphics, x + slot.x - 1, y + slot.y - 1);
        }

        // Separator line above player inventory
        graphics.fill(x + 7, y + 93, x + imageWidth - 7, y + 94, 0xFF555555);
        graphics.fill(x + 7, y + 94, x + imageWidth - 7, y + 95, 0xFFFFFFFF);
    }

    private void drawPanel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xFFC6C6C6);
        g.fill(x, y, x + w - 1, y + 1, 0xFFFFFFFF);
        g.fill(x, y, x + 1, y + h - 1, 0xFFFFFFFF);
        g.fill(x + 1, y + h - 1, x + w, y + h, 0xFF555555);
        g.fill(x + w - 1, y + 1, x + w, y + h, 0xFF555555);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, 0xFFDBDBDB);
        g.fill(x + 1, y + 1, x + 2, y + h - 1, 0xFFDBDBDB);
        g.fill(x + 2, y + h - 2, x + w - 1, y + h - 1, 0xFF8B8B8B);
        g.fill(x + w - 2, y + 2, x + w - 1, y + h - 1, 0xFF8B8B8B);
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
        switch (currentTab) {
            case UPGRADE -> renderUpgradeTab(graphics);
            case HIRE -> renderHireTab(graphics);
            case ZONES -> {
                graphics.drawString(this.font,
                        Component.translatable("gui.modworkers.zones_placeholder"),
                        8, 8, 0x808080, false);
                graphics.drawString(this.font,
                        Component.translatable("gui.modworkers.zones_desc"),
                        8, 22, 0x808080, false);
            }
        }

        // Player inventory label
        graphics.drawString(this.font, this.playerInventoryTitle, 8, this.inventoryLabelY, 0x404040, false);

        // Status message (centered above inventory)
        if (statusTimer > 0 && !statusMessage.getString().isEmpty()) {
            int color = statusIsError ? 0xFF5555 : 0x55FF55;
            int textWidth = this.font.width(statusMessage);
            graphics.drawString(this.font, statusMessage,
                    (imageWidth - textWidth) / 2, 84, color, false);
        }
    }

    private void renderUpgradeTab(GuiGraphics graphics) {
        int level = this.menu.getHeartLevel();

        // Row 1: Title
        graphics.drawString(this.font,
                Component.translatable("gui.modworkers.city_heart_title"),
                8, 6, 0x404040, false);

        // Row 2: Level
        graphics.drawString(this.font,
                Component.translatable("gui.modworkers.level", level, CityHeartBlockEntity.MAX_LEVEL),
                8, 18, 0x404040, false);

        // Row 3: Required materials (icons inline)
        if (this.menu.canUpgrade()) {
            graphics.drawString(this.font,
                    Component.translatable("gui.modworkers.next_level_requires"),
                    8, 30, 0x404040, false);

            var req = this.menu.getBlockEntity().getRequiredMaterials();
            int iconX = 8;
            // Material icons right of "Next level requires:" are too long — put them to the right
            iconX = this.font.width(Component.translatable("gui.modworkers.next_level_requires")) + 12;
            for (ItemStack stack : req.items()) {
                graphics.renderItem(stack, iconX, 26);
                graphics.renderItemDecorations(this.font, stack, iconX, 26);
                iconX += 20;
            }

        } else {
            graphics.drawString(this.font,
                    Component.translatable("gui.modworkers.max_level"),
                    8, 30, 0x206020, false);
        }
    }

    private void renderHireTab(GuiGraphics graphics) {
        int hired = this.menu.getHiredCount();
        int cost = this.menu.getHiringCostLevels();

        graphics.drawString(this.font,
                Component.translatable("gui.modworkers.hire_info", hired),
                8, 6, 0x404040, false);

        boolean isCreative = this.minecraft.player.getAbilities().instabuild;
        if (isCreative) {
            graphics.drawString(this.font,
                    Component.translatable("gui.modworkers.hire_cost_creative"),
                    8, 18, 0x206020, false);
        } else {
            int costColor = this.minecraft.player.experienceLevel >= cost ? 0x404040 : 0xAA0000;
            graphics.drawString(this.font,
                    Component.translatable("gui.modworkers.hire_cost", cost),
                    8, 18, costColor, false);
        }

        graphics.drawString(this.font,
                Component.translatable("gui.modworkers.name_label"),
                8, 35, 0x404040, false);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        this.renderTooltip(graphics, mouseX, mouseY);
    }
}
