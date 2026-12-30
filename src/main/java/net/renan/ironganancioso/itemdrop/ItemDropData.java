package net.renan.ironganancioso.itemdrop;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.renan.ironganancioso.core.ItemStacks;
import net.renan.ironganancioso.core.RuleData;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class ItemDropData extends RuleData {
    private static final String NAME = "ironganancioso_nodropitens";
    private static final String TAG_WAITING = "waiting";

    final Map<UUID, List<ItemStack>> waiting = new HashMap<>();

    static ItemDropData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(ItemDropData::load, ItemDropData::new, NAME);
    }

    private static ItemDropData load(CompoundTag tag) {
        ItemDropData data = new ItemDropData();
        data.read(tag);
        return data;
    }

    @Override
    protected void read(CompoundTag tag) {
        super.read(tag);
        CompoundTag saved = tag.getCompound(TAG_WAITING);
        for (String key : saved.getAllKeys()) {
            try {
                UUID id = UUID.fromString(key);
                List<ItemStack> stacks = ItemStacks.load(saved, key);
                if (!stacks.isEmpty())
                    waiting.put(id, stacks);
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        super.save(tag);
        CompoundTag saved = new CompoundTag();
        waiting.forEach((id, stacks) -> {
            if (!stacks.isEmpty())
                saved.put(id.toString(), ItemStacks.save(stacks));
        });
        tag.put(TAG_WAITING, saved);
        return tag;
    }
}
