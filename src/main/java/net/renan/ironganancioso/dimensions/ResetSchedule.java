package net.renan.ironganancioso.dimensions;

import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.BossEvent;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.renan.ironganancioso.core.TimeFormatUtil;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class ResetSchedule extends SavedData {
    static final int MIN_SECONDS = 10;
    static final int MAX_SECONDS = 30 * 86_400;
    private static final int WARNING_SECONDS = 60;
    private static final String DATA_NAME = "ironganancioso_reset_schedule";
    private static final String TAG_TIMERS = "Timers";

    private final Map<ResourceKey<Level>, Timer> timers = new HashMap<>();
    private final Map<ResourceKey<Level>, ServerBossEvent> bars = new HashMap<>();

    static ResetSchedule get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(ResetSchedule::load, ResetSchedule::new, DATA_NAME);
    }

    private static ResetSchedule load(CompoundTag tag) {
        ResetSchedule schedule = new ResetSchedule();
        for (Tag entry : tag.getList(TAG_TIMERS, Tag.TAG_COMPOUND)) {
            CompoundTag saved = (CompoundTag) entry;
            ResourceLocation id = ResourceLocation.tryParse(saved.getString("Dimension"));
            if (id != null)
                schedule.timers.put(ResourceKey.create(Registries.DIMENSION, id),
                        new Timer(saved.getInt("Left"), saved.getInt("Total"), saved.getBoolean("Repeat")));
        }
        return schedule;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        timers.forEach((key, timer) -> {
            CompoundTag saved = new CompoundTag();
            saved.putString("Dimension", key.location().toString());
            saved.putInt("Left", timer.left());
            saved.putInt("Total", timer.total());
            saved.putBoolean("Repeat", timer.repeat());
            list.add(saved);
        });
        tag.put(TAG_TIMERS, list);
        return tag;
    }

    void set(ResourceKey<Level> key, int seconds, boolean repeat) {
        hide(key);
        timers.put(key, new Timer(seconds, seconds, repeat));
        setDirty();
    }

    boolean cancel(ResourceKey<Level> key) {
        hide(key);
        if (timers.remove(key) == null)
            return false;
        setDirty();
        return true;
    }

    String describe(ResourceKey<Level> key) {
        Timer timer = timers.get(key);
        if (timer == null)
            return "";
        return " • próximo reinício em " + TimeFormatUtil.format(timer.left())
                + (timer.repeat() ? " (a cada " + TimeFormatUtil.format(timer.total()) + ")" : "");
    }

    void tickSecond(MinecraftServer server) {
        if (timers.isEmpty())
            return;
        timers.entrySet().removeIf(entry -> advance(server, entry));
        setDirty();
    }

    void hideAll() {
        bars.values().forEach(ServerBossEvent::removeAllPlayers);
        bars.clear();
    }

    private boolean advance(MinecraftServer server, Map.Entry<ResourceKey<Level>, Timer> entry) {
        ResourceKey<Level> key = entry.getKey();
        Timer timer = entry.getValue();
        ServerLevel level = server.getLevel(key);
        if (level == null)
            return false;

        int left = timer.left() - 1;
        if (left > 0) {
            entry.setValue(new Timer(left, timer.total(), timer.repeat()));
            warn(key, level, left, timer.total());
            return false;
        }
        if (DimensionBaselineData.get(level).hasPendingWork()
                && DimensionResetManager.forceReset(server, key) == ResetResult.BUSY)
            return false;

        hide(key);
        if (!timer.repeat())
            return true;
        entry.setValue(new Timer(timer.total(), timer.total(), true));
        return false;
    }

    private void warn(ResourceKey<Level> key, ServerLevel level, int left, int total) {
        int window = Math.min(WARNING_SECONDS, total);
        if (left > window || !DimensionBaselineData.get(level).hasPendingWork()) {
            hide(key);
            return;
        }
        ServerBossEvent bar = bars.computeIfAbsent(key, ignored -> new ServerBossEvent(
                Component.empty(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS));
        bar.setName(Component.literal("§c⚠ Esta dimensão vai reiniciar em " + left + "s"));
        bar.setProgress(left / (float) window);
        List.copyOf(bar.getPlayers()).stream()
                .filter(player -> player.serverLevel() != level)
                .forEach(bar::removePlayer);
        level.players().forEach(bar::addPlayer);
    }

    private void hide(ResourceKey<Level> key) {
        ServerBossEvent bar = bars.remove(key);
        if (bar != null)
            bar.removeAllPlayers();
    }

    private record Timer(int left, int total, boolean repeat) {
    }
}
