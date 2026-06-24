package com.cris.modworkers.client;

import net.minecraft.client.gui.GuiGraphics;

public final class ModTheme {

    // --- Backgrounds ---
    public static final int PAGE_BG = 0xFFF8F0E0;
    public static final int FRAME_BG = 0xFF3B2D20;
    public static final int HEADER_BG = 0xFF5C4A3A;
    public static final int DIMMED_BG = 0xA0000000;

    // --- Borders ---
    public static final int BORDER_DARK = 0xFF2E2218;
    public static final int BORDER_LIGHT = 0xFFDCC8A0;

    // --- Text ---
    public static final int TEXT_DARK = 0xFF1A0E05;
    public static final int TEXT_MID = 0xFF4A3A2A;
    public static final int TEXT_LIGHT = 0xFF6B5744;
    public static final int TEXT_GREEN = 0xFF1A5C1A;
    public static final int TEXT_RED = 0xFFAA1111;
    public static final int TEXT_WHITE = 0xFFF8F0E0;

    // --- Slots ---
    public static final int SLOT_BG = 0xFFD4BA8E;
    public static final int SLOT_BORDER_D = 0xFF8B7355;
    public static final int SLOT_BORDER_L = 0xFFEDE0CC;
    public static final int SLOT_GOLD = 0xFFB8962E;
    public static final int SLOT_GREEN = 0xFF4A8B4A;
    public static final int SLOT_BLUE = 0xFF5A7A9A;

    // --- Sidebar ---
    public static final int SIDEBAR_BG = 0xFF4A3828;
    public static final int SIDEBAR_ROW = 0xFF5C4A3A;
    public static final int SIDEBAR_HOVER = 0xFF6B5744;
    public static final int SIDEBAR_SEL = 0xFF7A6654;

    private ModTheme() {}

    public static void drawPanel(GuiGraphics g, int x, int y, int w, int h) {
        // Outer frame (dark brown)
        g.fill(x, y, x + w, y + h, FRAME_BG);
        // Inner page (cream parchment)
        g.fill(x + 3, y + 3, x + w - 3, y + h - 3, PAGE_BG);
        // Inner bevel: light top/left
        g.fill(x + 3, y + 3, x + w - 3, y + 4, BORDER_LIGHT);
        g.fill(x + 3, y + 3, x + 4, y + h - 3, BORDER_LIGHT);
        // Inner bevel: dark bottom/right
        g.fill(x + 3, y + h - 4, x + w - 3, y + h - 3, SLOT_BORDER_D);
        g.fill(x + w - 4, y + 3, x + w - 3, y + h - 3, SLOT_BORDER_D);
    }

    public static void drawBorder(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y, x + 1, y + h, color);
        g.fill(x + w - 1, y, x + w, y + h, color);
    }

    public static void drawSlotBg(GuiGraphics g, int x, int y) {
        // Top/left dark
        g.fill(x, y, x + 18, y + 1, SLOT_BORDER_D);
        g.fill(x, y, x + 1, y + 18, SLOT_BORDER_D);
        // Inner fill
        g.fill(x + 1, y + 1, x + 17, y + 17, SLOT_BG);
        // Bottom/right light
        g.fill(x + 1, y + 17, x + 18, y + 18, SLOT_BORDER_L);
        g.fill(x + 17, y + 1, x + 18, y + 18, SLOT_BORDER_L);
    }

    public static void drawHeader(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x + 3, y, x + w - 3, y + h, HEADER_BG);
    }

    public static void drawSeparatorH(GuiGraphics g, int x1, int x2, int y) {
        g.fill(x1, y, x2, y + 1, SLOT_BORDER_D);
        g.fill(x1, y + 1, x2, y + 2, BORDER_LIGHT);
    }

    public static void drawSeparatorV(GuiGraphics g, int x, int y1, int y2) {
        g.fill(x, y1, x + 1, y2, SLOT_BORDER_D);
        g.fill(x + 1, y1, x + 2, y2, BORDER_LIGHT);
    }
}
