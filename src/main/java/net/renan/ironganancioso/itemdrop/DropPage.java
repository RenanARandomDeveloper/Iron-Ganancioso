package net.renan.ironganancioso.itemdrop;

import net.minecraft.server.level.ServerPlayer;
import net.renan.ironganancioso.menu.Menu;
import net.renan.ironganancioso.menu.MenuPage;

public final class DropPage {
    public static final MenuPage PAGE = new MenuPage("drop", "Drop de itens", "minecraft:hopper",
            "Impeça que jogadores joguem itens no chão", DropPage::build);

    private DropPage() {
    }

    private static void build(Menu menu, ServerPlayer admin) {
        ItemDropData data = ItemDropData.get(admin.server);
        menu.section("Geral", "");
        menu.help("Bloqueio de drop: quando alguém tenta jogar um item, ele volta para o inventário.");
        menu.toggle("Bloqueio de drop", "O item volta para o inventário.",
                data.isEnabled(), on -> ItemDropManager.setEnabled(admin.server, on));
        menu.itemList("drop", "Itens liberados", "Estes podem ser jogados no chão.", data.exceptions(), admin);
        menu.scope(data.scope(), admin);
        menu.bypass("drop", admin);
    }
}
