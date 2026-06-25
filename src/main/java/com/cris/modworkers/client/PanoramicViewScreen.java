package com.cris.modworkers.client;

import com.cris.modworkers.entity.WorkerEntity;
import com.cris.modworkers.network.EditAreaPayload;
import com.cris.modworkers.network.RequestWorkerAreasPayload;
import com.cris.modworkers.network.SetAreaColorPayload;
import com.cris.modworkers.network.SyncWorkerAreasPayload;
import com.cris.modworkers.worker.WorkerJob;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.*;

public class PanoramicViewScreen extends Screen {

    private final BlockPos heartPos;
    private final int heartLevel;
    private final int rangeMinX, rangeMinZ, rangeMaxX, rangeMaxZ;

    // Worker data from server
    private final List<WorkerInfo> allWorkers = new ArrayList<>();
    private final List<WorkerInfo> filteredWorkers = new ArrayList<>();

    // Selection state
    private WorkerJob selectedJob = WorkerJob.LOGGER;
    @Nullable private WorkerInfo selectedWorker = null;
    private boolean eraseMode = false;
    private boolean chunkPaintMode = false;
    private final Set<Long> forcedChunks;
    private int brushSize = 3;

    // Painting
    private boolean painting = false;
    private final Set<Long> paintDelta = new HashSet<>();

    // Zoom and pan
    private double zoom = 1.0;
    private double minZoom = 0.5;
    private double panX = 0, panZ = 0; // offset in blocks from heart center
    private boolean panning = false;
    private double panStartMouseX, panStartMouseY;
    private double panStartX, panStartZ;

    // Layout
    private int gridScreenX, gridScreenY, gridScreenW, gridScreenH;
    private int sidebarX, sidebarY, sidebarW;

    // Terrain cache
    private final Map<Long, Integer> terrainCache = new HashMap<>();

    // Color palette
    public static final int[] WORKER_COLORS = {
            0xFF4CAF50, // green
            0xFF2196F3, // blue
            0xFFFF9800, // orange
            0xFF9C27B0, // purple
            0xFFE91E63, // pink
            0xFF00BCD4, // cyan
            0xFFFFEB3B, // yellow
            0xFF795548, // brown
            0xFFF44336, // red
            0xFF8BC34A, // light green
            0xFF3F51B5, // indigo
            0xFFFF5722, // deep orange
    };

    private static final int COLOR_HEART = 0xFFDAA520;
    private static final int COLOR_UNLOADED = 0xFF2A2A2A;

    private static final WorkerJob[] AREA_JOBS = {
            WorkerJob.LOGGER, WorkerJob.FORESTER, WorkerJob.MINER, WorkerJob.FARMER, WorkerJob.BREEDER,
            WorkerJob.WARRIOR, WorkerJob.ARCHER, WorkerJob.PRIEST
    };
    private static final ItemStack[] JOB_ICONS = {
            new ItemStack(Items.IRON_AXE),
            new ItemStack(Items.OAK_SAPLING),
            new ItemStack(Items.IRON_PICKAXE),
            new ItemStack(Items.IRON_HOE),
            new ItemStack(Items.COW_SPAWN_EGG),
            new ItemStack(Items.IRON_SWORD),
            new ItemStack(Items.BOW),
            new ItemStack(Items.SPLASH_POTION)
    };
    private static final String[] JOB_KEYS = {
            "gui.modworkers.job.logger",
            "gui.modworkers.job.forester",
            "gui.modworkers.job.miner",
            "gui.modworkers.job.farmer",
            "gui.modworkers.job.breeder",
            "gui.modworkers.job.warrior",
            "gui.modworkers.job.archer",
            "gui.modworkers.job.priest"
    };

    private int workerBtnH = 16;
    private Button[] jobButtons;
    private Button eraseBtn;
    private Button chunkLoadBtn;

    public PanoramicViewScreen(BlockPos heartPos, int chunkRadius, int heartLevel, Set<Long> forcedChunks) {
        super(Component.translatable("gui.modworkers.panoramic_title"));
        this.heartPos = heartPos;
        this.heartLevel = heartLevel;
        this.forcedChunks = new HashSet<>(forcedChunks);
        int half = chunkRadius / 2;
        int heartChunkX = heartPos.getX() >> 4;
        int heartChunkZ = heartPos.getZ() >> 4;
        this.rangeMinX = (heartChunkX - half) * 16;
        this.rangeMinZ = (heartChunkZ - half) * 16;
        this.rangeMaxX = (heartChunkX + half + 1) * 16;
        this.rangeMaxZ = (heartChunkZ + half + 1) * 16;
    }

    @Override
    protected void init() {
        super.init();

        // Sidebar on the right
        sidebarW = 120;
        sidebarX = this.width - sidebarW - 10;
        sidebarY = 10;

        // Grid takes the remaining space
        gridScreenX = 10;
        gridScreenY = 38;
        gridScreenW = sidebarX - 20;
        gridScreenH = this.height - 42;

        // Start zoomed in (show ~64 blocks across), player scrolls out if needed
        zoom = Math.max(3.0, (double) gridScreenW / 64);
        minZoom = zoom / (1.25 * 1.25 * 1.25); // 3 scroll-outs max

        // Job selector buttons (top bar) — icon buttons with tooltips
        int btnS = 20;
        int gap = 4;
        int totalBtnW = btnS * AREA_JOBS.length + gap * (AREA_JOBS.length - 1);
        int btnStartX = gridScreenX + (gridScreenW - totalBtnW) / 2;

        jobButtons = new Button[AREA_JOBS.length];
        for (int i = 0; i < AREA_JOBS.length; i++) {
            final WorkerJob job = AREA_JOBS[i];
            jobButtons[i] = Button.builder(Component.empty(), b -> {
                selectedJob = job;
                selectedWorker = null;
                filterWorkers();
            }).bounds(btnStartX + i * (btnS + gap), 8, btnS, btnS).build();
            jobButtons[i].setTooltip(Tooltip.create(Component.translatable(JOB_KEYS[i])));
            addRenderableWidget(jobButtons[i]);
        }

        // Sidebar bottom buttons
        int bottomY = this.height - 90;

        // Brush size: - and +
        Button minusBtn = Button.builder(Component.literal("-"), b -> brushSize = Math.max(1, brushSize - 1))
                .bounds(sidebarX, bottomY, 20, 20).build();
        minusBtn.setTooltip(Tooltip.create(Component.translatable("gui.modworkers.zone.brush_smaller")));
        addRenderableWidget(minusBtn);

        Button plusBtn = Button.builder(Component.literal("+"), b -> brushSize = Math.min(16, brushSize + 1))
                .bounds(sidebarX + sidebarW - 20, bottomY, 20, 20).build();
        plusBtn.setTooltip(Tooltip.create(Component.translatable("gui.modworkers.zone.brush_larger")));
        addRenderableWidget(plusBtn);

        // Erase toggle — icon button
        eraseBtn = Button.builder(Component.empty(), b -> eraseMode = !eraseMode)
                .bounds(sidebarX, bottomY + 24, 20, 20).build();
        eraseBtn.setTooltip(Tooltip.create(Component.translatable("gui.modworkers.zone.erase")));
        addRenderableWidget(eraseBtn);

        // Chunk load paint mode toggle
        chunkLoadBtn = Button.builder(Component.literal("⛓"), b -> {
            chunkPaintMode = !chunkPaintMode;
            if (chunkPaintMode) eraseMode = false;
        }).bounds(sidebarX + sidebarW / 2 + 2, bottomY + 24, sidebarW / 2 - 2, 20).build();
        chunkLoadBtn.setTooltip(Tooltip.create(Component.translatable("gui.modworkers.zone.chunk_load")));
        addRenderableWidget(chunkLoadBtn);

        // Close button — X icon
        Button closeBtn = Button.builder(Component.literal("✕"), b -> onClose())
                .bounds(sidebarX, bottomY + 48, sidebarW, 20).build();
        closeBtn.setTooltip(Tooltip.create(Component.translatable("gui.modworkers.close")));
        addRenderableWidget(closeBtn);

        cacheTerrainColors();
        PacketDistributor.sendToServer(new RequestWorkerAreasPayload(heartPos));
    }

    // --- Data from server ---

    public void receiveWorkerData(BlockPos heart, List<SyncWorkerAreasPayload.WorkerAreaEntry> entries) {
        if (!heart.equals(this.heartPos)) return;
        allWorkers.clear();
        for (var entry : entries) {
            Set<Long> cells = new HashSet<>(entry.cells());
            allWorkers.add(new WorkerInfo(entry.uuid(), entry.name(),
                    WorkerJob.fromOrdinal(entry.jobOrdinal()), entry.colorIndex(), cells));
        }
        filterWorkers();
    }

    private void filterWorkers() {
        filteredWorkers.clear();
        for (WorkerInfo w : allWorkers) {
            if (w.job == selectedJob) {
                filteredWorkers.add(w);
            }
        }
        if (selectedWorker != null && !filteredWorkers.contains(selectedWorker)) {
            selectedWorker = null;
        }
    }

    // --- Terrain cache ---

    private void cacheTerrainColors() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;

        terrainCache.clear();

        int margin = 64;
        for (int bz = rangeMinZ - margin; bz < rangeMaxZ + margin; bz++) {
            for (int bx = rangeMinX - margin; bx < rangeMaxX + margin; bx++) {
                long key = WorkerEntity.encodeColumn(bx, bz);

                int chunkX = bx >> 4;
                int chunkZ = bz >> 4;
                if (level.hasChunk(chunkX, chunkZ)) {
                    int by = level.getHeight(Heightmap.Types.WORLD_SURFACE, bx, bz) - 1;
                    BlockPos pos = new BlockPos(bx, by, bz);
                    BlockState state = level.getBlockState(pos);
                    MapColor mapColor = state.getMapColor(level, pos);
                    terrainCache.put(key, mapColor.col != 0 ? (0xFF000000 | mapColor.col) : 0xFF496A49);
                } else {
                    terrainCache.put(key, COLOR_UNLOADED);
                }
            }
        }
    }

    // --- Coordinate conversion ---

    private double centerX() { return (rangeMinX + rangeMaxX) / 2.0; }
    private double centerZ() { return (rangeMinZ + rangeMaxZ) / 2.0; }

    private double blockToScreenX(int bx) {
        double relX = bx - centerX() - panX;
        return gridScreenX + gridScreenW / 2.0 + relX * zoom;
    }

    private double blockToScreenY(int bz) {
        double relZ = bz - centerZ() - panZ;
        return gridScreenY + gridScreenH / 2.0 + relZ * zoom;
    }

    @Nullable
    private int[] screenToBlock(double mx, double my) {
        if (mx < gridScreenX || mx >= gridScreenX + gridScreenW
                || my < gridScreenY || my >= gridScreenY + gridScreenH) return null;
        double relX = (mx - gridScreenX - gridScreenW / 2.0) / zoom + panX;
        double relZ = (my - gridScreenY - gridScreenH / 2.0) / zoom + panZ;
        int bx = (int) Math.floor(relX + centerX());
        int bz = (int) Math.floor(relZ + centerZ());
        return new int[]{bx, bz};
    }

    // --- Input ---

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // Left click: paint or select worker
        if (button == 0) {
            if (handleColorClick(mouseX, mouseY)) return true;
            if (handleWorkerListClick(mouseX, mouseY)) return true;

            // Chunk paint mode: toggle chunk loading
            if (chunkPaintMode && isInGrid(mouseX, mouseY)) {
                int[] block = screenToBlock(mouseX, mouseY);
                if (block != null) {
                    int cx = block[0] >> 4;
                    int cz = block[1] >> 4;
                    long key = com.cris.modworkers.blockentity.CityHeartBlockEntity.encodeChunk(cx, cz);
                    if (forcedChunks.contains(key)) {
                        forcedChunks.remove(key);
                    } else {
                        forcedChunks.add(key);
                    }
                    PacketDistributor.sendToServer(
                            new com.cris.modworkers.network.ToggleChunkLoadPayload(heartPos, cx, cz));
                    return true;
                }
            }

            if (selectedWorker != null && !chunkPaintMode && isInGrid(mouseX, mouseY)) {
                painting = true;
                paintDelta.clear();
                paintBrush(mouseX, mouseY);
                return true;
            }
        }
        // Right click: start panning
        if (button == 1 && isInGrid(mouseX, mouseY)) {
            panning = true;
            panStartMouseX = mouseX;
            panStartMouseY = mouseY;
            panStartX = panX;
            panStartZ = panZ;
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button == 0 && painting && selectedWorker != null) {
            paintBrush(mouseX, mouseY);
            return true;
        }
        if (button == 1 && panning) {
            panX = panStartX - (mouseX - panStartMouseX) / zoom;
            panZ = panStartZ - (mouseY - panStartMouseY) / zoom;
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && painting) {
            painting = false;
            if (!paintDelta.isEmpty() && selectedWorker != null) {
                PacketDistributor.sendToServer(new EditAreaPayload(
                        selectedWorker.uuid.getMostSignificantBits(),
                        selectedWorker.uuid.getLeastSignificantBits(),
                        !eraseMode,
                        new ArrayList<>(paintDelta)
                ));
                paintDelta.clear();
            }
            return true;
        }
        if (button == 1 && panning) {
            panning = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (isInGrid(mouseX, mouseY)) {
            double oldZoom = zoom;
            if (scrollY > 0) {
                zoom = Math.min(zoom * 1.25, 20.0);
            } else if (scrollY < 0) {
                zoom = Math.max(zoom / 1.25, minZoom);
            }
            // Zoom toward cursor
            double relX = (mouseX - gridScreenX - gridScreenW / 2.0);
            double relZ = (mouseY - gridScreenY - gridScreenH / 2.0);
            panX += relX / oldZoom - relX / zoom;
            panZ += relZ / oldZoom - relZ / zoom;
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private void paintBrush(double mouseX, double mouseY) {
        int[] center = screenToBlock(mouseX, mouseY);
        if (center == null) return;

        int half = brushSize / 2;
        for (int dx = -half; dx < brushSize - half; dx++) {
            for (int dz = -half; dz < brushSize - half; dz++) {
                int bx = center[0] + dx;
                int bz = center[1] + dz;

                // Validate within range
                if (bx < rangeMinX || bx >= rangeMaxX) continue;
                if (bz < rangeMinZ || bz >= rangeMaxZ) continue;

                long cell = WorkerEntity.encodeColumn(bx, bz);

                if (eraseMode) {
                    selectedWorker.cells.remove(cell);
                } else {
                    // Remove from same-profession workers (client-side preview)
                    for (WorkerInfo other : filteredWorkers) {
                        if (other != selectedWorker) {
                            other.cells.remove(cell);
                        }
                    }
                    selectedWorker.cells.add(cell);
                }
                paintDelta.add(cell);
            }
        }
    }

    private boolean handleWorkerListClick(double mouseX, double mouseY) {
        if (mouseX < sidebarX || mouseX > sidebarX + sidebarW) return false;

        for (int i = 0; i < filteredWorkers.size(); i++) {
            int by = sidebarY + 28 + i * (workerBtnH + 2);
            if (mouseY >= by && mouseY < by + workerBtnH) {
                selectedWorker = filteredWorkers.get(i);
                return true;
            }
        }
        return false;
    }

    private boolean handleColorClick(double mouseX, double mouseY) {
        if (mouseX < sidebarX || mouseX > sidebarX + sidebarW) return false;

        for (int i = 0; i < filteredWorkers.size(); i++) {
            WorkerInfo w = filteredWorkers.get(i);
            int by = sidebarY + 28 + i * (workerBtnH + 2);
            // Color dot area: x=sidebarX+2..+12, y=by+2..by+btnH-2
            if (mouseX >= sidebarX + 2 && mouseX <= sidebarX + 12
                    && mouseY >= by + 2 && mouseY < by + workerBtnH - 2) {
                w.colorIndex = (w.colorIndex + 1) % WORKER_COLORS.length;
                PacketDistributor.sendToServer(new SetAreaColorPayload(
                        w.uuid.getMostSignificantBits(),
                        w.uuid.getLeastSignificantBits(),
                        w.colorIndex
                ));
                return true;
            }
        }
        return false;
    }

    private boolean isInGrid(double mouseX, double mouseY) {
        return mouseX >= gridScreenX && mouseX < gridScreenX + gridScreenW
                && mouseY >= gridScreenY && mouseY < gridScreenY + gridScreenH;
    }

    // --- Rendering ---

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, this.width, this.height, 0xC0000000);
        // Grid area frame and dark fill
        ModTheme.drawBorder(graphics, gridScreenX - 1, gridScreenY - 1,
                gridScreenW + 2, gridScreenH + 2, ModTheme.FRAME_BG);
        graphics.fill(gridScreenX, gridScreenY,
                gridScreenX + gridScreenW, gridScreenY + gridScreenH, 0xFF2A2A2A);

        // Enable scissor to clip grid rendering
        graphics.enableScissor(gridScreenX, gridScreenY,
                gridScreenX + gridScreenW, gridScreenY + gridScreenH);
        renderGrid(graphics, mouseX, mouseY);
        graphics.disableScissor();

        // Grid border
        drawBorder(graphics, gridScreenX - 1, gridScreenY - 1,
                gridScreenW + 2, gridScreenH + 2, ModTheme.BORDER_DARK);

        // Sidebar
        renderSidebar(graphics, mouseX, mouseY);

        // Top bar info
        renderTopBar(graphics);

        // Widgets (buttons)
        super.render(graphics, mouseX, mouseY, partialTick);

        // Render item icons on job buttons
        for (int i = 0; i < jobButtons.length; i++) {
            Button btn = jobButtons[i];
            graphics.renderItem(JOB_ICONS[i], btn.getX() + 2, btn.getY() + 2);
            if (AREA_JOBS[i] == selectedJob) {
                drawBorder(graphics, btn.getX() - 1, btn.getY() - 1, btn.getWidth() + 2, btn.getHeight() + 2, 0xFFFFFFFF);
            }
        }

        // Erase button icon + visual state
        graphics.renderItem(new ItemStack(Items.BARRIER), eraseBtn.getX() + 2, eraseBtn.getY() + 2);
        if (eraseMode) {
            drawBorder(graphics, eraseBtn.getX() - 1, eraseBtn.getY() - 1,
                    eraseBtn.getWidth() + 2, eraseBtn.getHeight() + 2, 0xFFFF4444);
        }

        // Chunk load mode visual state
        if (chunkPaintMode) {
            drawBorder(graphics, chunkLoadBtn.getX() - 1, chunkLoadBtn.getY() - 1,
                    chunkLoadBtn.getWidth() + 2, chunkLoadBtn.getHeight() + 2, 0xFF44FF44);
        }

        // Tooltips
        renderCellTooltip(graphics, mouseX, mouseY);
        renderColorDotTooltip(graphics, mouseX, mouseY);
    }

    private void renderColorDotTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        for (int i = 0; i < filteredWorkers.size(); i++) {
            int by = sidebarY + 28 + i * (workerBtnH + 2);
            if (mouseX >= sidebarX + 2 && mouseX <= sidebarX + 10
                    && mouseY >= by + 3 && mouseY < by + workerBtnH - 3) {
                graphics.renderTooltip(this.font,
                        Component.translatable("gui.modworkers.zone.change_color"),
                        mouseX, mouseY);
                return;
            }
        }
    }

    private void renderTopBar(GuiGraphics graphics) {
        // Job indicator + subtitle
        Component jobName = Component.translatable("gui.modworkers.job." + selectedJob.getId());
        int subtitleX = gridScreenX + gridScreenW - 4;
        graphics.drawString(this.font, jobName, subtitleX - this.font.width(jobName), 14, 0xFFFFFFFF, false);
    }

    private void renderGrid(GuiGraphics graphics, int mouseX, int mouseY) {
        int heartX = heartPos.getX();
        int heartZ = heartPos.getZ();

        // Calculate visible block range using same center as rendering
        double viewCX = centerX();
        double viewCZ = centerZ();
        int minBX = (int) Math.floor(viewCX + panX - gridScreenW / (2.0 * zoom)) - 1;
        int maxBX = (int) Math.ceil(viewCX + panX + gridScreenW / (2.0 * zoom)) + 1;
        int minBZ = (int) Math.floor(viewCZ + panZ - gridScreenH / (2.0 * zoom)) - 1;
        int maxBZ = (int) Math.ceil(viewCZ + panZ + gridScreenH / (2.0 * zoom)) + 1;

        // No clamp — render everything visible, cache handles bounds

        int cellPx = Math.max(1, (int) Math.ceil(zoom));

        for (int bz = minBZ; bz <= maxBZ; bz++) {
            for (int bx = minBX; bx <= maxBX; bx++) {
                int sx = (int) blockToScreenX(bx);
                int sy = (int) blockToScreenY(bz);
                int sx2 = (int) blockToScreenX(bx + 1);
                int sy2 = (int) blockToScreenY(bz + 1);
                if (sx2 <= gridScreenX || sx >= gridScreenX + gridScreenW) continue;
                if (sy2 <= gridScreenY || sy >= gridScreenY + gridScreenH) continue;

                long key = WorkerEntity.encodeColumn(bx, bz);

                // 1) Terrain
                Integer color = terrainCache.get(key);
                graphics.fill(sx, sy, sx2, sy2, color != null ? color : COLOR_UNLOADED);

                // 2) Worker area overlays (all workers, not just filtered)
                for (WorkerInfo w : allWorkers) {
                    if (w.cells.contains(key)) {
                        int wColor = getWorkerOverlay(w, w == selectedWorker);
                        graphics.fill(sx, sy, sx2, sy2, wColor);
                    }
                }

                // 3) Heart block indicator
                if (bx == heartX && bz == heartZ) {
                    drawBorder(graphics, sx, sy, sx2 - sx, sy2 - sy, COLOR_HEART);
                }
            }
        }

        // Forced chunk overlays (hatched pattern) — only visible in chunk paint mode
        if (chunkPaintMode && !forcedChunks.isEmpty()) {
            for (long key : forcedChunks) {
                int cx = com.cris.modworkers.blockentity.CityHeartBlockEntity.decodeChunkX(key);
                int cz = com.cris.modworkers.blockentity.CityHeartBlockEntity.decodeChunkZ(key);
                int sx1 = (int) blockToScreenX(cx * 16);
                int sy1 = (int) blockToScreenY(cz * 16);
                int sx2 = (int) blockToScreenX(cx * 16 + 16);
                int sy2 = (int) blockToScreenY(cz * 16 + 16);

                // Clip to grid
                int clippedX1 = Math.max(sx1, gridScreenX);
                int clippedY1 = Math.max(sy1, gridScreenY);
                int clippedX2 = Math.min(sx2, gridScreenX + gridScreenW);
                int clippedY2 = Math.min(sy2, gridScreenY + gridScreenH);
                if (clippedX1 >= clippedX2 || clippedY1 >= clippedY2) continue;

                // Semi-transparent green overlay
                graphics.fill(clippedX1, clippedY1, clippedX2, clippedY2, 0x3000FF00);

                // Diagonal lines (hatched pattern)
                int step = Math.max(4, (int)(zoom * 4));
                for (int d = 0; d < (clippedX2 - clippedX1) + (clippedY2 - clippedY1); d += step) {
                    int lineX1 = clippedX1 + d;
                    int lineY1 = clippedY1;
                    int lineX2 = clippedX1;
                    int lineY2 = clippedY1 + d;

                    lineX1 = Math.min(lineX1, clippedX2);
                    lineY2 = Math.min(lineY2, clippedY2);
                    if (lineX1 > clippedX2) { lineY1 += lineX1 - clippedX2; lineX1 = clippedX2; }
                    if (lineY2 > clippedY2) { lineX2 += lineY2 - clippedY2; lineY2 = clippedY2; }

                    if (lineX1 >= clippedX1 && lineX2 >= clippedX1 && lineY1 >= clippedY1 && lineY2 >= clippedY1) {
                        graphics.fill(lineX1, lineY1, lineX1 + 1, lineY1 + 1, 0x6000FF00);
                    }
                }

                // Green border around forced chunk
                drawBorder(graphics, clippedX1, clippedY1, clippedX2 - clippedX1, clippedY2 - clippedY1, 0xA000FF00);
            }
        }

        // Range border
        int rangeX1 = (int) blockToScreenX(rangeMinX);
        int rangeZ1 = (int) blockToScreenY(rangeMinZ);
        int rangeX2 = (int) blockToScreenX(rangeMaxX);
        int rangeZ2 = (int) blockToScreenY(rangeMaxZ);

        // Chunk grid lines (only within range)
        if (zoom >= 2.0) {
            int chunkColor = 0x30FFFF00;
            int firstChunkX = (rangeMinX >> 4) << 4;
            int firstChunkZ = (rangeMinZ >> 4) << 4;
            for (int cx = firstChunkX; cx <= rangeMaxX; cx += 16) {
                int sx = (int) blockToScreenX(cx);
                if (sx >= gridScreenX && sx < gridScreenX + gridScreenW) {
                    int topY = Math.max(rangeZ1, gridScreenY);
                    int botY = Math.min(rangeZ2, gridScreenY + gridScreenH);
                    if (topY < botY) graphics.fill(sx, topY, sx + 1, botY, chunkColor);
                }
            }
            for (int cz = firstChunkZ; cz <= rangeMaxZ; cz += 16) {
                int sy = (int) blockToScreenY(cz);
                if (sy >= gridScreenY && sy < gridScreenY + gridScreenH) {
                    int leftX = Math.max(rangeX1, gridScreenX);
                    int rightX = Math.min(rangeX2, gridScreenX + gridScreenW);
                    if (leftX < rightX) graphics.fill(leftX, sy, rightX, sy + 1, chunkColor);
                }
            }
        }

        drawBorder(graphics, rangeX1, rangeZ1, rangeX2 - rangeX1, rangeZ2 - rangeZ1, 0x80FFFFFF);

        // Hover / brush preview
        if (selectedWorker != null && isInGrid(mouseX, mouseY)) {
            int[] center = screenToBlock(mouseX, mouseY);
            if (center != null) {
                int half = brushSize / 2;
                for (int dx = -half; dx < brushSize - half; dx++) {
                    for (int dz = -half; dz < brushSize - half; dz++) {
                        int px = (int) blockToScreenX(center[0] + dx);
                        int py = (int) blockToScreenY(center[1] + dz);
                        int px2 = (int) blockToScreenX(center[0] + dx + 1);
                        int py2 = (int) blockToScreenY(center[1] + dz + 1);
                        graphics.fill(px, py, px2, py2, eraseMode ? 0x40FF4444 : 0x40FFFFFF);
                    }
                }
            }
        }
    }

    private void renderSidebar(GuiGraphics graphics, int mouseX, int mouseY) {
        // Parchment panel for sidebar
        ModTheme.drawPanel(graphics, sidebarX - 4, sidebarY, sidebarW + 8, this.height - 4 - sidebarY);

        // Header
        Component header = Component.translatable("gui.modworkers.zone.workers");
        graphics.drawString(this.font, header, sidebarX, sidebarY + 6, ModTheme.TEXT_DARK, false);

        // Job subtitle
        Component jobName = Component.translatable("gui.modworkers.job." + selectedJob.getId());
        graphics.drawString(this.font, jobName, sidebarX, sidebarY + 17, ModTheme.TEXT_MID, false);

        if (filteredWorkers.isEmpty()) {
            graphics.drawString(this.font,
                    Component.translatable("gui.modworkers.zone.no_workers"),
                    sidebarX, sidebarY + 32, ModTheme.TEXT_LIGHT, false);
        }

        // Worker list
        for (int i = 0; i < filteredWorkers.size(); i++) {
            WorkerInfo w = filteredWorkers.get(i);
            int by = sidebarY + 28 + i * (workerBtnH + 2);

            boolean isSelected = w == selectedWorker;
            boolean isHovered = mouseX >= sidebarX && mouseX < sidebarX + sidebarW
                    && mouseY >= by && mouseY < by + workerBtnH;

            int bgColor = isSelected ? 0x40000000 : (isHovered ? 0x20000000 : 0x00000000);
            graphics.fill(sidebarX, by, sidebarX + sidebarW, by + workerBtnH, bgColor);

            // Color dot (clickable to cycle)
            int dotColor = WORKER_COLORS[w.colorIndex % WORKER_COLORS.length] | 0xFF000000;
            graphics.fill(sidebarX + 2, by + 3, sidebarX + 10, by + workerBtnH - 3, dotColor);
            drawBorder(graphics, sidebarX + 2, by + 3, 8, workerBtnH - 6, ModTheme.BORDER_DARK);

            // Name
            graphics.drawString(this.font, w.name, sidebarX + 13, by + 4, ModTheme.TEXT_DARK, false);

            // Cell count
            String count = String.valueOf(w.cells.size());
            int countW = this.font.width(count);
            graphics.drawString(this.font, count, sidebarX + sidebarW - countW - 2, by + 4, ModTheme.TEXT_MID, false);

            if (isSelected) {
                drawBorder(graphics, sidebarX - 1, by - 1, sidebarW + 2, workerBtnH + 2, ModTheme.BORDER_DARK);
            }
        }

        // Brush size display
        int bottomY = this.height - 90;
        String brushLabel = Component.translatable("gui.modworkers.zone.brush", brushSize).getString();
        int brushW = this.font.width(brushLabel);
        graphics.drawString(this.font, brushLabel,
                sidebarX + (sidebarW - brushW) / 2, bottomY + 6, ModTheme.TEXT_DARK, false);

    }

    private void renderCellTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        int[] blockCoords = screenToBlock(mouseX, mouseY);
        if (blockCoords == null) return;

        int bx = blockCoords[0];
        int bz = blockCoords[1];
        long key = WorkerEntity.encodeColumn(bx, bz);

        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("gui.modworkers.zone.tooltip", bx, bz));

        // Show block type at surface
        net.minecraft.client.multiplayer.ClientLevel level = net.minecraft.client.Minecraft.getInstance().level;
        if (level != null) {
            int sy = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, bx, bz) - 1;
            net.minecraft.world.level.block.state.BlockState state = level.getBlockState(new net.minecraft.core.BlockPos(bx, sy, bz));
            lines.add(state.getBlock().getName().copy().withStyle(net.minecraft.ChatFormatting.GRAY));
        }

        // Chunk load status
        int cx = bx >> 4;
        int cz = bz >> 4;
        long chunkKey = com.cris.modworkers.blockentity.CityHeartBlockEntity.encodeChunk(cx, cz);
        if (forcedChunks.contains(chunkKey)) {
            lines.add(Component.translatable("gui.modworkers.zone.chunk_loaded")
                    .withStyle(net.minecraft.ChatFormatting.GREEN));
        }

        for (WorkerInfo w : allWorkers) {
            if (w.cells.contains(key)) {
                lines.add(Component.literal("  " + w.name + " (" +
                        Component.translatable("gui.modworkers.job." + w.job.getId()).getString() + ")"));
            }
        }

        graphics.renderTooltip(this.font, lines, Optional.empty(), mouseX, mouseY);
    }

    private int getWorkerOverlay(WorkerInfo worker, boolean selected) {
        int base = WORKER_COLORS[worker.colorIndex % WORKER_COLORS.length];
        int alpha = selected ? 0xA0 : 0x50;
        return (alpha << 24) | (base & 0x00FFFFFF);
    }

    private static void drawBorder(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y, x + 1, y + h, color);
        g.fill(x + w - 1, y, x + w, y + h, color);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // --- Worker info holder ---

    private static class WorkerInfo {
        final UUID uuid;
        final String name;
        final WorkerJob job;
        int colorIndex;
        final Set<Long> cells;

        WorkerInfo(UUID uuid, String name, WorkerJob job, int colorIndex, Set<Long> cells) {
            this.uuid = uuid;
            this.name = name;
            this.job = job;
            this.colorIndex = colorIndex;
            this.cells = cells;
        }
    }
}
