package net.renan.ironganancioso.rewards;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import net.renan.ironganancioso.core.TimeFormatUtil;
import net.renan.ironganancioso.menu.Form;
import net.renan.ironganancioso.menu.Menu;
import net.renan.ironganancioso.menu.MenuPage;
import net.renan.ironganancioso.menu.MenuView.Btn;
import net.renan.ironganancioso.menu.MenuView.Suggest;
import net.renan.ironganancioso.xp.XpBoost;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

public final class RewardPage {
    public static final MenuPage PAGE = new MenuPage("recompensas", "Recompensas", "minecraft:nether_star",
            "Entregue itens e bônus de XP automaticamente", RewardPage::build);

    private static final int MAX_REWARDS = 32;
    private static final int MAX_POOL = 54;
    private static final int MAX_GOALS = 16;
    private static final int MIN_PERIOD = 60;
    private static final int MAX_PERIOD = 30 * 86_400;

    private RewardPage() {
    }

    private static void build(Menu menu, ServerPlayer admin) {
        RewardData data = RewardData.get(admin.server);
        ItemStack held = admin.getMainHandItem();
        String hand = "Item na sua mão: "
                + (held.isEmpty() ? "nenhum." : held.getCount() + "x " + held.getHoverName().getString() + ".");
        create(menu, admin, data, hand);
        active(menu, admin, data);
        raffle(menu, admin, data, hand);
    }

    private static void create(Menu menu, ServerPlayer admin, RewardData data, String hand) {
        menu.section("Nova recompensa", hand);
        menu.help("Item: a pilha da sua mão é copiada, com nome e encantamentos. Mão vazia cria sem item.",
                "Bônus de XP: preencha o multiplicador. Vazio cria sem bônus.",
                "Uma vez: cada jogador recebe uma única vez. Quem está online recebe na hora.",
                "Diária: no primeiro login de cada dia.",
                "A cada tempo: repete a cada intervalo de jogo do próprio jogador.",
                "Após tempo: uma única vez, ao completar esse tempo total de jogo. Quem já passou dele também recebe.",
                "Conquista (OR): uma única vez, ao concluir qualquer uma das marcadas.",
                "Conquistas (AND): uma única vez, só depois de concluir todas as marcadas.",
                "Quem já cumpriu a condição também recebe.");
        menu.field("reward.mult", "Multiplicador de XP", "Opcional.", "", Suggest.TEXT, "1,5x", "2x", "3x");
        menu.field("reward.time", "Duração do bônus", "", "10m", Suggest.TEXT, "10m", "30m", "1h");
        menu.field("reward.period", "Tempo de jogo", "Para “A cada tempo” e “Após tempo”.", "1h",
                Suggest.TEXT, "30m", "1h", "10h");
        menu.choose("reward.advancement", "Conquistas", "Marque uma ou várias, para OR e AND.", Suggest.ADVANCEMENT,
                admin.server.getAdvancements().getAllAdvancements().stream()
                        .filter(advancement -> advancement.getDisplay() != null)
                        .map(advancement -> advancement.getId().toString())
                        .toList());
        menu.buttons(Arrays.stream(Reward.Trigger.values())
                .map(trigger -> menu.button("new." + trigger, "Criar: " + trigger.label,
                        form -> save(data, admin, trigger, form)))
                .toArray(Btn[]::new));
    }

    private static void active(Menu menu, ServerPlayer admin, RewardData data) {
        menu.section("Recompensas ativas §7(" + data.rewards().size() + ")", "");
        for (Reward reward : data.rewards())
            menu.entry(reward.item().isEmpty() ? "minecraft:experience_bottle" : id(reward.item()),
                    reward.describe(), reward.schedule(),
                    menu.button("test:" + reward.id(), "Testar", form -> {
                        reward.grant(admin.server, admin.getUUID());
                        return "§aRecompensa entregue a você.";
                    }),
                    menu.button("del:" + reward.id(), "✕", form -> {
                        data.remove(reward);
                        return "§aRecompensa removida.";
                    }).hint("Remover recompensa"));
    }

    private static void raffle(Menu menu, ServerPlayer admin, RewardData data, String hand) {
        List<ItemStack> pool = data.pool();
        menu.section("Sorteio por tempo online §7(" + pool.size() + ")", hand);
        menu.help("Sorteio: a cada intervalo de jogo, o jogador ganha um dos itens da lista, escolhido ao acaso.",
                "Adicionar o da mão: a pilha inteira vira um prêmio. Adicionar de novo aumenta a chance dele.",
                "Intervalo: conta o tempo de cada jogador, inclusive parado (AFK).");
        menu.toggle("Sorteio de itens", pool.isEmpty() ? "Adicione itens para o sorteio funcionar."
                : "Entrega um item aleatório da lista.", data.raffle(), data::setRaffle);
        menu.setting("raffle.period", "Intervalo do sorteio",
                "Agora: " + TimeFormatUtil.format(data.rafflePeriod()) + ".",
                TimeFormatUtil.compact(data.rafflePeriod()), form -> {
                    data.setRafflePeriod(form.seconds("raffle.period", MIN_PERIOD, MAX_PERIOD));
                    return "§aIntervalo salvo.";
                }, "30m", "1h", "2h");
        menu.buttons(menu.button("pool.add", "Adicionar o da mão", form -> {
            if (pool.size() >= MAX_POOL)
                throw new IllegalArgumentException("Limite de " + MAX_POOL + " prêmios atingido.");
            data.addToPool(Menu.heldItem(admin).copy());
            return "§aPrêmio adicionado ao sorteio.";
        }).primary());
        for (ItemStack stack : pool)
            menu.entry(id(stack), stack.getCount() + "x " + stack.getHoverName().getString(), "",
                    menu.button("pool.del:" + System.identityHashCode(stack), "✕", form -> {
                        data.removeFromPool(stack);
                        return "§aPrêmio removido do sorteio.";
                    }).hint("Tirar do sorteio"));
    }

    private static String id(ItemStack stack) {
        return String.valueOf(ForgeRegistries.ITEMS.getKey(stack.getItem()));
    }

    private static String save(RewardData data, ServerPlayer admin, Reward.Trigger trigger, Form form) {
        if (data.rewards().size() >= MAX_REWARDS)
            throw new IllegalArgumentException("Limite de " + MAX_REWARDS + " recompensas atingido.");
        ItemStack item = admin.getMainHandItem().copy();
        int percent = form.raw("reward.mult").isEmpty() ? 0 : XpBoost.parse(form.raw("reward.mult"));
        if (item.isEmpty() && percent == 0)
            throw new IllegalArgumentException("Segure um item ou informe um multiplicador.");
        int seconds = percent == 0 ? 0 : form.seconds("reward.time", 1, Integer.MAX_VALUE / 20);
        int period = switch (trigger) {
            case PLAYTIME, MILESTONE -> form.seconds("reward.period", MIN_PERIOD, MAX_PERIOD);
            case ONCE, DAILY, ADVANCEMENT, ADVANCEMENT_ALL -> 0;
        };
        String advancements = switch (trigger) {
            case ADVANCEMENT, ADVANCEMENT_ALL -> advancements(admin, form);
            case ONCE, DAILY, PLAYTIME, MILESTONE -> "";
        };
        data.add(new Reward(UUID.randomUUID(), trigger, period, advancements, item, percent, seconds));
        admin.server.getPlayerList().getPlayers().forEach(RewardEvents::grantPending);
        return "§aRecompensa criada.";
    }

    private static String advancements(ServerPlayer admin, Form form) {
        List<String> ids = Arrays.stream(form.text("reward.advancement").split(" ")).distinct().toList();
        if (ids.size() > MAX_GOALS)
            throw new IllegalArgumentException("Marque no máximo " + MAX_GOALS + " conquistas.");
        for (String id : ids) {
            ResourceLocation key = ResourceLocation.tryParse(id);
            if (key == null || admin.server.getAdvancements().getAdvancement(key) == null)
                throw new IllegalArgumentException("Não encontrei a conquista " + id + ".");
        }
        return String.join(" ", ids);
    }
}
