package net.renan.ironganancioso.dimensions;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMaps;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import it.unimi.dsi.fastutil.objects.Reference2IntLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2IntMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.*;
import java.util.function.Supplier;

import static net.renan.ironganancioso.Ironganancioso.LOGGER;

final class DimensionBaselineData extends SavedData {
    private static final String DATA_NAME = "ironganancioso_dimension_baseline";
    private static final int FORMAT_VERSION = 2;
    private static final long NO_CHUNK = Long.MIN_VALUE;

    private final Long2ObjectOpenHashMap<Chunk> chunks = new Long2ObjectOpenHashMap<>();
    private final Object2LongOpenHashMap<UUID> spawnChunks = new Object2LongOpenHashMap<>();

    private DimensionBaselineData() {
        spawnChunks.defaultReturnValue(NO_CHUNK);
    }

    static DimensionBaselineData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(DimensionBaselineData::load, DimensionBaselineData::new, DATA_NAME);
    }

    private static long chunkKey(long pos) {
        return ChunkPos.asLong(BlockPos.getX(pos) >> 4, BlockPos.getZ(pos) >> 4);
    }

    private static DimensionBaselineData load(CompoundTag tag) {
        DimensionBaselineData data = new DimensionBaselineData();
        int version = tag.getInt("Version");
        if (version != FORMAT_VERSION) {
            LOGGER.warn("[DimensionReset] Baseline com formato {} (esperado {}) ignorado.", version, FORMAT_VERSION);
            return data;
        }
        List<BlockState> palette = tag.getList("BlockPalette", Tag.TAG_COMPOUND).stream()
                .map(entry -> readState((CompoundTag) entry))
                .toList();
        for (Tag entry : tag.getList("Chunks", Tag.TAG_COMPOUND)) {
            CompoundTag chunkTag = (CompoundTag) entry;
            long key = chunkTag.getLong("Key");
            Chunk chunk = Chunk.read(chunkTag, palette);
            if (chunk.isEmpty())
                continue;
            data.chunks.put(key, chunk);
            chunk.spawned.forEach(id -> data.spawnChunks.put(id, key));
        }
        return data;
    }

    private static BlockState readState(CompoundTag entry) {
        ResourceLocation id = ResourceLocation.tryParse(entry.getString("Name"));
        if (id != null && BuiltInRegistries.BLOCK.containsKey(id))
            return NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), entry);
        LOGGER.warn("[DimensionReset] Bloco desconhecido '{}' no baseline; suas posições não serão restauradas.", entry.getString("Name"));
        return null;
    }

    boolean hasPendingWork() {
        return !chunks.isEmpty();
    }

    int pendingBlocks() {
        int total = 0;
        for (Chunk chunk : chunks.values())
            total += chunk.blocks.size();
        return total;
    }

    long[] chunkKeys() {
        return chunks.keySet().toLongArray();
    }

    Chunk chunk(long key) {
        return chunks.get(key);
    }

    private Chunk getOrCreate(long key) {
        Chunk chunk = chunks.get(key);
        if (chunk == null)
            chunks.put(key, chunk = new Chunk());
        return chunk;
    }

    void prune(long key) {
        Chunk chunk = chunks.get(key);
        if (chunk != null && chunk.isEmpty()) {
            chunks.remove(key);
            setDirty();
        }
    }

    void clear() {
        chunks.clear();
        spawnChunks.clear();
        setDirty();
    }

    boolean hasBlock(long pos) {
        Chunk chunk = chunks.get(chunkKey(pos));
        return chunk != null && chunk.blocks.containsKey(pos);
    }

    boolean recordBlock(long pos, BlockState original, BlockState next) {
        Chunk chunk = getOrCreate(chunkKey(pos));
        BlockState recorded = chunk.blocks.get(pos);
        if (recorded == null) {
            chunk.blocks.put(pos, original);
            setDirty();
            return true;
        }
        if (recorded == next && !recorded.hasBlockEntity())
            removeBlock(pos);
        return false;
    }

    void recordBlockEntity(long pos, CompoundTag tag) {
        getOrCreate(chunkKey(pos)).blockEntities.put(pos, tag);
        setDirty();
    }

    void removeBlock(long pos) {
        long key = chunkKey(pos);
        Chunk chunk = chunks.get(key);
        if (chunk == null || chunk.blocks.remove(pos) == null)
            return;
        chunk.blockEntities.remove(pos);
        setDirty();
        prune(key);
    }

    void flagDrops(long key) {
        Chunk chunk = getOrCreate(key);
        if (!chunk.drops) {
            chunk.drops = true;
            setDirty();
        }
    }

    void clearDrops(long key) {
        Chunk chunk = chunks.get(key);
        if (chunk == null || !chunk.drops)
            return;
        chunk.drops = false;
        setDirty();
        prune(key);
    }

    boolean isSpawn(UUID id) {
        return spawnChunks.containsKey(id);
    }

    void trackSpawn(long key, UUID id) {
        long previous = spawnChunks.put(id, key);
        if (previous == key)
            return;
        if (previous != NO_CHUNK)
            detachSpawn(previous, id);
        getOrCreate(key).spawned.add(id);
        setDirty();
    }

    void moveSpawn(UUID id, long key) {
        if (isSpawn(id))
            trackSpawn(key, id);
    }

    void forgetSpawn(UUID id) {
        long key = spawnChunks.removeLong(id);
        if (key == NO_CHUNK)
            return;
        detachSpawn(key, id);
        setDirty();
    }

    private void detachSpawn(long key, UUID id) {
        Chunk chunk = chunks.get(key);
        if (chunk != null && chunk.spawned.remove(id))
            prune(key);
    }

    void recordRemoved(long key, UUID id, Supplier<CompoundTag> snapshot) {
        Map<UUID, CompoundTag> removed = getOrCreate(key).removed;
        if (!removed.containsKey(id)) {
            removed.put(id, snapshot.get());
            setDirty();
        }
    }

    void forgetRemoved(long key, UUID id) {
        Chunk chunk = chunks.get(key);
        if (chunk != null && chunk.removed.remove(id) != null) {
            setDirty();
            prune(key);
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        Reference2IntMap<BlockState> palette = new Reference2IntLinkedOpenHashMap<>();
        palette.defaultReturnValue(-1);
        ListTag chunkList = new ListTag();
        for (Long2ObjectMap.Entry<Chunk> entry : chunks.long2ObjectEntrySet()) {
            CompoundTag chunkTag = entry.getValue().write(palette);
            chunkTag.putLong("Key", entry.getLongKey());
            chunkList.add(chunkTag);
        }
        ListTag paletteTag = new ListTag();
        palette.keySet().forEach(state -> paletteTag.add(NbtUtils.writeBlockState(state)));

        tag.putInt("Version", FORMAT_VERSION);
        tag.put("BlockPalette", paletteTag);
        tag.put("Chunks", chunkList);
        return tag;
    }

    static final class Chunk {
        final Long2ObjectOpenHashMap<BlockState> blocks = new Long2ObjectOpenHashMap<>(4);
        final Long2ObjectOpenHashMap<CompoundTag> blockEntities = new Long2ObjectOpenHashMap<>(0);
        final Map<UUID, CompoundTag> removed = new HashMap<>(0);
        final Set<UUID> spawned = new HashSet<>(0);
        private boolean drops;

        private static Chunk read(CompoundTag tag, List<BlockState> palette) {
            Chunk chunk = new Chunk();

            long[] positions = tag.getLongArray("BlockPositions");
            int[] states = tag.getIntArray("BlockStates");
            for (int i = 0; i < Math.min(positions.length, states.length); i++) {
                BlockState state = states[i] >= 0 && states[i] < palette.size() ? palette.get(states[i]) : null;
                if (state != null)
                    chunk.blocks.put(positions[i], state);
            }

            long[] entityPositions = tag.getLongArray("BlockEntityPositions");
            ListTag entities = tag.getList("BlockEntityEntries", Tag.TAG_COMPOUND);
            for (int i = 0; i < Math.min(entityPositions.length, entities.size()); i++)
                if (chunk.blocks.containsKey(entityPositions[i]))
                    chunk.blockEntities.put(entityPositions[i], entities.getCompound(i));

            for (Tag entry : tag.getList("Removed", Tag.TAG_COMPOUND)) {
                CompoundTag removedTag = (CompoundTag) entry;
                if (removedTag.hasUUID("Id"))
                    chunk.removed.put(removedTag.getUUID("Id"), removedTag.getCompound("Data"));
            }
            tag.getList("Extras", Tag.TAG_INT_ARRAY).forEach(id -> chunk.spawned.add(NbtUtils.loadUUID(id)));
            chunk.drops = tag.getBoolean("EntityDirty");
            return chunk;
        }

        boolean hasEntityWork() {
            return drops || !removed.isEmpty() || !spawned.isEmpty();
        }

        private boolean isEmpty() {
            return blocks.isEmpty() && !hasEntityWork();
        }

        private CompoundTag write(Reference2IntMap<BlockState> palette) {
            CompoundTag tag = new CompoundTag();

            long[] positions = new long[blocks.size()];
            int[] states = new int[positions.length];
            int index = 0;
            ObjectIterator<Long2ObjectMap.Entry<BlockState>> blockIterator = Long2ObjectMaps.fastIterator(blocks);
            while (blockIterator.hasNext()) {
                Long2ObjectMap.Entry<BlockState> entry = blockIterator.next();
                int paletteIndex = palette.getInt(entry.getValue());
                if (paletteIndex < 0) {
                    paletteIndex = palette.size();
                    palette.put(entry.getValue(), paletteIndex);
                }
                positions[index] = entry.getLongKey();
                states[index++] = paletteIndex;
            }
            tag.putLongArray("BlockPositions", positions);
            tag.putIntArray("BlockStates", states);

            long[] entityPositions = new long[blockEntities.size()];
            ListTag entities = new ListTag();
            index = 0;
            ObjectIterator<Long2ObjectMap.Entry<CompoundTag>> entityIterator = Long2ObjectMaps.fastIterator(blockEntities);
            while (entityIterator.hasNext()) {
                Long2ObjectMap.Entry<CompoundTag> entry = entityIterator.next();
                entityPositions[index++] = entry.getLongKey();
                entities.add(entry.getValue());
            }
            tag.putLongArray("BlockEntityPositions", entityPositions);
            tag.put("BlockEntityEntries", entities);

            ListTag removedList = new ListTag();
            removed.forEach((id, data) -> {
                CompoundTag entry = new CompoundTag();
                entry.putUUID("Id", id);
                entry.put("Data", data);
                removedList.add(entry);
            });
            tag.put("Removed", removedList);

            ListTag extras = new ListTag();
            spawned.forEach(id -> extras.add(NbtUtils.createUUID(id)));
            tag.put("Extras", extras);
            tag.putBoolean("EntityDirty", drops);
            return tag;
        }
    }
}
