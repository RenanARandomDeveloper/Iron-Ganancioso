package net.renan.ironganancioso.core;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Set;
import java.util.stream.Stream;

public class RuleData extends SavedData {
    public static final String BYPASS_TAG = "ig.livre";
    private static final String TAG_ENABLED = "enabled";
    private static final String TAG_EXCEPTIONS = "exceptions";
    private static final String TAG_SCOPE = "scope";

    private final IdSet exceptions = new IdSet(this::setDirty);
    private final IdSet scope = new IdSet(this::setDirty);
    private boolean enabled;

    public static RuleData get(MinecraftServer server, String name) {
        return server.overworld().getDataStorage().computeIfAbsent(tag -> {
            RuleData data = new RuleData();
            data.read(tag);
            return data;
        }, RuleData::new, name);
    }

    public static String bypassTag(String module) {
        return BYPASS_TAG + "." + module;
    }

    private static Stream<String> strings(CompoundTag tag, String key) {
        return tag.getList(key, Tag.TAG_STRING).stream().map(Tag::getAsString);
    }

    private static ListTag toList(IdSet set) {
        ListTag list = new ListTag();
        set.strings().forEach(id -> list.add(StringTag.valueOf(id)));
        return list;
    }

    protected void read(CompoundTag tag) {
        enabled = tag.getBoolean(TAG_ENABLED);
        exceptions.load(strings(tag, TAG_EXCEPTIONS));
        scope.load(strings(tag, TAG_SCOPE));
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putBoolean(TAG_ENABLED, enabled);
        tag.put(TAG_EXCEPTIONS, toList(exceptions));
        tag.put(TAG_SCOPE, toList(scope));
        return tag;
    }

    public final boolean isEnabled() {
        return enabled;
    }

    public final void setEnabled(boolean value) {
        enabled = value;
        setDirty();
    }

    public final IdSet exceptions() {
        return exceptions;
    }

    public final IdSet scope() {
        return scope;
    }

    public final boolean exempts(ItemStack stack) {
        return exceptions.contains(ForgeRegistries.ITEMS.getKey(stack.getItem()));
    }

    public final boolean appliesTo(Entity entity, String module) {
        Set<String> tags = entity.getTags();
        return enabled && scope.covers(entity.level())
                && !tags.contains(BYPASS_TAG) && !tags.contains(bypassTag(module));
    }
}
