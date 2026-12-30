package net.renan.ironganancioso.dimensions;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.renan.ironganancioso.dimensions.ResetConfig.Setting;
import net.renan.ironganancioso.menu.Menu;
import net.renan.ironganancioso.menu.MenuPage;
import net.renan.ironganancioso.menu.MenuView.Btn;
import net.renan.ironganancioso.menu.MenuView.Suggest;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.BiFunction;

public final class DimensionsPage {
    public static final MenuPage PAGE = new MenuPage("dimensoes", "Dimensões", "minecraft:ender_eye",
            "Restaure dimensões ao estado original, na hora ou com agendamento", DimensionsPage::build);

    private DimensionsPage() {
    }

    private static void build(Menu menu, ServerPlayer admin) {
        MinecraftServer server = admin.server;
        ResetConfig config = DimensionResetManager.config(server);
        menu.section("Geral", "");
        menu.help("Restauração de dimensões: liga ou desliga o desfazer das alterações nas dimensões da lista.");
        menu.toggle("Restauração de dimensões", "Desfaz as alterações feitas nas dimensões da lista.",
                config.enabled(), on -> DimensionResetManager.setEnabled(server, on));
        settings(menu, config);
        managed(menu, admin, config);
    }

    private static void settings(Menu menu, ResetConfig config) {
        boolean proximity = config.mode() == RestorationMode.PROXIMITY;
        menu.section("Como restaurar", "As mudanças são salvas com Enter ou ao sair do campo.");
        menu.help("Quando vazia: restaura só quando não há nenhum jogador na dimensão.",
                "Por proximidade: restaura as áreas longe dos jogadores, mesmo com gente na dimensão.",
                "Tempo por tick: quanto o servidor trabalha na restauração a cada tick. Mais alto é mais rápido e pesa mais.",
                "Raio de detecção: só no modo proximidade. Distância em que um jogador protege a área.",
                "Intervalo de verificação: só no modo proximidade. De quantos em quantos segundos procurar áreas livres.");
        menu.choice("Modo", proximity ? "Restaura as áreas sem jogadores por perto."
                        : "Restaura quando não há ninguém na dimensão.",
                mode(menu, config, RestorationMode.EMPTY_DIMENSION), mode(menu, config, RestorationMode.PROXIMITY));
        number(menu, config, Setting.BUDGET_MILLIS, "budget", "Tempo por tick (ms)",
                "Valores altos restauram mais rápido, mas podem causar lag.");
        if (!proximity)
            return;
        number(menu, config, Setting.RADIUS, "radius", "Raio de detecção", "Distância em blocos.");
        number(menu, config, Setting.SCAN_SECONDS, "scan", "Intervalo de verificação", "Em segundos.");
    }

    private static void number(Menu menu, ResetConfig config, Setting setting, String id, String label, String hint) {
        menu.setting(id, label, hint, String.valueOf(config.value(setting)), form -> {
            config.set(setting, form.integer(id, setting.min, setting.max));
            DimensionResetManager.requestScan();
            return "§aAjuste salvo.";
        });
    }

    private static Btn mode(Menu menu, ResetConfig config, RestorationMode mode) {
        return menu.option("mode:" + mode, mode.label, config.mode() == mode, form -> {
            config.setMode(mode);
            DimensionResetManager.requestScan();
            return "§aModo alterado: " + mode.label + ".";
        });
    }

    private static void managed(Menu menu, ServerPlayer admin, ResetConfig config) {
        MinecraftServer server = admin.server;
        ResetSchedule schedule = ResetSchedule.get(server);
        List<ResourceKey<Level>> keys = config.dimensions().stream()
                .sorted(Comparator.comparing(ResourceKey::location))
                .toList();

        menu.section("Dimensões na lista §7(" + keys.size() + ")",
                "Restaurações em andamento: " + DimensionResetManager.activeSessions());
        menu.help("Adicionar: coloca a dimensão escolhida na lista. O Overworld não pode ser adicionado.",
                "Adicionar a atual: inclui a dimensão onde você está.",
                "Prazo do agendamento: tempo usado pelos botões Agendar e Repetir de cada dimensão.",
                "Reiniciar todas agora: restaura todas já e manda para o Overworld quem estiver nelas.");
        menu.field("dim", "Adicionar dimensão", "", "", Suggest.DIMENSION);
        menu.buttons(
                menu.button("manage", "Adicionar", form -> manage(server, config, form.id("dim"))).primary(),
                menu.button("manage.here", "Adicionar a atual",
                        form -> manage(server, config, admin.level().dimension().location())));
        if (keys.isEmpty())
            return;
        menu.field("time", "Prazo do agendamento", "Usado por Agendar e Repetir.", "30m", Suggest.TEXT, "10m", "30m", "1h");
        menu.buttons(menu.button("reset.all", "Reiniciar todas agora", form -> {
            long started = keys.stream()
                    .filter(key -> DimensionResetManager.forceReset(server, key) == ResetResult.OK)
                    .count();
            return "§aReiniciando " + started + " de " + keys.size() + " dimensão(ões).";
        }).danger());

        keys.forEach(key -> card(menu, server, schedule, key));
    }

    private static void card(Menu menu, MinecraftServer server, ResetSchedule schedule, ResourceKey<Level> key) {
        String id = key.location().toString();
        String next = schedule.describe(key);
        menu.section(id, "", "Situação: " + DimensionResetManager.describe(server, key) + next);
        menu.help("Reiniciar agora: restaura já e manda para o Overworld quem estiver na dimensão.",
                "Salvar estado atual: a dimensão como está passa a ser a original. Não dá para desfazer.",
                "Agendar: restaura uma vez depois do prazo informado, com aviso na tela no último minuto.",
                "Repetir: restaura de novo a cada prazo informado.",
                "Cancelar agendamento: aparece quando há um agendamento ativo.",
                "Liberar acesso: interrompe a restauração em andamento e libera a entrada. Ela será retomada depois.",
                "Tirar da lista: para de restaurar e esquece as alterações registradas.");
        List<Btn> buttons = new ArrayList<>();
        buttons.add(menu.button("now:" + id, "Reiniciar agora",
                act(server, key, DimensionResetManager::forceReset, "reinício iniciado.")).danger());
        buttons.add(menu.button("checkpoint:" + id, "Salvar estado atual",
                        act(server, key, DimensionResetManager::checkpoint, "este agora é o estado original."))
                .danger().hint("As próximas restaurações voltam para como a dimensão está agora."));
        buttons.add(menu.button("once:" + id, "Agendar",
                schedule(schedule, key, false, "reinício agendado.")));
        buttons.add(menu.button("repeat:" + id, "Repetir",
                schedule(schedule, key, true, "vai reiniciar periodicamente.")));
        if (!next.isEmpty())
            buttons.add(menu.button("cancel:" + id, "Cancelar agendamento", form -> {
                schedule.cancel(key);
                return "§a" + id + ": agendamento cancelado.";
            }));
        buttons.add(menu.button("unlock:" + id, "Liberar acesso",
                act(server, key, DimensionResetManager::unlock, "acesso liberado.")));
        buttons.add(menu.button("remove:" + id, "Tirar da lista",
                act(server, key, DimensionResetManager::unmanage, "saiu da lista.")).danger());
        menu.buttons(buttons.toArray(Btn[]::new));
    }

    private static Menu.Action schedule(ResetSchedule schedule, ResourceKey<Level> key, boolean repeat, String success) {
        return form -> {
            schedule.set(key, form.seconds("time", ResetSchedule.MIN_SECONDS, ResetSchedule.MAX_SECONDS), repeat);
            return "§a" + key.location() + ": " + success;
        };
    }

    private static String manage(MinecraftServer server, ResetConfig config, ResourceLocation id) {
        ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, id);
        if (server.getLevel(key) == null)
            throw new IllegalArgumentException("Não encontrei a dimensão " + id + ".");
        if (!config.add(key))
            throw new IllegalArgumentException(id + " já está na lista (o Overworld não pode ser adicionado).");
        return "§a" + id + " entrou na lista.";
    }

    private static Menu.Action act(MinecraftServer server, ResourceKey<Level> key,
                                   BiFunction<MinecraftServer, ResourceKey<Level>, ResetResult> action, String success) {
        return form -> {
            ResetResult result = action.apply(server, key);
            if (result != ResetResult.OK)
                throw new IllegalArgumentException(key.location() + ": " + result.message);
            return "§a" + key.location() + ": " + success;
        };
    }
}
