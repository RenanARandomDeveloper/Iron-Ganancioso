package net.renan.ironganancioso.dimensions;

import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.*;

import static net.renan.ironganancioso.Ironganancioso.LOGGER;

final class ResetConfig extends SavedData {
    private static final String DATA_NAME = "ironganancioso_managed_dimensions";
    private static final List<String> DEFAULT_DIMENSIONS = List.of(
            "citydimensions:culling_games_shin_juku",
            "citydimensions:school",
            "citydimensions:shibuya",
            "ironmercenrio:modulo");
    private final Set<ResourceKey<Level>> dimensions = new LinkedHashSet<>();
    private final Set<ResourceKey<Level>> dimensionsView = Collections.unmodifiableSet(dimensions);
    private final Map<Setting, Integer> settings = new EnumMap<>(Setting.class);
    private boolean enabled = true;
    private RestorationMode mode = RestorationMode.EMPTY_DIMENSION;

    static ResetConfig get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(ResetConfig::load, ResetConfig::createDefault, DATA_NAME);
    }

    private static ResetConfig createDefault() {
        ResetConfig config = new ResetConfig();
        DEFAULT_DIMENSIONS.forEach(config::addParsed);
        config.setDirty();
        return config;
    }

    private static ResetConfig load(CompoundTag tag) {
        ResetConfig config = new ResetConfig();
        if (tag.getBoolean("Configured"))
            tag.getList("ManagedDimensions", Tag.TAG_STRING).forEach(entry -> config.addParsed(entry.getAsString()));
        else
            DEFAULT_DIMENSIONS.forEach(config::addParsed);

        config.enabled = !tag.contains("RestorationEnabled") || tag.getBoolean("RestorationEnabled");
        config.mode = RestorationMode.byId(tag.getInt("RestorationMode"));
        for (Setting setting : Setting.values())
            if (tag.contains(setting.tag))
                config.settings.put(setting,
                        Mth.clamp((int) (tag.getLong(setting.tag) / setting.scale), setting.min, setting.max));
        return config;
    }

    private void addParsed(String raw) {
        ResourceLocation id = ResourceLocation.tryParse(raw);
        if (id == null)
            LOGGER.warn("[DimensionReset] Dimensão gerenciada inválida ignorada: '{}'", raw);
        else
            dimensions.add(ResourceKey.create(Registries.DIMENSION, id));
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        dimensions.forEach(key -> list.add(StringTag.valueOf(key.location().toString())));
        tag.put("ManagedDimensions", list);
        tag.putBoolean("Configured", true);
        tag.putBoolean("RestorationEnabled", enabled);
        tag.putInt("RestorationMode", mode.ordinal());
        for (Setting setting : Setting.values())
            tag.putLong(setting.tag, value(setting) * setting.scale);
        return tag;
    }

    Set<ResourceKey<Level>> dimensions() {
        return dimensionsView;
    }

    boolean add(ResourceKey<Level> key) {
        if (key == Level.OVERWORLD || !dimensions.add(key))
            return false;
        setDirty();
        return true;
    }

    void remove(ResourceKey<Level> key) {
        if (dimensions.remove(key))
            setDirty();
    }

    boolean enabled() {
        return enabled;
    }

    void setEnabled(boolean value) {
        enabled = value;
        setDirty();
    }

    RestorationMode mode() {
        return mode;
    }

    void setMode(RestorationMode value) {
        mode = value;
        setDirty();
    }

    int value(Setting setting) {
        return settings.getOrDefault(setting, setting.initial);
    }

    void set(Setting setting, int value) {
        settings.put(setting, Mth.clamp(value, setting.min, setting.max));
        setDirty();
    }

    enum Setting {
        BUDGET_MILLIS("RestorationBudgetNanos", 1_000_000L, 1, 25, 5),
        RADIUS("ProximityRadiusBlocks", 1L, 8, 256, 50),
        SCAN_SECONDS("ScanIntervalSeconds", 1L, 1, 300, 5);

        final int min, max;
        private final String tag;
        private final long scale;
        private final int initial;

        Setting(String tag, long scale, int min, int max, int initial) {
            this.tag = tag;
            this.scale = scale;
            this.min = min;
            this.max = max;
            this.initial = initial;
        }
    }
}
