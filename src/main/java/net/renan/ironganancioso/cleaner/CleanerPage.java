package net.renan.ironganancioso.cleaner;

import com.mojang.authlib.GameProfile;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import net.renan.ironganancioso.core.TimeFormatUtil;
import net.renan.ironganancioso.itemdrop.WaitingList;
import net.renan.ironganancioso.menu.Menu;
import net.renan.ironganancioso.menu.MenuPage;
import net.renan.ironganancioso.menu.MenuView.Suggest;

import java.util.List;

public final class CleanerPage {
    public static final MenuPage PAGE = new MenuPage("limpador", "Limpeza do chão", "minecraft:lava_bucket",
            "Remova automaticamente os itens largados no chão", CleanerPage::build);

    private CleanerPage() {
    }

    private static void build(Menu menu, ServerPlayer admin) {
        CleanerData data = CleanerData.get(admin.server);
        int seconds = data.timerSeconds();
        menu.section("Geral", "");
        menu.help("Limpeza automática: apaga os itens largados no chão depois do tempo definido.",
                "Tempo até sumir: exemplos 30s, 5m ou 1h. Com 0, o item some na hora. Salva com Enter ou ao sair do campo.",
                "Limpar agora: apaga na hora, mesmo com a limpeza desligada, respeitando itens protegidos e dimensões.",
                "Lixeira: guarda só as 54 pilhas apagadas mais recentes pela limpeza.");
        menu.toggle("Limpeza automática", "Os itens brilham nos últimos 5 segundos antes de sumir.",
                data.isEnabled(), data::setEnabled);
        menu.setting("timer", "Tempo até sumir", seconds == 0 ? "Agora: somem na hora."
                        : "Agora: " + TimeFormatUtil.format(seconds) + ".",
                TimeFormatUtil.compact(seconds), form -> {
                    data.setTimerSeconds(
                            form.seconds("timer", 0, CleanerData.MAX_TIMER_SECONDS));
                    return "§aTempo salvo.";
                }, "0", "30s", "5m");
        menu.buttons(menu.button("sweep", "Limpar agora",
                form -> "§a" + CleanerData.sweep(admin.server) + " pilha(s) removida(s).").danger());
        menu.itemList("cleaner", "Itens protegidos", "Estes nunca somem.", data.exceptions(), admin);
        menu.scope(data.scope(), admin);
        bin(menu, admin, data);
    }

    private static void bin(Menu menu, ServerPlayer admin, CleanerData data) {
        menu.section("Lixeira §7(" + data.bin.size() + ")", "Últimas pilhas apagadas pela limpeza.");
        if (data.bin.isEmpty())
            return;
        menu.help("Devolver: entrega a pilha ao jogador informado, mesmo que ele esteja offline, e tira da lixeira.");
        menu.field("bin.player", "Devolver para", "Um jogador.", admin.getGameProfile().getName(), Suggest.PLAYER);
        for (ItemStack stack : data.bin)
            menu.entry(String.valueOf(ForgeRegistries.ITEMS.getKey(stack.getItem())),
                    stack.getCount() + "x " + stack.getHoverName().getString(), "",
                    menu.button("restore:" + System.identityHashCode(stack), "Devolver", form -> {
                        List<GameProfile> targets = form.players("bin.player");
                        if (targets.size() != 1)
                            throw new IllegalArgumentException("Escolha apenas um jogador.");
                        data.bin.remove(stack);
                        data.setDirty();
                        WaitingList.deliver(admin.server, targets.get(0).getId(), stack, stack.getCount());
                        return "§aItem devolvido para " + targets.get(0).getName() + ".";
                    }));
    }
}
