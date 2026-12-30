package net.renan.ironganancioso.dimensions;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongArrays;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.Clearable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;

import java.util.*;

import static net.renan.ironganancioso.Ironganancioso.LOGGER;

final class ChunkTask {
    private static final int MAX_WAIT_TICKS = 200;
    private static final int RESTORE_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    private static final int HEIGHT_SPAN = 1 << 13;
    private static final Set<String> NEIGHBOUR_PROPERTIES = Set.of("powered", "open", "lit", "power", "triggered", "extended");
    private static final TicketType<ChunkPos> TICKET =
            TicketType.create("ironganancioso_reset", Comparator.comparingLong(ChunkPos::toLong));
    private final SelectiveResetSession session;
    private final ServerLevel level;
    private final DimensionBaselineData data;
    private final long key;
    private final ChunkPos pos;
    private final int deadline;
    private final LongArrayList neighbourUpdates = new LongArrayList();
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private long[] order;
    private int next;
    private Queue<UUID> respawns;
    private boolean touched;
    private boolean failed;

    ChunkTask(SelectiveResetSession session, long key) {
        this.session = session;
        this.level = session.level();
        this.data = session.data();
        this.key = key;
        this.pos = new ChunkPos(key);
        this.deadline = session.ticks() + MAX_WAIT_TICKS;
        level.getChunkSource().addRegionTicket(TICKET, pos, 0, pos);
    }

    private static long[] restoreOrder(DimensionBaselineData.Chunk changes) {
        long[] positions = changes.blocks.keySet().toLongArray();
        LongArrays.quickSort(positions, (a, b) -> Integer.compare(rank(changes, a), rank(changes, b)));
        return positions;
    }

    private static int rank(DimensionBaselineData.Chunk changes, long position) {
        int y = BlockPos.getY(position);
        return changes.blocks.get(position).isAir() ? -y - HEIGHT_SPAN : y;
    }

    private static boolean needsNeighbourUpdate(BlockState state) {
        if (state.isSignalSource())
            return true;
        for (Property<?> property : state.getProperties())
            if (NEIGHBOUR_PROPERTIES.contains(property.getName()))
                return true;
        return false;
    }

    long key() {
        return key;
    }

    Result advance(SelectiveResetSession.Budget budget) {
        if (level.getChunkSource().getChunkNow(pos.x, pos.z) == null)
            return await("o chunk");
        if (session.isProtected(key))
            return Result.DEFERRED;
        if (!restoreBlocks(budget))
            return Result.OUT_OF_TIME;
        return restoreEntities(budget);
    }

    void close() {
        try {
            if (touched)
                settle();
        } catch (Exception ex) {
            LOGGER.warn("[DimensionReset] Falha ao finalizar o chunk {} em {}.", pos, dimension(), ex);
        } finally {
            level.getChunkSource().removeRegionTicket(TICKET, pos, 0, pos);
        }
    }

    private boolean restoreBlocks(SelectiveResetSession.Budget budget) {
        DimensionBaselineData.Chunk changes = data.chunk(key);
        if (changes == null)
            return true;
        if (order == null)
            order = restoreOrder(changes);
        while (next < order.length) {
            if (budget.exhausted())
                return false;
            restoreBlock(changes, order[next++]);
        }
        return true;
    }

    private void restoreBlock(DimensionBaselineData.Chunk changes, long position) {
        BlockState target = changes.blocks.get(position);
        if (target == null)
            return;
        cursor.set(position);
        try {
            BlockState current = level.getBlockState(cursor);
            if (current != target) {
                if (current.hasBlockEntity() && !current.is(target.getBlock()))
                    Clearable.tryClear(level.getBlockEntity(cursor));
                level.setBlock(cursor, target, RESTORE_FLAGS);
                touched = true;
                if (needsNeighbourUpdate(target))
                    neighbourUpdates.add(position);
            }
            CompoundTag saved = changes.blockEntities.get(position);
            if (saved != null)
                restoreBlockEntity(target, saved);
            data.removeBlock(position);
            session.blockRestored();
        } catch (Exception ex) {
            failed = true;
            LOGGER.warn("[DimensionReset] Falha ao restaurar o bloco {} em {}; continua pendente.", cursor.immutable(), dimension(), ex);
        }
    }

    private void restoreBlockEntity(BlockState state, CompoundTag saved) {
        BlockEntity blockEntity = level.getBlockEntity(cursor);
        if (blockEntity == null)
            return;
        blockEntity.load(saved);
        blockEntity.setChanged();
        level.sendBlockUpdated(cursor, state, state, Block.UPDATE_ALL);
    }

    private void settle() {
        for (long position : neighbourUpdates.toLongArray()) {
            cursor.set(position);
            level.updateNeighborsAt(cursor, level.getBlockState(cursor).getBlock());
        }
        BoundingBox area = new BoundingBox(pos.getMinBlockX(), level.getMinBuildHeight(), pos.getMinBlockZ(),
                pos.getMaxBlockX(), level.getMaxBuildHeight() - 1, pos.getMaxBlockZ());
        level.getBlockTicks().clearArea(area);
        level.getFluidTicks().clearArea(area);
    }

    private Result restoreEntities(SelectiveResetSession.Budget budget) {
        DimensionBaselineData.Chunk changes = data.chunk(key);
        if (changes == null || !changes.hasEntityWork())
            return outcome();
        if (session.entitiesBlocked(key))
            return Result.DEFERRED;
        if (!level.areEntitiesLoaded(key))
            return await("as entidades");
        if (respawns == null) {
            sweep(changes);
            respawns = new ArrayDeque<>(changes.removed.keySet());
        }
        while (!respawns.isEmpty()) {
            if (budget.exhausted())
                return Result.OUT_OF_TIME;
            respawn(changes, respawns.poll());
        }
        return outcome();
    }

    private void sweep(DimensionBaselineData.Chunk changes) {
        for (UUID id : List.copyOf(changes.spawned)) {
            Entity entity = level.getEntity(id);
            if (entity != null) {
                long current = entity.chunkPosition().toLong();
                if (current != key && session.isProtected(current)) {
                    data.trackSpawn(current, id);
                    continue;
                }
            }
            if (entity == null || discard(entity))
                data.forgetSpawn(id);
        }
        AABB area = new AABB(pos.getMinBlockX(), level.getMinBuildHeight(), pos.getMinBlockZ(),
                pos.getMaxBlockX() + 1, level.getMaxBuildHeight(), pos.getMaxBlockZ() + 1);
        for (Entity stray : level.getEntities((Entity) null, area, candidate -> candidate.chunkPosition().equals(pos)
                && (DimensionTracker.isDrop(candidate) || data.isSpawn(candidate.getUUID())))) {
            if (discard(stray))
                data.forgetSpawn(stray.getUUID());
        }
        data.clearDrops(key);
    }

    private boolean discard(Entity entity) {
        try {
            entity.discard();
            return true;
        } catch (Exception ex) {
            failed = true;
            LOGGER.warn("[DimensionReset] Falha ao remover a entidade {} em {}.", entity.getUUID(), dimension(), ex);
            return false;
        }
    }

    private void respawn(DimensionBaselineData.Chunk changes, UUID id) {
        CompoundTag saved = changes.removed.get(id);
        if (saved == null)
            return;
        try {
            Entity live = level.getEntity(id);
            if (live != null && data.isSpawn(id)) {
                live.discard();
                data.forgetSpawn(id);
                live = null;
            }
            discardElsewhere(id);
            if (live == null)
                EntityType.loadEntityRecursive(saved.copy(), level, this::spawn);
            data.forgetSpawn(id);
            data.forgetRemoved(key, id);
        } catch (Exception ex) {
            failed = true;
            LOGGER.warn("[DimensionReset] Falha ao recriar a entidade {} em {}; continua pendente.", id, dimension(), ex);
        }
    }

    private Entity spawn(Entity entity) {
        if (!level.addFreshEntity(entity)) {
            LOGGER.warn("[DimensionReset] O jogo recusou a recriação de {} em {}.", entity.getUUID(), dimension());
            return null;
        }
        session.entityRestored();
        return entity;
    }

    private void discardElsewhere(UUID id) {
        for (ServerLevel other : level.getServer().getAllLevels()) {
            Entity traveller = other == level ? null : other.getEntity(id);
            if (traveller != null && !(traveller instanceof Player))
                traveller.discard();
        }
    }

    private Result await(String what) {
        if (session.ticks() < deadline)
            return Result.WAITING;
        LOGGER.warn("[DimensionReset] Tempo esgotado ({} ticks) esperando {} {} em {}; fica pendente.",
                MAX_WAIT_TICKS, what, pos, dimension());
        return Result.FAILED;
    }

    private Result outcome() {
        return failed ? Result.FAILED : Result.DONE;
    }

    private ResourceLocation dimension() {
        return level.dimension().location();
    }

    enum Result {WAITING, OUT_OF_TIME, DONE, DEFERRED, FAILED}
}
