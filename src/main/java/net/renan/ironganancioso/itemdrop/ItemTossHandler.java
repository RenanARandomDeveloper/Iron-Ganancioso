package net.renan.ironganancioso.itemdrop;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.item.ItemTossEvent;

final class ItemTossHandler {
    private ItemTossHandler() {
    }

    static void handle(ItemTossEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player) || player instanceof FakePlayer || player.isDeadOrDying())
            return;
        ItemDropData data = ItemDropData.get(player.server);
        ItemStack stack = event.getEntity().getItem();
        if (!data.appliesTo(player, "drop") || data.exempts(stack))
            return;

        event.setCanceled(true);
        ItemStack dropped = stack.copy();
        if (player.hasDisconnected()) {
            WaitingList.enqueue(player.server, player.getUUID(), dropped);
            return;
        }
        int originSlot = SlotOriginTracker.findOriginSlot(player, dropped);
        if (originSlot < 0 && player.isCreative())
            SlotOriginTracker.addPending(player, dropped);
        else
            returnToInventory(player, dropped, originSlot);
    }

    private static void returnToInventory(ServerPlayer player, ItemStack dropped, int originSlot) {
        Inventory inv = player.getInventory();
        if (originSlot >= 0 && originSlot < inv.getContainerSize() && InventoryInserter.into(inv, originSlot, dropped))
            return;
        if (inv.getItem(inv.selected).isEmpty() && InventoryInserter.into(inv, inv.selected, dropped))
            return;
        if (!InventoryInserter.insert(inv, dropped))
            WaitingList.add(player, dropped);
    }
}
