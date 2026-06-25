package com.cris.modworkers.client;

import com.cris.modworkers.entity.WorkerEntity;
import com.cris.modworkers.menu.WorkerMenu;
import com.cris.modworkers.network.AssignJobPayload;
import com.cris.modworkers.network.SetCropPayload;
import com.cris.modworkers.worker.WorkerJob;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.StemBlock;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

public class WorkerScreen extends AbstractContainerScreen<WorkerMenu> {

    private enum Tab { JOB, INVENTORY, CROP, ANIMAL }
    private Tab currentTab = Tab.INVENTORY;

    private Button tabJob;
    private Button tabInventory;
    private Button tabCrop;
    private Button tabAnimal;

    // Job tab icon buttons
    private Button[] jobButtons;
    private static final WorkerJob[] ALL_JOBS = {
            WorkerJob.NONE, WorkerJob.FISHER, WorkerJob.LOGGER,
            WorkerJob.FORESTER, WorkerJob.FARMER, WorkerJob.MINER, WorkerJob.BREEDER
    };
    private static final ItemStack[] JOB_ICONS = {
            new ItemStack(Items.BARRIER),
            new ItemStack(Items.FISHING_ROD),
            new ItemStack(Items.IRON_AXE),
            new ItemStack(Items.OAK_SAPLING),
            new ItemStack(Items.IRON_HOE),
            new ItemStack(Items.IRON_PICKAXE),
            new ItemStack(Items.COW_SPAWN_EGG)
    };

    // Crop selector grid
    private List<Item> plantableItems;
    private int cropScrollOffset = 0;
    private String selectedCropId = "";
    private static final int CROP_COLS = 8;
    private static final int CROP_ROWS_VISIBLE = 5;
    private static final int CROP_CELL = 18;
    private static final int GRID_X_OFFSET = 8;
    private static final int GRID_Y_OFFSET = 48;

    // Animal selector grid
    private List<EntityType<?>> breedableAnimals;
    private int animalScrollOffset = 0;
    private String selectedAnimalId = "";
    @javax.annotation.Nullable private ItemStack cachedAnimalFood;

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

        // Discover all plantable items dynamically
        plantableItems = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            if (item instanceof BlockItem bi) {
                var block = bi.getBlock();
                if (block instanceof CropBlock || block instanceof StemBlock) {
                    plantableItems.add(item);
                }
            }
        }

        selectedCropId = this.menu.getInitialCropItem();
        selectedAnimalId = this.menu.getInitialAnimalType();
        cachedAnimalFood = findFoodForAnimal(selectedAnimalId);

        // Discover breedable animals dynamically — only those with breeding food
        breedableAnimals = new ArrayList<>();
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            if (SpawnEggItem.byId(type) == null) continue;
            var testEntity = type.create(this.minecraft.level);
            if (testEntity instanceof Animal animal) {
                boolean breedable = false;
                for (Item foodItem : BuiltInRegistries.ITEM) {
                    if (animal.isFood(new ItemStack(foodItem))) {
                        breedable = true;
                        break;
                    }
                }
                if (breedable) breedableAnimals.add(type);
                testEntity.discard();
            } else if (testEntity != null) {
                testEntity.discard();
            }
        }

        // Tab buttons
        WorkerJob currentJob = this.menu.getWorker().getWorkerJob();
        boolean isFarmer = currentJob == WorkerJob.FARMER;
        boolean isBreeder = currentJob == WorkerJob.BREEDER;
        boolean hasExtraTab = isFarmer || isBreeder;
        int tabW = hasExtraTab ? 58 : 88;
        tabJob = Button.builder(Component.translatable("gui.modworkers.tab.job"), b -> switchTab(Tab.JOB))
                .bounds(x, y - 22, tabW, 20).build();
        tabInventory = Button.builder(Component.translatable("gui.modworkers.tab.inventory"), b -> switchTab(Tab.INVENTORY))
                .bounds(x + tabW, y - 22, tabW, 20).build();
        tabCrop = Button.builder(Component.translatable("gui.modworkers.tab.crop"), b -> switchTab(Tab.CROP))
                .bounds(x + tabW * 2, y - 22, tabW, 20).build();
        tabCrop.visible = isFarmer;
        tabAnimal = Button.builder(Component.translatable("gui.modworkers.tab.animal"), b -> switchTab(Tab.ANIMAL))
                .bounds(x + tabW * 2, y - 22, tabW, 20).build();
        tabAnimal.visible = isBreeder;
        addRenderableWidget(tabJob);
        addRenderableWidget(tabInventory);
        addRenderableWidget(tabCrop);
        addRenderableWidget(tabAnimal);

        // Job tab icon buttons
        int btnS = 20;
        int gap = 4;
        int jobCols = 4;
        int totalJobW = btnS * jobCols + gap * (jobCols - 1);
        int jobStartX = x + (imageWidth - totalJobW) / 2;
        int jobStartY = y + 42;

        jobButtons = new Button[ALL_JOBS.length];
        for (int i = 0; i < ALL_JOBS.length; i++) {
            final WorkerJob job = ALL_JOBS[i];
            int col = i % jobCols;
            int row = i / jobCols;
            jobButtons[i] = Button.builder(Component.empty(), b -> assignJob(job))
                    .bounds(jobStartX + col * (btnS + gap), jobStartY + row * (btnS + gap), btnS, btnS).build();
            jobButtons[i].setTooltip(Tooltip.create(Component.translatable("gui.modworkers.job." + job.getId())));
            addRenderableWidget(jobButtons[i]);
        }

        switchTab(Tab.INVENTORY);
    }

    private void switchTab(Tab tab) {
        this.currentTab = tab;
        boolean isJob = tab == Tab.JOB;
        boolean isInv = tab == Tab.INVENTORY;

        for (Button btn : jobButtons) {
            btn.visible = isJob;
        }

        this.menu.setWorkerSlotsActive(isInv);
        this.menu.setPlayerSlotsActive(isInv);
    }

    private void assignJob(WorkerJob job) {
        PacketDistributor.sendToServer(new AssignJobPayload(this.menu.getWorker().getId(), job.ordinal()));
        this.minecraft.player.closeContainer();
    }

    private void selectCrop(String cropId) {
        selectedCropId = cropId;
        PacketDistributor.sendToServer(new SetCropPayload(this.menu.getWorker().getId(), cropId));
    }

    private void selectAnimal(String animalId) {
        selectedAnimalId = animalId;
        cachedAnimalFood = findFoodForAnimal(animalId);
        PacketDistributor.sendToServer(new com.cris.modworkers.network.SetAnimalPayload(this.menu.getWorker().getId(), animalId));
    }

    @javax.annotation.Nullable
    private ItemStack findFoodForAnimal(String animalTypeId) {
        if (animalTypeId.isEmpty()) return null;
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(animalTypeId));
        var entity = type.create(this.minecraft.level);
        if (entity instanceof Animal animal) {
            for (Item item : BuiltInRegistries.ITEM) {
                ItemStack test = new ItemStack(item);
                if (animal.isFood(test)) {
                    entity.discard();
                    return test;
                }
            }
            entity.discard();
        } else if (entity != null) {
            entity.discard();
        }
        return null;
    }

    // --- Grid interaction ---

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (currentTab == Tab.ANIMAL && button == 0) {
            int gridX = this.leftPos + GRID_X_OFFSET;
            int gridY = this.topPos + GRID_Y_OFFSET;
            for (int i = 0; i < CROP_ROWS_VISIBLE * CROP_COLS; i++) {
                int index = animalScrollOffset * CROP_COLS + i;
                if (index >= breedableAnimals.size()) break;

                int col = i % CROP_COLS;
                int row = i / CROP_COLS;
                int cellX = gridX + col * CROP_CELL;
                int cellY = gridY + row * CROP_CELL;

                if (mouseX >= cellX && mouseX < cellX + 16 && mouseY >= cellY && mouseY < cellY + 16) {
                    EntityType<?> type = breedableAnimals.get(index);
                    String typeId = BuiltInRegistries.ENTITY_TYPE.getKey(type).toString();
                    selectAnimal(typeId);
                    return true;
                }
            }
        }
        if (currentTab == Tab.CROP && button == 0) {
            int gridX = this.leftPos + GRID_X_OFFSET;
            int gridY = this.topPos + GRID_Y_OFFSET;
            for (int i = 0; i < CROP_ROWS_VISIBLE * CROP_COLS; i++) {
                int index = cropScrollOffset * CROP_COLS + i;
                if (index >= plantableItems.size()) break;

                int col = i % CROP_COLS;
                int row = i / CROP_COLS;
                int cellX = gridX + col * CROP_CELL;
                int cellY = gridY + row * CROP_CELL;

                if (mouseX >= cellX && mouseX < cellX + 16 && mouseY >= cellY && mouseY < cellY + 16) {
                    Item item = plantableItems.get(index);
                    String itemId = BuiltInRegistries.ITEM.getKey(item).toString();
                    selectCrop(itemId);
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (currentTab == Tab.ANIMAL) {
            int totalRows = (breedableAnimals.size() + CROP_COLS - 1) / CROP_COLS;
            int maxScroll = Math.max(0, totalRows - CROP_ROWS_VISIBLE);
            if (scrollY > 0) {
                animalScrollOffset = Math.max(0, animalScrollOffset - 1);
            } else if (scrollY < 0) {
                animalScrollOffset = Math.min(maxScroll, animalScrollOffset + 1);
            }
            return true;
        }
        if (currentTab == Tab.CROP) {
            int totalRows = (plantableItems.size() + CROP_COLS - 1) / CROP_COLS;
            int maxScroll = Math.max(0, totalRows - CROP_ROWS_VISIBLE);
            if (scrollY > 0) {
                cropScrollOffset = Math.max(0, cropScrollOffset - 1);
            } else if (scrollY < 0) {
                cropScrollOffset = Math.min(maxScroll, cropScrollOffset + 1);
            }
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    // --- Rendering ---

    @Override
    protected void containerTick() {
        super.containerTick();
        if (currentTab == Tab.JOB) {
            WorkerJob job = WorkerJob.fromOrdinal(this.menu.getWorkerJob());
            for (int i = 0; i < ALL_JOBS.length; i++) {
                jobButtons[i].active = ALL_JOBS[i] != job;
            }
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = this.leftPos;
        int y = this.topPos;

        // Panel background
        ModTheme.drawPanel(graphics, x, y, imageWidth, imageHeight);

        if (currentTab == Tab.INVENTORY) {
            // Tool slot (slot 0) with gold border
            Slot toolSlot = this.menu.getSlot(0);
            if (toolSlot.isActive()) {
                int tsx = x + toolSlot.x - 2;
                int tsy = y + toolSlot.y - 2;
                graphics.fill(tsx, tsy, tsx + 20, tsy + 20, ModTheme.SLOT_GOLD);
                ModTheme.drawSlotBg(graphics, x + toolSlot.x - 1, y + toolSlot.y - 1);
            }

            // Slot 1 (seed/spare) with colored border
            Slot slot1 = this.menu.getSlot(1);
            if (slot1.isActive()) {
                WorkerJob wj = WorkerJob.fromOrdinal(this.menu.getWorkerJob());
                int borderColor = wj == WorkerJob.FARMER ? ModTheme.SLOT_GREEN : ModTheme.SLOT_BLUE;
                int s1x = x + slot1.x - 2;
                int s1y = y + slot1.y - 2;
                graphics.fill(s1x, s1y, s1x + 20, s1y + 20, borderColor);
                ModTheme.drawSlotBg(graphics, x + slot1.x - 1, y + slot1.y - 1);
            }

            // Regular inventory slots (2-9)
            for (int i = 2; i < WorkerEntity.INVENTORY_SIZE; i++) {
                Slot slot = this.menu.getSlot(i);
                if (slot.isActive()) {
                    ModTheme.drawSlotBg(graphics, x + slot.x - 1, y + slot.y - 1);
                }
            }

            // Empty slot "?" hint
            if (!toolSlot.hasItem()) {
                graphics.drawString(this.font, "?", x + toolSlot.x + 5, y + toolSlot.y + 4, 0x50000000, false);
            }
            Slot secSlot = this.menu.getSlot(1);
            if (!secSlot.hasItem()) {
                graphics.drawString(this.font, "?", x + secSlot.x + 5, y + secSlot.y + 4, 0x50000000, false);
            }

            // Vertical separator between tool/seed and inventory
            ModTheme.drawSeparatorV(graphics, x + 29, y + 30, y + 70);
        }

        if (currentTab == Tab.CROP) {
            renderCropGrid(graphics, x, y, mouseX, mouseY);
        }
        if (currentTab == Tab.ANIMAL) {
            renderAnimalGrid(graphics, x, y, mouseX, mouseY);
        }

        // Player inventory slot backgrounds (only in inventory tab)
        if (currentTab == Tab.INVENTORY) {
            int invStart = WorkerEntity.INVENTORY_SIZE;
            for (int i = invStart; i < this.menu.slots.size(); i++) {
                Slot slot = this.menu.getSlot(i);
                if (slot.isActive()) {
                    ModTheme.drawSlotBg(graphics, x + slot.x - 1, y + slot.y - 1);
                }
            }
        }

        // Separator
        if (currentTab == Tab.INVENTORY) {
            ModTheme.drawSeparatorH(graphics, x + 7, x + imageWidth - 7, y + 69);
        }
    }

    private void renderCropGrid(GuiGraphics graphics, int x, int y, int mouseX, int mouseY) {
        int gridX = x + GRID_X_OFFSET;
        int gridY = y + GRID_Y_OFFSET;

        for (int i = 0; i < CROP_ROWS_VISIBLE * CROP_COLS; i++) {
            int index = cropScrollOffset * CROP_COLS + i;
            if (index >= plantableItems.size()) break;

            int col = i % CROP_COLS;
            int row = i / CROP_COLS;
            int cellX = gridX + col * CROP_CELL;
            int cellY = gridY + row * CROP_CELL;

            Item item = plantableItems.get(index);
            String itemId = BuiltInRegistries.ITEM.getKey(item).toString();

            // Gold border if selected
            if (itemId.equals(selectedCropId)) {
                graphics.fill(cellX - 2, cellY - 2, cellX + 18, cellY + 18, ModTheme.SLOT_GOLD);
            }

            // Hover highlight
            if (mouseX >= cellX && mouseX < cellX + 16 && mouseY >= cellY && mouseY < cellY + 16) {
                graphics.fill(cellX - 1, cellY - 1, cellX + 17, cellY + 17, 0x60FFFFFF);
            }

            // Slot background + item icon
            ModTheme.drawSlotBg(graphics, cellX - 1, cellY - 1);
            graphics.renderItem(new ItemStack(item), cellX, cellY);
        }

        // Scroll indicator
        int totalRows = (plantableItems.size() + CROP_COLS - 1) / CROP_COLS;
        if (totalRows > CROP_ROWS_VISIBLE) {
            int barX = gridX + CROP_COLS * CROP_CELL + 3;
            int barH = CROP_ROWS_VISIBLE * CROP_CELL;
            graphics.fill(barX, gridY, barX + 3, gridY + barH, 0x40000000);
            int thumbH = Math.max(6, barH * CROP_ROWS_VISIBLE / totalRows);
            int maxScroll = totalRows - CROP_ROWS_VISIBLE;
            int thumbY = gridY + (barH - thumbH) * cropScrollOffset / Math.max(1, maxScroll);
            graphics.fill(barX, thumbY, barX + 3, thumbY + thumbH, 0xC0AAAAAA);
        }
    }

    private void renderAnimalGrid(GuiGraphics graphics, int x, int y, int mouseX, int mouseY) {
        int gridX = x + GRID_X_OFFSET;
        int gridY = y + GRID_Y_OFFSET;

        for (int i = 0; i < CROP_ROWS_VISIBLE * CROP_COLS; i++) {
            int index = animalScrollOffset * CROP_COLS + i;
            if (index >= breedableAnimals.size()) break;

            int col = i % CROP_COLS;
            int row = i / CROP_COLS;
            int cellX = gridX + col * CROP_CELL;
            int cellY = gridY + row * CROP_CELL;

            EntityType<?> type = breedableAnimals.get(index);
            String typeId = BuiltInRegistries.ENTITY_TYPE.getKey(type).toString();
            SpawnEggItem egg = SpawnEggItem.byId(type);

            boolean isSelected = typeId.equals(selectedAnimalId);

            // Thick gold border + green fill for selected
            if (isSelected) {
                graphics.fill(cellX - 3, cellY - 3, cellX + 19, cellY + 19, ModTheme.SLOT_GOLD);
                graphics.fill(cellX - 1, cellY - 1, cellX + 17, cellY + 17, 0x4000FF00);
            }

            if (mouseX >= cellX && mouseX < cellX + 16 && mouseY >= cellY && mouseY < cellY + 16) {
                graphics.fill(cellX - 1, cellY - 1, cellX + 17, cellY + 17, 0x60FFFFFF);
            }

            ModTheme.drawSlotBg(graphics, cellX - 1, cellY - 1);
            if (egg != null) {
                graphics.renderItem(new ItemStack(egg), cellX, cellY);
            }

            // Checkmark overlay for selected
            if (isSelected) {
                graphics.drawString(this.font, "✔", cellX + 9, cellY + 8, 0xFF00FF00, true);
            }
        }

        int totalRows = (breedableAnimals.size() + CROP_COLS - 1) / CROP_COLS;
        if (totalRows > CROP_ROWS_VISIBLE) {
            int barX = gridX + CROP_COLS * CROP_CELL + 3;
            int barH = CROP_ROWS_VISIBLE * CROP_CELL;
            graphics.fill(barX, gridY, barX + 3, gridY + barH, 0x40000000);
            int thumbH = Math.max(6, barH * CROP_ROWS_VISIBLE / totalRows);
            int maxScroll = totalRows - CROP_ROWS_VISIBLE;
            int thumbY = gridY + (barH - thumbH) * animalScrollOffset / Math.max(1, maxScroll);
            graphics.fill(barX, thumbY, barX + 3, thumbY + thumbH, 0xC0AAAAAA);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        WorkerEntity worker = this.menu.getWorker();
        Component name = worker.getCustomName() != null ? worker.getCustomName() : Component.literal("???");
        WorkerJob job = WorkerJob.fromOrdinal(this.menu.getWorkerJob());
        Component jobName = Component.translatable("gui.modworkers.job." + job.getId());

        // Worker name + job
        graphics.drawString(this.font, name, 8, 6, ModTheme.TEXT_DARK, false);
        graphics.drawString(this.font,
                Component.translatable("gui.modworkers.current_job", jobName),
                8, 16, ModTheme.TEXT_MID, false);

        if (currentTab == Tab.JOB) {
            // Storage status icon
            boolean hasOutput = this.menu.hasOutputStorage();
            int dotColor = hasOutput ? ModTheme.TEXT_GREEN : ModTheme.TEXT_RED;
            graphics.fill(8, 30, 14, 36, dotColor);
            Component storageStatus = hasOutput
                    ? Component.translatable("gui.modworkers.storage_assigned")
                    : Component.translatable("gui.modworkers.storage_not_assigned");
            graphics.drawString(this.font, storageStatus, 17, 30, ModTheme.TEXT_MID, false);
        } else if (currentTab == Tab.CROP) {
            graphics.drawString(this.font,
                    Component.translatable("gui.modworkers.select_crop"),
                    8, 38, ModTheme.TEXT_DARK, false);
        } else if (currentTab == Tab.ANIMAL) {
            graphics.drawString(this.font,
                    Component.translatable("gui.modworkers.select_animal"),
                    8, 38, ModTheme.TEXT_DARK, false);
        }

        // Player inventory label (only in inventory tab)
        if (currentTab == Tab.INVENTORY) {
            graphics.drawString(this.font, this.playerInventoryTitle, 8, this.inventoryLabelY, ModTheme.TEXT_DARK, false);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        this.renderTooltip(graphics, mouseX, mouseY);

        // Render job button icons
        if (currentTab == Tab.JOB) {
            WorkerJob currentJob = WorkerJob.fromOrdinal(this.menu.getWorkerJob());
            for (int i = 0; i < jobButtons.length; i++) {
                Button btn = jobButtons[i];
                if (btn.visible) {
                    graphics.renderItem(JOB_ICONS[i], btn.getX() + 2, btn.getY() + 2);
                    if (ALL_JOBS[i] == currentJob) {
                        int bx = btn.getX(), by = btn.getY(), bw = btn.getWidth(), bh = btn.getHeight();
                        graphics.fill(bx - 1, by - 1, bx + bw + 1, by, 0xFFFFFFFF);
                        graphics.fill(bx - 1, by + bh, bx + bw + 1, by + bh + 1, 0xFFFFFFFF);
                        graphics.fill(bx - 1, by, bx, by + bh, 0xFFFFFFFF);
                        graphics.fill(bx + bw, by, bx + bw + 1, by + bh, 0xFFFFFFFF);
                    }
                }
            }
        }

        // Crop grid tooltip
        if (currentTab == Tab.CROP) {
            int gridX = this.leftPos + GRID_X_OFFSET;
            int gridY = this.topPos + GRID_Y_OFFSET;
            for (int i = 0; i < CROP_ROWS_VISIBLE * CROP_COLS; i++) {
                int index = cropScrollOffset * CROP_COLS + i;
                if (index >= plantableItems.size()) break;

                int col = i % CROP_COLS;
                int row = i / CROP_COLS;
                int cellX = gridX + col * CROP_CELL;
                int cellY = gridY + row * CROP_CELL;

                if (mouseX >= cellX && mouseX < cellX + 16 && mouseY >= cellY && mouseY < cellY + 16) {
                    graphics.renderTooltip(this.font, new ItemStack(plantableItems.get(index)), mouseX, mouseY);
                    break;
                }
            }
        }

        // Animal grid tooltip
        if (currentTab == Tab.ANIMAL) {
            int gridX = this.leftPos + GRID_X_OFFSET;
            int gridY = this.topPos + GRID_Y_OFFSET;
            for (int i = 0; i < CROP_ROWS_VISIBLE * CROP_COLS; i++) {
                int index = animalScrollOffset * CROP_COLS + i;
                if (index >= breedableAnimals.size()) break;

                int col = i % CROP_COLS;
                int row = i / CROP_COLS;
                int cellX = gridX + col * CROP_CELL;
                int cellY = gridY + row * CROP_CELL;

                if (mouseX >= cellX && mouseX < cellX + 16 && mouseY >= cellY && mouseY < cellY + 16) {
                    EntityType<?> type = breedableAnimals.get(index);
                    graphics.renderTooltip(this.font, type.getDescription(), mouseX, mouseY);
                    break;
                }
            }
        }

        // Custom tooltips for special slots when empty
        if (currentTab == Tab.INVENTORY) {
            WorkerJob wj = WorkerJob.fromOrdinal(this.menu.getWorkerJob());

            Component toolTip = switch (wj) {
                case LOGGER -> Component.translatable("gui.modworkers.slot.axe");
                case FARMER -> Component.translatable("gui.modworkers.slot.hoe");
                case FISHER -> Component.translatable("gui.modworkers.slot.fishing_rod");
                case MINER -> Component.translatable("gui.modworkers.slot.pickaxe");
                case BREEDER -> Component.translatable("gui.modworkers.slot.sword");
                case FORESTER -> Component.translatable("gui.modworkers.slot.saplings");
                default -> Component.translatable("gui.modworkers.tool_slot_tooltip");
            };
            renderSlotTooltip(graphics, mouseX, mouseY, 0, toolTip);

            Component secTip;
            if (wj == WorkerJob.BREEDER && cachedAnimalFood != null) {
                secTip = Component.translatable("gui.modworkers.slot.place_item",
                        cachedAnimalFood.getHoverName());
            } else if (wj == WorkerJob.FARMER && !selectedCropId.isEmpty()) {
                Item cropItem = BuiltInRegistries.ITEM.get(ResourceLocation.parse(selectedCropId));
                secTip = Component.translatable("gui.modworkers.slot.place_item",
                        new ItemStack(cropItem).getHoverName());
            } else {
                secTip = switch (wj) {
                    case FARMER -> Component.translatable("gui.modworkers.slot.seeds");
                    case MINER -> Component.translatable("gui.modworkers.slot.shovel_or_blocks");
                    case BREEDER -> Component.translatable("gui.modworkers.slot.animal_food");
                    case FORESTER -> Component.translatable("gui.modworkers.slot.saplings");
                    default -> Component.translatable("gui.modworkers.spare_slot_tooltip");
                };
            }
            renderSlotTooltip(graphics, mouseX, mouseY, 1, secTip);
        }
    }

    private void renderSlotTooltip(GuiGraphics graphics, int mouseX, int mouseY, int slotIndex, Component tooltip) {
        Slot slot = this.menu.getSlot(slotIndex);
        if (!slot.isActive() || slot.hasItem()) return;
        int sx = this.leftPos + slot.x;
        int sy = this.topPos + slot.y;
        if (mouseX >= sx && mouseX < sx + 16 && mouseY >= sy && mouseY < sy + 16) {
            graphics.renderTooltip(this.font, tooltip, mouseX, mouseY);
        }
    }
}
