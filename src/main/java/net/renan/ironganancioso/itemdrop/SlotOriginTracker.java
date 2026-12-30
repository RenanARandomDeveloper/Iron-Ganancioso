package net.renan.ironganancioso.itemdrop;

import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.renan.ironganancioso.itemdrop.SlotTracker.Held;
import net.renan.ironganancioso.itemdrop.SlotTracker.PendingDrop;

import java.util.*;

final class SlotOriginTracker {
    private static final int FLOATING_TTL = 600;
    private static final int PENDING_TTL = 20;
    private static final int RESYNC_DELAY = 3;
    private static final Map<UUID, SlotTracker> TRACKERS = new HashMap<>();

    private SlotOriginTracker() {
    }

    static void remove(UUID playerId) {
        TRACKERS.remove(playerId);
    }

    static void clear() {
        TRACKERS.clear();
    }

    static void tick(ServerPlayer player) {
        Inventory inv = player.getInventory();
        SlotTracker tracker = TRACKERS.computeIfAbsent(player.getUUID(), id -> new SlotTracker(inv.getContainerSize()));
        boolean creative = player.isCreative();
        ItemStack carried = player.containerMenu.getCarried();

        if (carried.isEmpty())
            tracker.carriedOrigin = -1;

        List<Held> losses = creative ? new ArrayList<>() : List.of();
        List<ItemStack> gains = creative ? new ArrayList<>() : List.of();

        int size = Math.min(tracker.snapshot.length, inv.getContainerSize());
        for (int i = 0; i < size; i++) {
            ItemStack current = inv.getItem(i);
            ItemStack before = tracker.snapshot[i];

            if (!carried.isEmpty() && lost(before, current) > 0 && ItemStack.isSameItemSameTags(before, carried))
                tracker.carriedOrigin = i;

            if (ItemStack.matches(before, current))
                continue;

            if (creative) {
                int lost = lost(before, current);
                if (lost > 0)
                    losses.add(new Held(i, before.copyWithCount(lost), player.tickCount));
                int gained = lost(current, before);
                if (gained > 0)
                    gains.add(current.copyWithCount(gained));
            }

            tracker.snapshot[i] = current.copy();
        }

        if (creative) {
            trackCreative(player, tracker, losses, gains);
        } else {
            tracker.floating.clear();
            tracker.pending.clear();
        }
    }

    private static void trackCreative(ServerPlayer player, SlotTracker tracker, List<Held> losses, List<ItemStack> gains) {
        Inventory inv = player.getInventory();
        int now = player.tickCount;

        tracker.floating.removeIf(h -> now - h.tick() > FLOATING_TTL);
        tracker.pending.removeIf(p -> now - p.tick > PENDING_TTL);

        Set<Integer> reverted = new HashSet<>();
        for (PendingDrop pending : tracker.pending) {
            for (Map.Entry<Integer, ItemStack> entry : pending.before.entrySet()) {
                int slot = entry.getKey();
                if (slot < 0 || slot >= inv.getContainerSize())
                    continue;

                ItemStack before = entry.getValue();
                ItemStack current = inv.getItem(slot);
                boolean sameOrEmpty = current.isEmpty() || ItemStack.isSameItemSameTags(current, before);
                int have = current.isEmpty() ? 0 : current.getCount();

                if (sameOrEmpty && before.getCount() - have >= pending.stack.getCount()) {
                    inv.setItem(slot, before.copy());
                    tracker.snapshot[slot] = before.copy();
                    reverted.add(slot);
                    pending.resolved = true;
                }
            }
        }

        for (PendingDrop pending : tracker.pending) {
            if (!pending.resolved && !pending.resynced && now - pending.tick >= RESYNC_DELAY) {
                pending.resynced = true;
                resyncSlots(player, pending.before.keySet());
            }
        }
        losses.removeIf(loss -> reverted.contains(loss.slot()));

        for (ItemStack gain : gains)
            if (!removeFirst(losses, gain))
                removeFirst(tracker.floating, gain);
        tracker.floating.addAll(losses);
    }

    private static boolean removeFirst(List<Held> list, ItemStack stack) {
        for (Iterator<Held> it = list.iterator(); it.hasNext(); ) {
            if (ItemStack.isSameItemSameTags(it.next().stack(), stack)) {
                it.remove();
                return true;
            }
        }
        return false;
    }

    private static void resyncSlots(ServerPlayer player, Iterable<Integer> inventorySlots) {
        Inventory inv = player.getInventory();
        for (int invSlot : inventorySlots) {
            for (Slot slot : player.inventoryMenu.slots) {
                if (slot.container == inv && slot.getContainerSlot() == invSlot) {
                    player.connection.send(new ClientboundContainerSetSlotPacket(
                            player.inventoryMenu.containerId,
                            player.inventoryMenu.incrementStateId(),
                            slot.index,
                            inv.getItem(invSlot).copy()));
                    break;
                }
            }
        }
    }

    static void addPending(ServerPlayer player, ItemStack dropped) {
        SlotTracker tracker = TRACKERS.get(player.getUUID());
        if (tracker == null)
            return;
        Inventory inv = player.getInventory();
        Map<Integer, ItemStack> before = new HashMap<>();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (!stack.isEmpty() && ItemStack.isSameItemSameTags(stack, dropped))
                before.put(i, stack.copy());
        }
        tracker.pending.add(new PendingDrop(dropped.copy(), player.tickCount, before));
    }

    static int findOriginSlot(ServerPlayer player, ItemStack dropped) {
        SlotTracker tracker = TRACKERS.get(player.getUUID());
        if (tracker == null)
            return -1;

        Inventory inv = player.getInventory();
        int size = Math.min(tracker.snapshot.length, inv.getContainerSize());

        int selected = inv.selected;
        if (selected >= 0 && selected < size && matchesLoss(tracker, inv, selected, dropped))
            return selected;

        for (int i = 0; i < size; i++) {
            if (matchesLoss(tracker, inv, i, dropped))
                return i;
        }

        int origin = tracker.carriedOrigin;
        if (origin >= 0 && origin < size
                && ItemStack.isSameItemSameTags(player.containerMenu.getCarried(), dropped))
            return origin;

        if (player.isCreative()) {
            for (int k = tracker.floating.size() - 1; k >= 0; k--) {
                Held held = tracker.floating.get(k);
                if (held.stack().getCount() >= dropped.getCount() && ItemStack.isSameItemSameTags(held.stack(), dropped)) {
                    held.stack().shrink(dropped.getCount());
                    if (held.stack().isEmpty())
                        tracker.floating.remove(k);
                    return held.slot();
                }
            }
        }

        return -1;
    }

    private static boolean matchesLoss(SlotTracker tracker, Inventory inv, int slot, ItemStack dropped) {
        ItemStack before = tracker.snapshot[slot];
        return lost(before, inv.getItem(slot)) > 0 && ItemStack.isSameItemSameTags(before, dropped);
    }

    private static int lost(ItemStack before, ItemStack now) {
        if (before.isEmpty())
            return 0;
        return ItemStack.isSameItemSameTags(before, now)
                ? Math.max(0, before.getCount() - now.getCount())
                : before.getCount();
    }
}
