package net.renan.ironganancioso.itemdrop;

import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

final class SlotTracker {
    final ItemStack[] snapshot;
    final List<Held> floating = new ArrayList<>();
    final List<PendingDrop> pending = new ArrayList<>();
    int carriedOrigin = -1;

    SlotTracker(int size) {
        this.snapshot = new ItemStack[size];
        Arrays.fill(this.snapshot, ItemStack.EMPTY);
    }

    record Held(int slot, ItemStack stack, int tick) {
    }

    static final class PendingDrop {
        final ItemStack stack;
        final int tick;
        final Map<Integer, ItemStack> before;
        boolean resolved;
        boolean resynced;

        PendingDrop(ItemStack stack, int tick, Map<Integer, ItemStack> before) {
            this.stack = stack;
            this.tick = tick;
            this.before = before;
        }
    }
}
