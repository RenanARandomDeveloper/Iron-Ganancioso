package net.renan.ironganancioso.itemdrop;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.stream.IntStream;

final class InventoryInserter {
    private static final int[] SLOTS = IntStream.concat(
            IntStream.range(0, Inventory.INVENTORY_SIZE), IntStream.of(Inventory.SLOT_OFFHAND)).toArray();

    private InventoryInserter() {
    }

    static boolean into(Inventory inv, int slot, ItemStack stack) {
        ItemStack current = inv.getItem(slot);
        if (current.isEmpty()) {
            inv.setItem(slot, stack.split(stack.getMaxStackSize()));
        } else if (ItemStack.isSameItemSameTags(current, stack)) {
            int move = Math.min(current.getMaxStackSize() - current.getCount(), stack.getCount());
            if (move > 0) {
                current.grow(move);
                stack.shrink(move);
            }
        }
        return stack.isEmpty();
    }

    static boolean insert(Inventory inv, ItemStack stack) {
        if (stack.isEmpty())
            return true;
        for (int slot : SLOTS)
            if (!inv.getItem(slot).isEmpty() && into(inv, slot, stack))
                return true;
        for (int slot : SLOTS)
            if (inv.getItem(slot).isEmpty() && into(inv, slot, stack))
                return true;
        return false;
    }
}
