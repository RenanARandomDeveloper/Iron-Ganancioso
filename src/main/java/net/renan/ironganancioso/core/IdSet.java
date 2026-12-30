package net.renan.ironganancioso.core;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import java.util.*;
import java.util.stream.Stream;

public final class IdSet {
    private final Set<ResourceLocation> ids = new TreeSet<>();
    private final Runnable onChange;

    public IdSet(Runnable onChange) {
        this.onChange = onChange;
    }

    public boolean add(ResourceLocation id) {
        return changed(ids.add(id));
    }

    public boolean remove(ResourceLocation id) {
        return changed(ids.remove(id));
    }

    public int clear() {
        int size = ids.size();
        ids.clear();
        changed(size > 0);
        return size;
    }

    public void load(Stream<String> raw) {
        ids.clear();
        raw.map(ResourceLocation::tryParse).filter(Objects::nonNull).forEach(ids::add);
    }

    public boolean contains(ResourceLocation id) {
        return id != null && ids.contains(id);
    }

    public boolean covers(Level level) {
        return ids.isEmpty() || ids.contains(level.dimension().location());
    }

    public Set<ResourceLocation> view() {
        return Collections.unmodifiableSet(ids);
    }

    public List<String> strings() {
        return ids.stream().map(ResourceLocation::toString).toList();
    }

    private boolean changed(boolean changed) {
        if (changed)
            onChange.run();
        return changed;
    }
}
