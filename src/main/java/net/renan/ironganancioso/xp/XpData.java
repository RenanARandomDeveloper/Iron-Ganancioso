package net.renan.ironganancioso.xp;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.renan.ironganancioso.xp.item.XpMultiplierItem;

import java.util.*;

final class XpData extends SavedData {
    private static final String DATA_NAME = "iron_ganancioso_double_xp";
    private static final String TAG_ENABLED = "Enabled";
    private static final String TAG_LEGACY_GLOBAL = "Global";
    private static final String TAG_GLOBAL_TICKS = "GlobalTicks";
    private static final String TAG_GLOBAL_PERCENT = "GlobalPercent";
    private static final String TAG_ITEM_PERCENT = "ItemPercent";
    private static final String TAG_ITEM_SECONDS = "ItemSeconds";
    private static final String TAG_PLAYERS = "Players";
    private static final String TAG_ID = "Id";
    private static final String TAG_PERCENT = "Percent";
    private static final String TAG_TICKS = "Ticks";
    private static final String TAG_CYCLE = "Cycle";

    final Map<UUID, NavigableMap<Integer, Long>> boosts = new HashMap<>();
    boolean enabled = true;
    int globalPercent = XpBoost.DEFAULT_PERCENT;
    long globalTicks;
    int itemPercent = XpBoost.DEFAULT_PERCENT;
    int itemSeconds = XpMultiplierItem.DEFAULT_SECONDS;
    Cycle cycle;

    static XpData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(XpData::load, XpData::new, DATA_NAME);
    }

    private static XpData load(CompoundTag tag) {
        XpData data = new XpData();
        if (tag.contains(TAG_ENABLED))
            data.enabled = tag.getBoolean(TAG_ENABLED);
        data.globalTicks = tag.contains(TAG_GLOBAL_TICKS) ? tag.getLong(TAG_GLOBAL_TICKS)
                : tag.getBoolean(TAG_LEGACY_GLOBAL) ? XpBoost.INFINITE : 0L;
        if (tag.contains(TAG_GLOBAL_PERCENT))
            data.globalPercent = tag.getInt(TAG_GLOBAL_PERCENT);
        if (tag.contains(TAG_ITEM_PERCENT)) {
            data.itemPercent = tag.getInt(TAG_ITEM_PERCENT);
            data.itemSeconds = tag.getInt(TAG_ITEM_SECONDS);
        }

        if (tag.contains(TAG_CYCLE))
            data.cycle = Cycle.load(tag.getCompound(TAG_CYCLE));

        for (Tag raw : tag.getList(TAG_PLAYERS, Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) raw;
            long ticks = entry.getLong(TAG_TICKS);
            if (!entry.hasUUID(TAG_ID) || (ticks <= 0 && ticks != XpBoost.INFINITE))
                continue;
            int percent = entry.contains(TAG_PERCENT) ? entry.getInt(TAG_PERCENT) : XpBoost.DEFAULT_PERCENT;
            data.boosts.computeIfAbsent(entry.getUUID(TAG_ID), id -> new TreeMap<>()).put(percent, ticks);
        }
        return data;
    }

    int globalActivePercent() {
        return globalTicks != 0 ? globalPercent : 0;
    }

    int activePercent(UUID id) {
        NavigableMap<Integer, Long> own = boosts.get(id);
        return Math.max(globalActivePercent(), own == null ? 0 : own.lastKey());
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putBoolean(TAG_ENABLED, enabled);
        tag.putLong(TAG_GLOBAL_TICKS, globalTicks);
        tag.putInt(TAG_GLOBAL_PERCENT, globalPercent);
        tag.putInt(TAG_ITEM_PERCENT, itemPercent);
        tag.putInt(TAG_ITEM_SECONDS, itemSeconds);
        ListTag list = new ListTag();
        boosts.forEach((id, own) -> own.forEach((percent, ticks) -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID(TAG_ID, id);
            entry.putInt(TAG_PERCENT, percent);
            entry.putLong(TAG_TICKS, ticks);
            list.add(entry);
        }));
        tag.put(TAG_PLAYERS, list);
        if (cycle != null)
            tag.put(TAG_CYCLE, cycle.save());
        return tag;
    }

    record Cycle(int percent, long duration, long period, long left) {
        private static Cycle load(CompoundTag tag) {
            return new Cycle(tag.getInt("Percent"), tag.getLong("Duration"), tag.getLong("Period"), tag.getLong("Left"));
        }

        private CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putInt("Percent", percent);
            tag.putLong("Duration", duration);
            tag.putLong("Period", period);
            tag.putLong("Left", left);
            return tag;
        }

        boolean due() {
            return left <= 1;
        }

        Cycle advance() {
            return new Cycle(percent, duration, period, due() ? period : left - 1);
        }
    }
}
