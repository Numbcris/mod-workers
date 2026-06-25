package com.cris.modworkers.event;

import com.cris.modworkers.ModWorkers;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Queue;

@EventBusSubscriber(modid = ModWorkers.MODID, bus = EventBusSubscriber.Bus.GAME)
public class LeafDecayHandler {

    private static final int SCAN_RADIUS = 9;
    private static final int INITIAL_DELAY = 10;
    private static final int SCAN_INTERVAL = 5;
    private static final int DECAY_PER_TICK = 5;
    private static final int MAX_TICKS = 120;

    private static final List<DecayTask> activeTasks = new ArrayList<>();
    private static int tickCounter = 0;

    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (!event.getState().is(BlockTags.LOGS)) return;
        addTask(level, event.getPos());
    }

    public static void onLogsChopped(ServerLevel level, BlockPos center) {
        addTask(level, center);
    }

    private static void addTask(ServerLevel level, BlockPos center) {
        for (DecayTask task : activeTasks) {
            if (task.level == level && task.center.closerThan(center, SCAN_RADIUS)) {
                task.ticksAlive = 0;
                task.nextScanTick = tickCounter + INITIAL_DELAY;
                return;
            }
        }
        activeTasks.add(new DecayTask(center, level, tickCounter + INITIAL_DELAY));
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        tickCounter++;
        if (activeTasks.isEmpty()) return;

        Iterator<DecayTask> it = activeTasks.iterator();
        while (it.hasNext()) {
            DecayTask task = it.next();
            task.ticksAlive++;

            if (task.ticksAlive > MAX_TICKS) {
                it.remove();
                continue;
            }

            if (!task.pendingDecay.isEmpty()) {
                int decayed = 0;
                while (!task.pendingDecay.isEmpty() && decayed < DECAY_PER_TICK) {
                    BlockPos pos = task.pendingDecay.poll();
                    BlockState state = task.level.getBlockState(pos);
                    if (!(state.getBlock() instanceof LeavesBlock)) continue;
                    if (state.getValue(LeavesBlock.PERSISTENT)) continue;
                    if (state.getValue(LeavesBlock.DISTANCE) < 7) continue;

                    state.randomTick(task.level, pos, task.level.random);
                    decayed++;
                }
                continue;
            }

            if (tickCounter >= task.nextScanTick) {
                scanForDecayingLeaves(task);
                task.nextScanTick = tickCounter + SCAN_INTERVAL;

                if (task.pendingDecay.isEmpty()) {
                    it.remove();
                }
            }
        }
    }

    private static void scanForDecayingLeaves(DecayTask task) {
        BlockPos center = task.center;
        ServerLevel level = task.level;

        for (int dx = -SCAN_RADIUS; dx <= SCAN_RADIUS; dx++) {
            for (int dy = -SCAN_RADIUS; dy <= SCAN_RADIUS; dy++) {
                for (int dz = -SCAN_RADIUS; dz <= SCAN_RADIUS; dz++) {
                    BlockPos pos = center.offset(dx, dy, dz);
                    BlockState state = level.getBlockState(pos);
                    if (!(state.getBlock() instanceof LeavesBlock)) continue;
                    if (state.getValue(LeavesBlock.PERSISTENT)) continue;
                    if (state.getValue(LeavesBlock.DISTANCE) < 7) continue;
                    task.pendingDecay.add(pos);
                }
            }
        }
    }

    private static class DecayTask {
        final BlockPos center;
        final ServerLevel level;
        int nextScanTick;
        int ticksAlive;
        final Queue<BlockPos> pendingDecay = new ArrayDeque<>();

        DecayTask(BlockPos center, ServerLevel level, int nextScanTick) {
            this.center = center;
            this.level = level;
            this.nextScanTick = nextScanTick;
        }
    }
}
