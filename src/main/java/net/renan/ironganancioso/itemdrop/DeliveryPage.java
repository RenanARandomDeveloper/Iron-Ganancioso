package net.renan.ironganancioso.itemdrop;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import net.renan.ironganancioso.menu.Form;
import net.renan.ironganancioso.menu.Menu;
import net.renan.ironganancioso.menu.MenuPage;
import net.renan.ironganancioso.menu.MenuView.Suggest;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public final class DeliveryPage {
    public static final MenuPage PAGE = new MenuPage("entregas", "Entregas", "minecraft:chest_minecart",
            "Envie itens a jogadores, mesmo offline ou com o inventário cheio", DeliveryPage::build);

    private static final int MAX_AMOUNT = 2304;
    private static final int MAX_LISTED = 8;

    private DeliveryPage() {
    }

    private static void build(Menu menu, ServerPlayer admin) {
        MinecraftServer server = admin.server;
        menu.section("Nova entrega", "");
        menu.help("Jogadores: quem vai receber. Use nomes separados por espaço, ou @a.",
                "Enviar: entrega o item escolhido na quantidade informada.",
                "Enviar o item da mão: envia uma cópia do que você segura, com encantamentos e nome.");
        menu.field("players", "Jogadores", "Nomes separados por espaço, ou @a.",
                admin.getGameProfile().getName(), Suggest.PLAYER);
        menu.field("item", "Item", "", "", Suggest.ITEM);
        menu.field("amount", "Quantidade", "", "1", Suggest.TEXT, "1", "16", "64");
        menu.buttons(
                menu.button("send", "Enviar", form -> {
                    ResourceLocation id = form.id("item");
                    ItemStack item = ForgeRegistries.ITEMS.containsKey(id)
                            ? new ItemStack(ForgeRegistries.ITEMS.getValue(id)) : ItemStack.EMPTY;
                    if (item.isEmpty())
                        throw new IllegalArgumentException("Não encontrei o item " + id + ".");
                    return send(form, item);
                }).primary(),
                menu.button("send.hand", "Enviar o item da mão", form -> send(form, Menu.heldItem(admin).copy()))
                        .hint("Mantém encantamentos, nome e outros dados do item."));

        int waiting = WaitingList.totalCount(server);
        menu.section("Aguardando espaço", waiting == 0 ? "Nenhum item esperando." : waiting + " item(ns) na fila.");
        menu.help("Fila de espera: itens que não couberam no inventário ou que são para quem está offline.",
                "Entrega automática: assim que houver espaço, o item vai para o inventário do jogador.");
        ItemDropData.get(server).waiting.forEach((id, stacks) -> menu.entry("minecraft:player_head",
                Menu.playerName(server, id), summary(stacks)));
    }

    private static String summary(List<ItemStack> stacks) {
        Map<String, Integer> totals = stacks.stream().collect(Collectors.toMap(
                stack -> stack.getHoverName().getString(), ItemStack::getCount, Integer::sum, LinkedHashMap::new));
        String listed = totals.entrySet().stream()
                .limit(MAX_LISTED)
                .map(entry -> entry.getValue() + "x " + entry.getKey())
                .collect(Collectors.joining(", "));
        return totals.size() > MAX_LISTED ? listed + " e mais " + (totals.size() - MAX_LISTED) + " tipo(s)" : listed;
    }

    private static String send(Form form, ItemStack item) {
        int amount = form.integer("amount", 1, MAX_AMOUNT);
        int players = form.forEachPlayer("players", id -> WaitingList.deliver(form.admin().server, id, item, amount));
        return "§a" + amount + "x " + item.getHoverName().getString() + " para " + players + " jogador(es).";
    }
}
