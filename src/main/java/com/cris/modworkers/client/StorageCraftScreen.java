package com.cris.modworkers.client;

import com.cris.modworkers.menu.StorageCraftMenu;
import com.cris.modworkers.network.SyncStorageItemsPayload;
import com.cris.modworkers.network.StoreToStoragePayload;
import com.cris.modworkers.network.TakeFromStoragePayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

public class StorageCraftScreen extends AbstractContainerScreen<StorageCraftMenu> {

    private enum SortMode {
        COUNT_DESC, NAME_ASC, NAME_DESC, COUNT_ASC;
        public SortMode next() { SortMode[] v = values(); return v[(ordinal() + 1) % v.length]; }
        public String label() { return switch (this) {
            case COUNT_DESC -> "#v"; case COUNT_ASC  -> "#^";
            case NAME_ASC   -> "Az"; case NAME_DESC  -> "Za";
        }; }
        public String tooltipKey() { return "tooltip.modworkers.sort_" + name().toLowerCase(); }
    }

    // All items from server; displayItems = filtered+sorted view
    private final List<SyncStorageItemsPayload.StorageItemEntry> storageItems = new ArrayList<>();
    private List<SyncStorageItemsPayload.StorageItemEntry> displayItems = new ArrayList<>();

    private EditBox searchBox;
    private SortMode sortMode = SortMode.COUNT_DESC;
    private int scrollOffset = 0;

    // Drag state
    private boolean mouseDownOnStorage = false;
    private ItemStack pendingDragItem   = ItemStack.EMPTY;
    private int       pendingDragItemIdx = -1;
    private boolean   isDragging        = false;

    private Component pendingTooltip = null;

    // Storage grid layout (relative to panel top-left)
    private static final int LIST_X      = 6;
    private static final int SEARCH_Y    = 16;  // search box top
    private static final int SORT_BTN_W  = 22;
    private static final int LIST_Y      = 30;  // grid top
    private static final int GRID_COLS   = 9;
    private static final int CELL        = 18;
    private static final int DIV_X       = LIST_X + GRID_COLS * CELL + 4; // 172

    // --- JEI helpers ---
    public int getCraftSlotX(int idx) {
        return leftPos + StorageCraftMenu.CRAFT_X + (idx % 3) * StorageCraftMenu.SLOT_SZ;
    }
    public int getCraftSlotY(int idx) {
        return topPos + StorageCraftMenu.CRAFT_Y + (idx / 3) * StorageCraftMenu.SLOT_SZ;
    }
    public int getSlotSize() { return StorageCraftMenu.SLOT_SZ; }
    public void setGhostSlot(int idx, ItemStack stack) {
        if (idx >= 0 && idx < 9) menu.craftSlots.setItem(idx, stack.copyWithCount(1));
    }

    // Called by SyncStorageItemsPayload.handleClient()
    public void setStorageItems(List<SyncStorageItemsPayload.StorageItemEntry> items) {
        storageItems.clear();
        storageItems.addAll(items);
        refreshDisplayList();
    }

    private void refreshDisplayList() {
        String filter = searchBox != null ? searchBox.getValue().toLowerCase() : "";
        Comparator<SyncStorageItemsPayload.StorageItemEntry> cmp = switch (sortMode) {
            case COUNT_DESC -> (a, b) -> b.totalCount() - a.totalCount();
            case COUNT_ASC  -> (a, b) -> a.totalCount() - b.totalCount();
            case NAME_ASC   -> Comparator.comparing(e -> e.stack().getHoverName().getString());
            case NAME_DESC  -> Comparator.<SyncStorageItemsPayload.StorageItemEntry, String>
                    comparing(e -> e.stack().getHoverName().getString()).reversed();
        };
        displayItems = storageItems.stream()
                .filter(e -> filter.isEmpty()
                        || e.stack().getHoverName().getString().toLowerCase().contains(filter))
                .sorted(cmp)
                .collect(Collectors.toList());
    }

    public StorageCraftScreen(StorageCraftMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        imageWidth  = StorageCraftMenu.PANEL_W;
        imageHeight = StorageCraftMenu.PANEL_H;
        titleLabelX = 8;
        titleLabelY = 6;
        inventoryLabelY = StorageCraftMenu.INV_Y - 10;
        inventoryLabelX = StorageCraftMenu.INV_X;
    }

    @Override
    protected void init() {
        super.init();
        int boxW = GRID_COLS * CELL - SORT_BTN_W - 2; // 140
        searchBox = new EditBox(font,
                leftPos + LIST_X, topPos + SEARCH_Y,
                boxW, 10,
                Component.translatable("gui.modworkers.search"));
        searchBox.setMaxLength(50);
        searchBox.setBordered(true);
        searchBox.setTextColor(ModTheme.TEXT_DARK);
        searchBox.setHint(Component.translatable("gui.modworkers.search_hint"));
        searchBox.setResponder(text -> { scrollOffset = 0; refreshDisplayList(); });
        addWidget(searchBox);  // addWidget (not addRenderableWidget) — we render it manually after the panel
        refreshDisplayList();
    }

    // -------------------------------------------------------------------------
    // Rendering
    // -------------------------------------------------------------------------

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mx, int my) {
        ModTheme.drawPanel(g, leftPos, topPos, imageWidth, imageHeight);

        // Vertical divider between storage area and craft area
        ModTheme.drawSeparatorV(g, leftPos + DIV_X, topPos + 14, topPos + imageHeight - 60);

        // 3x3 crafting slot backgrounds
        for (int i = 0; i < 9; i++) {
            var slot = menu.slots.get(i);
            ModTheme.drawSlotBg(g, leftPos + slot.x, topPos + slot.y);
        }

        // Result slot (golden border when recipe ready)
        var rs = menu.slots.get(StorageCraftMenu.SLOT_RESULT);
        boolean hasResult = !rs.getItem().isEmpty();
        int rx = leftPos + rs.x - 1;
        int ry = topPos  + rs.y - 1;
        g.fill(rx, ry, rx + 20, ry + 20, hasResult ? ModTheme.SLOT_GOLD : ModTheme.SLOT_BORDER_D);
        g.fill(rx + 1, ry + 1, rx + 19, ry + 19, ModTheme.SLOT_BG);

        // Arrow craft → result
        int ax = leftPos + StorageCraftMenu.CRAFT_X + 3 * StorageCraftMenu.SLOT_SZ + 3;
        int ay = topPos  + StorageCraftMenu.CRAFT_Y + StorageCraftMenu.SLOT_SZ + 4;
        g.drawString(font, "->", ax, ay, ModTheme.TEXT_MID, false);

        // Player inventory + hotbar slot backgrounds
        for (int i = StorageCraftMenu.SLOT_INV_START; i < StorageCraftMenu.SLOT_HOTBAR_START + 9; i++) {
            var slot = menu.slots.get(i);
            ModTheme.drawSlotBg(g, leftPos + slot.x, topPos + slot.y);
        }

        // Sort button (to the right of search box)
        int sortX = leftPos + LIST_X + GRID_COLS * CELL - SORT_BTN_W;
        int sortY = topPos + SEARCH_Y;
        boolean sortHov = mx >= sortX && mx < sortX + SORT_BTN_W && my >= sortY && my < sortY + 10;
        g.fill(sortX, sortY, sortX + SORT_BTN_W, sortY + 10,
                sortHov ? ModTheme.SIDEBAR_HOVER : ModTheme.SIDEBAR_BG);
        ModTheme.drawBorder(g, sortX, sortY, SORT_BTN_W, 10, ModTheme.BORDER_DARK);
        String sortLabel = sortMode.label();
        g.drawString(font, sortLabel,
                sortX + (SORT_BTN_W - font.width(sortLabel)) / 2,
                sortY + 1, ModTheme.TEXT_WHITE, false);
        if (sortHov) {
            pendingTooltip = Component.translatable(sortMode.tooltipKey());
        }

        renderStorageGrid(g, mx, my);
    }

    private void renderStorageGrid(GuiGraphics g, int mx, int my) {
        int rows = visibleRows();

        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < GRID_COLS; col++) {
                int cx = leftPos + LIST_X + col * CELL;
                int cy = topPos  + LIST_Y + row * CELL;

                // Always draw slot background (makes empty slots visible)
                ModTheme.drawSlotBg(g, cx, cy);

                int idx = (row + scrollOffset) * GRID_COLS + col;
                if (idx >= displayItems.size()) continue;

                var entry = displayItems.get(idx);

                boolean hovered = !isDragging
                        && mx >= cx && mx < cx + CELL
                        && my >= cy && my < cy + CELL;
                if (hovered) {
                    g.fill(cx + 1, cy + 1, cx + CELL - 1, cy + CELL - 1, 0x60FFFFFF);
                    pendingTooltip = Component.literal(
                            entry.stack().getHoverName().getString() + " x" + entry.totalCount());
                }

                g.renderItem(entry.stack(), cx + 1, cy + 1);

                // Count label
                String cnt = formatCount(entry.totalCount());
                g.pose().pushPose();
                g.pose().translate(0, 0, 200);
                g.drawString(font, cnt, cx + CELL - font.width(cnt) - 1, cy + CELL - 8,
                        0xFFFFFFFF, true);
                g.pose().popPose();
            }
        }

        // Scrollbar
        int totalRows = totalRows();
        int vis = visibleRows();
        if (totalRows > vis) {
            int barH   = vis * CELL;
            int thumbH = Math.max(10, barH * vis / totalRows);
            int maxOff = Math.max(1, totalRows - vis);
            int thumbY = topPos + LIST_Y + (int)((long)(barH - thumbH) * scrollOffset / maxOff);
            int barX   = leftPos + LIST_X + GRID_COLS * CELL + 1;
            g.fill(barX, topPos + LIST_Y, barX + 3, topPos + LIST_Y + barH, 0x30000000);
            g.fill(barX, thumbY, barX + 3, thumbY + thumbH, 0xA0000000);
        }
    }

    private static String formatCount(int n) {
        if (n >= 1000) return (n / 1000) + "k";
        return String.valueOf(n);
    }

    private int visibleRows() {
        return (StorageCraftMenu.INV_Y - LIST_Y - 4) / CELL;
    }

    private int totalRows() {
        return (displayItems.size() + GRID_COLS - 1) / GRID_COLS;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        pendingTooltip = null;
        super.render(g, mx, my, partialTick);  // calls renderBg, renderSlots, renderLabels

        // Render search box on top of the panel (must be after super so it isn't covered by the panel)
        searchBox.render(g, mx, my, partialTick);

        // Drag ghost follows cursor
        if (isDragging && !pendingDragItem.isEmpty()) {
            g.renderItem(pendingDragItem, mx - 8, my - 8);
            g.renderItemDecorations(font, pendingDragItem, mx - 8, my - 8);
        }

        if (pendingTooltip != null) {
            g.renderTooltip(font, pendingTooltip, mx, my);
        }

        renderTooltip(g, mx, my);  // vanilla slot tooltips
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, title, titleLabelX, titleLabelY, ModTheme.TEXT_GREEN, false);
        g.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, ModTheme.TEXT_MID, false);
    }

    // -------------------------------------------------------------------------
    // Input
    // -------------------------------------------------------------------------

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (mx >= leftPos + LIST_X && mx < leftPos + DIV_X
                && my >= topPos + LIST_Y && my < topPos + StorageCraftMenu.INV_Y) {
            int max = Math.max(0, totalRows() - visibleRows());
            if      (sy > 0) scrollOffset = Math.max(0, scrollOffset - 1);
            else if (sy < 0) scrollOffset = Math.min(max, scrollOffset + 1);
            return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int btn) {
        // Sort button
        int sortX = leftPos + LIST_X + GRID_COLS * CELL - SORT_BTN_W;
        int sortY = topPos + SEARCH_Y;
        if (btn == 0 && mx >= sortX && mx < sortX + SORT_BTN_W && my >= sortY && my < sortY + 10) {
            sortMode = sortMode.next();
            refreshDisplayList();
            return true;
        }

        // Search box
        if (searchBox.mouseClicked(mx, my, btn)) {
            setFocused(searchBox);
            return true;
        }
        // Clicking outside search box unfocuses it
        if (searchBox.isFocused()) searchBox.setFocused(false);

        // Storage grid
        if (btn == 0) {
            int relX = (int)(mx - (leftPos + LIST_X));
            int relY = (int)(my - (topPos  + LIST_Y));
            if (relX >= 0 && relX < GRID_COLS * CELL && relY >= 0 && relY < visibleRows() * CELL) {
                // Holding a cursor item → deposit it into storage
                if (!menu.getCarried().isEmpty()) {
                    PacketDistributor.sendToServer(new StoreToStoragePayload());
                    return true;
                }
                int col = relX / CELL;
                int row = relY / CELL;
                int idx = (row + scrollOffset) * GRID_COLS + col;
                if (col < GRID_COLS && idx < displayItems.size()) {
                    mouseDownOnStorage = true;
                    pendingDragItem    = displayItems.get(idx).stack();
                    pendingDragItemIdx = idx;
                    isDragging         = false;
                    return true;
                }
            }
        }

        return super.mouseClicked(mx, my, btn);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int btn, double dx, double dy) {
        if (mouseDownOnStorage) { isDragging = true; return true; }
        return super.mouseDragged(mx, my, btn, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int btn) {
        if (!mouseDownOnStorage) return super.mouseReleased(mx, my, btn);

        if (isDragging) {
            for (int i = 0; i < 9; i++) {
                var slot = menu.slots.get(i);
                int sx = leftPos + slot.x;
                int sy = topPos  + slot.y;
                if (mx >= sx && mx < sx + 16 && my >= sy && my < sy + 16) {
                    menu.craftSlots.setItem(i, pendingDragItem.copyWithCount(1));
                    menu.slotsChanged(menu.craftSlots);
                    break;
                }
            }
        } else {
            // Click → take full stack from storage
            if (!pendingDragItem.isEmpty()) {
                String id = BuiltInRegistries.ITEM.getKey(pendingDragItem.getItem()).toString();
                PacketDistributor.sendToServer(new TakeFromStoragePayload(id));
                // Optimistic update
                if (pendingDragItemIdx >= 0 && pendingDragItemIdx < displayItems.size()) {
                    var entry = displayItems.get(pendingDragItemIdx);
                    int remaining = entry.totalCount() - entry.stack().getMaxStackSize();
                    storageItems.removeIf(e -> e.stack().getItem() == entry.stack().getItem());
                    if (remaining > 0)
                        storageItems.add(new SyncStorageItemsPayload.StorageItemEntry(entry.stack(), remaining));
                    refreshDisplayList();
                }
            }
        }

        mouseDownOnStorage = false;
        isDragging         = false;
        pendingDragItem    = ItemStack.EMPTY;
        pendingDragItemIdx = -1;
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (searchBox.isFocused()) {
            if (keyCode == 256) { searchBox.setFocused(false); return true; } // Escape = unfocus
            return searchBox.keyPressed(keyCode, scanCode, modifiers);
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        if (searchBox.isFocused()) return searchBox.charTyped(c, modifiers);
        return super.charTyped(c, modifiers);
    }
}
