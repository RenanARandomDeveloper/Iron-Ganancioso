package net.renan.ironganancioso.xp;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.renan.ironganancioso.menu.Form;
import net.renan.ironganancioso.menu.Menu;
import net.renan.ironganancioso.menu.MenuPage;
import net.renan.ironganancioso.menu.MenuView.Suggest;

import java.util.UUID;
import java.util.function.Predicate;

public final class XpPage {
    public static final MenuPage PAGE = new MenuPage("xp", "Bônus de XP", "minecraft:experience_bottle",
            "Multiplique o XP ganho por todos ou por jogadores específicos", XpPage::build);

    private XpPage() {
    }

    private static void build(Menu menu, ServerPlayer admin) {
        MinecraftServer server = admin.server;
        XpData data = XpData.get(server);
        menu.section("Geral", "");
        menu.help("Bônus de XP: liga ou desliga todos os bônus do servidor. Desligado, ninguém ganha XP extra e o tempo fica congelado.",
                "Atualizar: o botão no canto inferior esquerdo recarrega as informações da tela.");
        menu.toggle("Bônus de XP", "Desligado, os bônus ficam guardados e não gastam tempo.",
                data.enabled, on -> XpBoost.setEnabled(server, on));
        global(menu, server, data);
        players(menu, admin);
        active(menu, server, data);
    }

    private static void global(Menu menu, MinecraftServer server, XpData data) {
        menu.section("Para todos", "Vale para o servidor inteiro.");
        menu.help("Multiplicador: quanto o XP é multiplicado, de 1,1 a 100.",
                "Duração: exemplos 45s, 10m, 1h30m ou 2d. Vazio significa sem prazo.",
                "Ativar para todos: liga o bônus para o servidor inteiro, substituindo o anterior.",
                "Encerrar: aparece enquanto há um bônus ativo e o desliga (pede um segundo clique).",
                "Ativar e repetir: ativa agora e de novo a cada intervalo. O intervalo só conta com o servidor ligado.",
                "Parar repetição: não encerra o bônus que já está valendo.");
        if (data.globalTicks != 0)
            menu.entry("minecraft:experience_bottle", "§aAtivo agora: " + XpBoost.label(data.globalPercent),
                    XpBoost.time(data.globalTicks), menu.button("global.off", "Encerrar", form -> {
                        XpBoost.setGlobal(server, data.globalPercent, 0);
                        return "§aBônus para todos encerrado.";
                    }).danger());
        XpData.Cycle cycle = data.cycle;
        if (cycle != null)
            menu.entry("minecraft:clock", "§eRepetindo: " + XpBoost.label(cycle.percent()) + " por " + XpBoost.time(cycle.duration()),
                    "A cada " + XpBoost.time(cycle.period()) + " • próximo em " + XpBoost.time(cycle.left()),
                    menu.button("cycle.off", "Parar repetição", form -> {
                        XpBoost.setCycle(server, null);
                        return "§aRepetição desligada.";
                    }).danger());
        menu.field("global.mult", "Multiplicador", "", "2x", Suggest.TEXT, "1,5x", "2x", "3x");
        menu.field("global.time", "Duração", "Deixe vazio para não ter prazo.", "", Suggest.TEXT, "10m", "30m", "1h");
        menu.field("global.every", "Repetir a cada", "Só para Ativar e repetir.", "6h", Suggest.TEXT, "1h", "6h", "12h");
        menu.buttons(menu.button("global.on", "Ativar para todos", form -> {
            long ticks = form.raw("global.time").isEmpty() ? XpBoost.INFINITE : form.ticks("global.time");
            XpBoost.setGlobal(server, XpBoost.parse(form.text("global.mult")), ticks);
            return "§aBônus para todos ativado.";
        }).primary(), menu.button("cycle.on", "Ativar e repetir", form -> {
            long duration = form.seconds("global.time", 1, Integer.MAX_VALUE / 20) * 20L;
            long period = form.seconds("global.every", 60, Integer.MAX_VALUE / 20) * 20L;
            if (period <= duration)
                throw new IllegalArgumentException("O intervalo precisa ser maior que a duração.");
            XpBoost.setCycle(server, new XpData.Cycle(XpBoost.parse(form.text("global.mult")), duration, period, period));
            return "§aBônus ativado e repetição ligada.";
        }));
    }

    private static void players(Menu menu, ServerPlayer admin) {
        MinecraftServer server = admin.server;
        menu.section("Por jogador", "Se houver mais de um bônus, vale o maior.");
        menu.help("Jogadores: nomes separados por espaço, ou @a. O botão Online mostra quem está conectado.",
                "Adicionar tempo: soma a duração ao bônus com o mesmo multiplicador.",
                "Substituir: apaga os bônus do jogador e deixa só este.",
                "Descontar tempo: tira a duração do bônus com o mesmo multiplicador. Não afeta bônus sem prazo.",
                "Remover bônus: apaga todos os bônus individuais dos jogadores escolhidos.");
        menu.field("players", "Jogadores", "Nomes separados por espaço, ou @a.",
                admin.getGameProfile().getName(), Suggest.PLAYER);
        menu.field("mult", "Multiplicador", "", "2x", Suggest.TEXT, "1,5x", "2x", "3x");
        menu.field("time", "Duração", "", "10m", Suggest.TEXT, "10m", "1h", "infinito");
        menu.buttons(
                menu.button("add", "Adicionar tempo", change(server, XpBoost::add))
                        .primary().hint("Soma ao tempo que o jogador já tem nesse multiplicador."),
                menu.button("set", "Substituir", change(server, XpBoost::set))
                        .hint("Apaga os bônus do jogador e deixa só este."),
                menu.button("subtract", "Descontar tempo", form -> {
                            int percent = XpBoost.parse(form.text("mult"));
                            long ticks = form.seconds("time", 1, Integer.MAX_VALUE) * 20L;
                            return changed(form, id -> XpBoost.subtract(server, id, percent, ticks));
                        })
                        .hint("Tira esse tempo do bônus com o mesmo multiplicador."),
                menu.button("clear", "Remover bônus", form -> changed(form, id -> XpBoost.remove(server, id, 0)))
                        .danger().hint("Remove todos os bônus dos jogadores escolhidos."));
    }

    private static Menu.Action change(MinecraftServer server, Change change) {
        return form -> {
            int percent = XpBoost.parse(form.text("mult"));
            long ticks = form.ticks("time");
            return applied(form.forEachPlayer("players", id -> change.apply(server, id, percent, ticks)));
        };
    }

    private static String changed(Form form, Predicate<UUID> action) {
        long count = form.players("players").stream().filter(player -> action.test(player.getId())).count();
        if (count == 0)
            throw new IllegalArgumentException("Nada mudou: nenhum dos jogadores tinha esse bônus.");
        return applied(count);
    }

    private static String applied(long players) {
        return "§aAplicado a " + players + " jogador(es).";
    }

    private static void active(Menu menu, MinecraftServer server, XpData data) {
        menu.section("Bônus ativos", data.boosts.isEmpty() ? "Nenhum jogador com bônus no momento."
                : data.boosts.size() + " jogador(es) com bônus.");
        menu.help("Em uso: é o bônus que está valendo. Vale sempre o maior, contando o de todos.",
                "Na espera: começa quando o maior terminar. O tempo não é gasto enquanto espera.",
                "Tempo: o bônus individual só conta com o jogador online.",
                "✕: remove aquele bônus.");
        data.boosts.forEach((id, own) -> own.descendingMap().forEach((percent, ticks) -> {
            boolean inUse = percent == data.activePercent(id) && percent > data.globalActivePercent();
            menu.entry("minecraft:experience_bottle", Menu.playerName(server, id) + " §a" + XpBoost.label(percent),
                    XpBoost.time(ticks) + (inUse ? " • em uso" : " • na espera"),
                    menu.button("del:" + id + ":" + percent, "✕", form -> {
                        XpBoost.remove(server, id, percent);
                        return "§aBônus removido.";
                    }).hint("Remover este bônus"));
        }));
    }

    @FunctionalInterface
    private interface Change {
        void apply(MinecraftServer server, UUID id, int percent, long ticks);
    }
}
