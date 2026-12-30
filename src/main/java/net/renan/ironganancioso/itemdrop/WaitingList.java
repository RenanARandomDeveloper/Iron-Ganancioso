package net.renan.ironganancioso.itemdrop;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class WaitingList {
    private static final int CHECK_INTERVAL = 5;
    private static final int ACTIONBAR_INTERVAL = 100;

    private WaitingList() {
    }

    private static int countItems(List<ItemStack> list) {
        return list.stream().mapToInt(ItemStack::getCount).sum();
    }

    public static void deliver(MinecraftServer server, UUID playerId, ItemStack item, int amount) {
        int max = item.getMaxStackSize();
        for (int left = amount; left > 0; left -= max)
            enqueue(server, playerId, item.copyWithCount(Math.min(left, max)));

        ServerPlayer online = server.getPlayerList().getPlayer(playerId);
        if (online != null)
            online.sendSystemMessage(Component.literal("§a[Entrega] Você recebeu " + amount + "x ").append(item.getHoverName()));
    }

    static int totalCount(MinecraftServer server) {
        return ItemDropData.get(server).waiting.values().stream().mapToInt(WaitingList::countItems).sum();
    }

    static List<ItemStack> enqueue(MinecraftServer server, UUID playerId, ItemStack stack) {
        ItemDropData data = ItemDropData.get(server);
        List<ItemStack> list = data.waiting.computeIfAbsent(playerId, id -> new ArrayList<>());
        list.add(stack);
        data.setDirty();
        return list;
    }

    static void add(ServerPlayer player, ItemStack stack) {
        List<ItemStack> list = enqueue(player.server, player.getUUID(), stack);
        player.sendSystemMessage(Component.literal("Inventário cheio! Guardamos " + stack.getCount() + "x ")
                .append(stack.getHoverName())
                .append(Component.literal(". Itens esperando espaço: " + countItems(list) + "."))
                .withStyle(ChatFormatting.YELLOW));
    }

    static void process(ServerPlayer player) {
        ItemDropData data = ItemDropData.get(player.server);
        List<ItemStack> list = data.waiting.get(player.getUUID());
        if (list == null)
            return;
        if (list.isEmpty()) {
            data.waiting.remove(player.getUUID());
            return;
        }
        if (!player.isAlive())
            return;

        int tick = player.tickCount;
        if (tick % CHECK_INTERVAL == 0) {
            int before = countItems(list);
            Inventory inv = player.getInventory();
            list.removeIf(stack -> InventoryInserter.insert(inv, stack));
            int after = countItems(list);
            if (after != before) {
                data.setDirty();
                if (after == 0) {
                    data.waiting.remove(player.getUUID());
                    player.sendSystemMessage(Component.literal("Prontinho! Tudo o que estava guardado já foi para o seu inventário.")
                            .withStyle(ChatFormatting.GREEN));
                    player.displayClientMessage(Component.literal("Nenhum item esperando espaço").withStyle(ChatFormatting.GREEN), true);
                    return;
                }
            }
        }

        if (tick % ACTIONBAR_INTERVAL == 0 && !list.isEmpty()) {
            player.displayClientMessage(Component.literal("Libere espaço: " + countItems(list)
                    + " item(ns) guardado(s) para você").withStyle(ChatFormatting.GOLD), true);
        }
    }
}
