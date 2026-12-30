package net.renan.ironganancioso.cleaner;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.fml.loading.FMLPaths;
import net.renan.ironganancioso.core.ItemStacks;
import net.renan.ironganancioso.core.RuleData;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Objects;

import static net.renan.ironganancioso.Ironganancioso.LOGGER;

public final class CleanerData extends RuleData {
    static final int MAX_TIMER_SECONDS = 86_400;
    private static final String NAME = "ironganancioso_cleaner";
    private static final String TAG_TIMER = "timerSeconds";
    private static final int DEFAULT_TIMER_SECONDS = 300;
    private static final int GLOW_TICKS = 100;
    private static final String TAG_BIN = "bin";
    private static final int BIN_SIZE = 54;
    private static final List<String> LEGACY_FILES =
            List.of("iron_ganancioso_dropped_items_cleaner.json", "ironmercenrio_droppeditemscleaner.json");

    final Deque<ItemStack> bin = new ArrayDeque<>();
    private int timerSeconds;

    static CleanerData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(CleanerData::load, CleanerData::create, NAME);
    }

    public static boolean expire(ItemEntity item) {
        MinecraftServer server = item.level().getServer();
        if (server == null)
            return false;
        CleanerData data = get(server);
        int left = data.timerSeconds * 20 - item.tickCount;
        if (left > GLOW_TICKS || !data.covers(item.level()) || data.exempts(item.getItem()))
            return false;
        if (left > 0) {
            item.setGlowingTag(true);
            return false;
        }
        data.trash(item);
        return true;
    }

    static int sweep(MinecraftServer server) {
        CleanerData data = get(server);
        int removed = 0;
        for (ServerLevel level : server.getAllLevels()) {
            if (!data.scope().covers(level))
                continue;
            for (ItemEntity item : level.getEntities(EntityType.ITEM, found -> !data.exempts(found.getItem()))) {
                data.trash(item);
                removed++;
            }
        }
        return removed;
    }

    private static CleanerData load(CompoundTag tag) {
        CleanerData data = new CleanerData();
        data.read(tag);
        return data;
    }

    private static CleanerData create() {
        CleanerData data = new CleanerData();
        data.timerSeconds = DEFAULT_TIMER_SECONDS;
        LEGACY_FILES.stream()
                .map(FMLPaths.CONFIGDIR.get()::resolve)
                .filter(Files::exists)
                .findFirst()
                .ifPresent(data::importJson);
        return data;
    }

    boolean keeps(ItemEntity item) {
        return covers(item.level()) && (exempts(item.getItem()) || item.tickCount < timerSeconds * 20)
                && !neverPickable(item);
    }

    private static boolean neverPickable(ItemEntity item) {
        return item.saveWithoutId(new CompoundTag()).getShort("PickupDelay") == Short.MAX_VALUE;
    }

    private boolean covers(Level level) {
        return isEnabled() && scope().covers(level);
    }

    private void trash(ItemEntity item) {
        if (!item.getItem().isEmpty() && !neverPickable(item)) {
            bin.addFirst(item.getItem().copy());
            if (bin.size() > BIN_SIZE)
                bin.removeLast();
            setDirty();
        }
        item.discard();
    }

    int timerSeconds() {
        return timerSeconds;
    }

    void setTimerSeconds(int seconds) {
        timerSeconds = Mth.clamp(seconds, 0, MAX_TIMER_SECONDS);
        setDirty();
    }

    @Override
    protected void read(CompoundTag tag) {
        super.read(tag);
        timerSeconds = Mth.clamp(tag.getInt(TAG_TIMER), 0, MAX_TIMER_SECONDS);
        bin.clear();
        bin.addAll(ItemStacks.load(tag, TAG_BIN));
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        super.save(tag);
        tag.putInt(TAG_TIMER, timerSeconds);
        tag.put(TAG_BIN, ItemStacks.save(bin));
        return tag;
    }

    private void importJson(Path path) {
        try (Reader reader = Files.newBufferedReader(path)) {
            Legacy legacy = new Gson().fromJson(reader, Legacy.class);
            if (legacy == null)
                return;
            setEnabled(legacy.enabled);
            setTimerSeconds(legacy.timerSeconds);
            exceptions().load(legacy.exceptions.stream().filter(Objects::nonNull));
            scope().load(legacy.scope.stream().filter(Objects::nonNull));
        } catch (IOException | JsonParseException e) {
            setEnabled(false);
            LOGGER.error("Falha ao importar {}; limpeza de itens desativada (reative pelo menu).", path, e);
        }
    }

    private static final class Legacy {
        boolean enabled = true;
        int timerSeconds;
        List<String> exceptions = List.of();
        List<String> scope = List.of();
    }
}
