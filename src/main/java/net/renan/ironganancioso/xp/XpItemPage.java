package net.renan.ironganancioso.xp;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.renan.ironganancioso.core.TimeFormatUtil;
import net.renan.ironganancioso.itemdrop.WaitingList;
import net.renan.ironganancioso.menu.Form;
import net.renan.ironganancioso.menu.Menu;
import net.renan.ironganancioso.menu.MenuPage;
import net.renan.ironganancioso.menu.MenuView.Suggest;
import net.renan.ironganancioso.xp.item.XpMultiplierItem;

public final class XpItemPage {
    public static final MenuPage PAGE = new MenuPage("item_xp", "Item de XP", "iron_ganancioso:xp_multiplier",
            "Crie, configure e envie o item que dá bônus de XP", XpItemPage::build);

    private static final int MAX_AMOUNT = 576;

    private XpItemPage() {
    }

    private static void build(Menu menu, ServerPlayer admin) {
        MinecraftServer server = admin.server;
        XpData data = XpData.get(server);
        menu.section("Configurar o item", "Padrão atual: " + XpBoost.label(data.itemPercent)
                + " por " + TimeFormatUtil.format(data.itemSeconds) + ".");
        menu.help("Como usar o item: clique com o botão direito para ativar o bônus. Ele não é gasto se já houver um bônus melhor.",
                "Multiplicador, Duração e Quantidade: definem os itens criados ou enviados.",
                "Pegar para mim: coloca os itens no seu inventário.",
                "Aplicar no da mão: muda o multiplicador e a duração do item que você está segurando.",
                "Salvar como padrão: usado em itens sem configuração, como os do modo criativo e do /give.");
        if (admin.getMainHandItem().getItem() instanceof XpMultiplierItem)
            menu.entry("iron_ganancioso:xp_multiplier", "Na sua mão",
                    XpMultiplierItem.describe(admin.getMainHandItem()));
        menu.field("item.mult", "Multiplicador", "", XpBoost.label(data.itemPercent), Suggest.TEXT, "1,5x", "2x", "3x");
        menu.field("item.time", "Duração", "", TimeFormatUtil.compact(data.itemSeconds), Suggest.TEXT, "10m", "30m", "1h");
        menu.field("item.amount", "Quantidade", "", "1", Suggest.TEXT, "1", "16", "64");
        menu.buttons(
                menu.button("take", "Pegar para mim", form -> {
                    ItemStack item = XpMultiplierItem.create(percent(form), seconds(form));
                    int amount = amount(form);
                    WaitingList.deliver(server, admin.getUUID(), item, amount);
                    return "§a" + amount + " item(ns) a caminho do seu inventário.";
                }).primary(),
                menu.button("hand", "Aplicar no da mão", form -> {
                    ItemStack held = admin.getMainHandItem();
                    if (!(held.getItem() instanceof XpMultiplierItem))
                        throw new IllegalArgumentException("Segure o item de XP na mão principal.");
                    XpMultiplierItem.configure(held, percent(form), seconds(form));
                    return "§aO item na sua mão agora é " + XpMultiplierItem.describe(held) + ".";
                }),
                menu.button("default", "Salvar como padrão", form -> {
                    int percent = percent(form);
                    data.itemSeconds = seconds(form);
                    data.itemPercent = percent;
                    data.setDirty();
                    return "§aNovo padrão salvo.";
                }).hint("Usado no modo criativo e no /give sem configuração."));

        menu.section("Enviar para jogadores", "Usa o multiplicador, a duração e a quantidade acima.");
        menu.help("Jogadores: nomes separados por espaço, ou @a para todos online.",
                "Enviar: entrega o item. Quem está offline ou sem espaço recebe depois.");
        menu.field("item.players", "Jogadores", "Nomes separados por espaço, ou @a.", "@a", Suggest.PLAYER);
        menu.buttons(menu.button("send", "Enviar", form -> {
            ItemStack item = XpMultiplierItem.create(percent(form), seconds(form));
            int amount = amount(form);
            int players = form.forEachPlayer("item.players", id -> WaitingList.deliver(server, id, item, amount));
            return "§aEnviado para " + players + " jogador(es).";
        }).primary());
    }

    private static int percent(Form form) {
        return XpBoost.parse(form.text("item.mult"));
    }

    private static int seconds(Form form) {
        return form.seconds("item.time", 1, Integer.MAX_VALUE / 20);
    }

    private static int amount(Form form) {
        return form.integer("item.amount", 1, MAX_AMOUNT);
    }
}
