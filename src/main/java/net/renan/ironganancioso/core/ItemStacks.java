package net.renan.ironganancioso.core;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

public final class ItemStacks {
    private ItemStacks() {
    }

    public static ListTag save(Collection<ItemStack> stacks) {
        return stacks.stream()
                .<Tag>map(stack -> stack.save(new CompoundTag()))
                .collect(Collectors.toCollection(ListTag::new));
    }

    public static List<ItemStack> load(CompoundTag tag, String key) {
        return tag.getList(key, Tag.TAG_COMPOUND).stream()
                .map(entry -> ItemStack.of((CompoundTag) entry))
                .filter(stack -> !stack.isEmpty())
                .collect(Collectors.toCollection(ArrayList::new));
    }
}
