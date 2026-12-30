package net.renan.ironganancioso.dimensions;

import it.unimi.dsi.fastutil.longs.LongArrays;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

final class SelectiveResetSession {
    private static final int MAX_IN_FLIGHT = 32;

    private final ServerLevel level;
    private final DimensionBaselineData data;
    private final RestorationMode mode;
    private final int radius;
    private final boolean forced;
    private final long[] chunks;
    private final int totalBlocks;
    private final long startNanos = System.nanoTime();
    private final List<ChunkTask> inFlight = new ArrayList<>(MAX_IN_FLIGHT);
    private int next;
    private int ticks;
    private int doneChunks;
    private int failedChunks;
    private int deferredChunks;
    private int restoredBlocks;
    private int restoredEntities;

    SelectiveResetSession(ServerLevel level, RestorationMode mode, int radius, boolean forced) {
        this.level = level;
        this.data = DimensionBaselineData.get(level);
        this.mode = mode;
        this.radius = radius;
        this.forced = forced;
        this.chunks = data.chunkKeys();
        LongArrays.quickSort(chunks, mode == RestorationMode.PROXIMITY
                ? (a, b) -> Double.compare(playerDistanceSqr(level, a), playerDistanceSqr(level, b))
                : SelectiveResetSession::compareByRegion);
        int blocks = 0;
        for (long key : chunks)
            blocks += data.chunk(key).blocks.size();
        this.totalBlocks = blocks;
    }

    static boolean hasWorkAwayFromPlayers(ServerLevel level, DimensionBaselineData data, int radius) {
        for (long key : data.chunkKeys())
            if (!isNearPlayer(level, key, radius))
                return true;
        return false;
    }

    private static boolean isNearPlayer(ServerLevel level, long key, int radius) {
        return playerDistanceSqr(level, key) <= (double) radius * radius;
    }

    private static double playerDistanceSqr(ServerLevel level, long key) {
        double minX = ChunkPos.getX(key) << 4;
        double minZ = ChunkPos.getZ(key) << 4;
        double nearest = Double.MAX_VALUE;
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator())
                continue;
            double dx = Math.max(0, Math.max(minX - player.getX(), player.getX() - minX - 16));
            double dz = Math.max(0, Math.max(minZ - player.getZ(), player.getZ() - minZ - 16));
            nearest = Math.min(nearest, dx * dx + dz * dz);
        }
        return nearest;
    }

    private static int compareByRegion(long first, long second) {
        int byRegion = Long.compare(region(first), region(second));
        return byRegion != 0 ? byRegion : Long.compare(first, second);
    }

    private static long region(long key) {
        return ChunkPos.asLong(ChunkPos.getX(key) >> 5, ChunkPos.getZ(key) >> 5);
    }

    boolean tick(Budget budget) {
        ticks++;
        DimensionTracker.setSuppressed(true);
        try {
            boolean progressed;
            do {
                refill();
                progressed = false;
                for (Iterator<ChunkTask> iterator = inFlight.iterator(); iterator.hasNext(); ) {
                    ChunkTask task = iterator.next();
                    ChunkTask.Result result = task.advance(budget);
                    if (result == ChunkTask.Result.WAITING)
                        continue;
                    if (result == ChunkTask.Result.OUT_OF_TIME)
                        return false;
                    iterator.remove();
                    complete(task, result);
                    progressed = true;
                }
            } while (progressed && !budget.exhausted());
            return next == chunks.length && inFlight.isEmpty();
        } finally {
            DimensionTracker.setSuppressed(false);
        }
    }

    void abort() {
        DimensionTracker.setSuppressed(true);
        try {
            inFlight.forEach(ChunkTask::close);
            inFlight.clear();
            next = chunks.length;
        } finally {
            DimensionTracker.setSuppressed(false);
        }
    }

    private void refill() {
        while (inFlight.size() < MAX_IN_FLIGHT && next < chunks.length) {
            long key = chunks[next++];
            if (data.chunk(key) == null) {
                doneChunks++;
            } else if (isProtected(key)) {
                doneChunks++;
                deferredChunks++;
            } else {
                inFlight.add(new ChunkTask(this, key));
            }
        }
    }

    private void complete(ChunkTask task, ChunkTask.Result result) {
        task.close();
        data.prune(task.key());
        doneChunks++;
        if (result == ChunkTask.Result.FAILED)
            failedChunks++;
        else if (result == ChunkTask.Result.DEFERRED)
            deferredChunks++;
    }

    boolean isProtected(long key) {
        return mode == RestorationMode.PROXIMITY && isNearPlayer(level, key, radius);
    }

    boolean entitiesBlocked(long key) {
        return mode == RestorationMode.PROXIMITY ? isNearPlayer(level, key, radius) : !level.players().isEmpty();
    }

    boolean isLocked() {
        return forced || mode == RestorationMode.EMPTY_DIMENSION;
    }

    ServerLevel level() {
        return level;
    }

    DimensionBaselineData data() {
        return data;
    }

    RestorationMode mode() {
        return mode;
    }

    boolean forced() {
        return forced;
    }

    int ticks() {
        return ticks;
    }

    int failedChunks() {
        return failedChunks;
    }

    long elapsedMillis() {
        return (System.nanoTime() - startNanos) / 1_000_000L;
    }

    void blockRestored() {
        restoredBlocks++;
    }

    void entityRestored() {
        restoredEntities++;
    }

    int progress() {
        int total = totalBlocks + chunks.length;
        return total == 0 ? 100 : (int) Math.min(100, 100L * (restoredBlocks + doneChunks) / total);
    }

    String summary() {
        String summary = restoredBlocks + " bloco(s), " + doneChunks + "/" + chunks.length + " chunk(s), "
                + restoredEntities + " entidade(s)";
        if (failedChunks > 0)
            summary += ", " + failedChunks + " chunk(s) com falha";
        if (deferredChunks > 0)
            summary += ", " + deferredChunks + " chunk(s) adiado(s) por jogador(es)";
        return summary;
    }

    static final class Budget {
        private static final int GUARANTEED_OPERATIONS = 32;

        private final long deadlineNanos;
        private int operations;

        Budget(long deadlineNanos) {
            this.deadlineNanos = deadlineNanos;
        }

        boolean exhausted() {
            return ++operations > GUARANTEED_OPERATIONS && System.nanoTime() - deadlineNanos >= 0;
        }
    }
}
