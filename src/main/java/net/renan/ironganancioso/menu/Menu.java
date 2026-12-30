package net.renan.ironganancioso.menu;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import net.renan.ironganancioso.core.IdSet;
import net.renan.ironganancioso.core.RuleData;
import net.renan.ironganancioso.menu.MenuView.*;

import java.util.*;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;

public final class Menu {
    final List<Row> rows = new ArrayList<>();
    private final Map<String, Action> actions = new HashMap<>();

    public static ItemStack heldItem(ServerPlayer admin) {
        ItemStack held = admin.getMainHandItem();
        if (held.isEmpty())
            throw new IllegalArgumentException("Segure um item na mão principal.");
        return held;
    }

    public static String playerName(MinecraftServer server, UUID id) {
        return server.getProfileCache().get(id).map(GameProfile::getName).orElse(id.toString());
    }

    private static String include(IdSet set, ResourceLocation id, Predicate<ResourceLocation> valid) {
        if (!valid.test(id))
            throw new IllegalArgumentException("Não encontrei o ID " + id + ".");
        if (!set.add(id))
            throw new IllegalArgumentException(id + " já está na lista.");
        return "§a" + id + " entrou na lista.";
    }

    Action action(String id) {
        return actions.get(id);
    }

    public Btn button(String id, String label, Action action) {
        actions.put(id, action);
        return new Btn(id, label, "", Style.NORMAL);
    }

    public Btn option(String id, String label, boolean selected, Action action) {
        Btn button = button(id, label, action);
        return selected ? button.primary() : button;
    }

    public void section(String title, String hint) {
        section("", title, hint);
    }

    public void section(String icon, String title, String hint) {
        add(Kind.SECTION, icon, title, hint, null);
    }

    public void help(String... lines) {
        add(Kind.HELP, "", Arrays.stream(lines)
                .map(line -> line.replaceFirst("^([^:]+):", "§e$1:§r"))
                .collect(Collectors.joining("\n")), "", null);
    }

    public void text(String text) {
        add(Kind.TEXT, "", text, "", null);
    }

    public void entry(String icon, String text, String hint, Btn... buttons) {
        add(Kind.ENTRY, icon, text, hint, null, buttons);
    }

    public void buttons(Btn... buttons) {
        add(Kind.BUTTONS, "", "", "", null, buttons);
    }

    public void choice(String label, String hint, Btn... options) {
        add(Kind.CHOICE, "", label, hint, null, options);
    }

    public void field(String id, String label, String hint, String value, Suggest suggest, String... presets) {
        add(Kind.FIELD, "", label, hint, new Field(id, value, suggest, "", List.of(presets), List.of(), List.of()));
    }

    public void choose(String id, String label, String hint, Suggest suggest, List<String> options) {
        add(Kind.FIELD, "", label, hint, new Field(id, "", suggest, "", List.of(), options, List.of()));
    }

    public void setting(String id, String label, String hint, String value, Action action, String... presets) {
        String save = "set:" + id;
        actions.put(save, action);
        add(Kind.FIELD, "", label, hint, new Field(id, value, Suggest.TEXT, save, List.of(presets), List.of(), List.of()));
    }

    public void toggle(String label, String hint, boolean on, Consumer<Boolean> setter) {
        Btn button = button("toggle:" + label + "=" + !on, "", form -> {
            setter.accept(!on);
            return "§a" + label + (on ? ": desligado." : ": ligado.");
        });
        add(Kind.TOGGLE, "", label, hint, null, button.as(on ? Style.ON : Style.OFF));
    }

    public void list(String key, String title, String hint, IdSet set, Suggest suggest, List<String> options,
                     Predicate<ResourceLocation> valid, String quickLabel, Supplier<ResourceLocation> quick) {
        String toggle = key + ".toggle";
        actions.put(toggle, form -> {
            ResourceLocation id = form.id(key);
            return set.remove(id) ? "§a" + id + " saiu da lista." : include(set, id, valid);
        });
        section(title + " §7(" + set.view().size() + ")", hint);
        help("Escolher na lista: abre a busca; clique em um item para colocar ou tirar da lista.",
                quickLabel + ": inclui na lista sem precisar procurar.",
                "✕: tira só aquele da lista.",
                "Esvaziar lista: remove tudo (pede um segundo clique).");
        add(Kind.PICKER, "", "Escolher na lista", "", new Field(key, "", suggest, toggle, List.of(), options, set.strings()));
        Btn quickButton = button(key + ".quick", quickLabel, form -> include(set, quick.get(), valid));
        if (set.view().isEmpty())
            buttons(quickButton);
        else
            buttons(quickButton, button(key + ".clear", "Esvaziar lista",
                    form -> "§a" + set.clear() + " removido(s).").danger());
        for (ResourceLocation id : set.view())
            entry(id.toString(), "", "", button(key + ".del:" + id, "✕", form -> {
                set.remove(id);
                return "§a" + id + " saiu da lista.";
            }).hint("Tirar da lista"));
    }

    public void itemList(String key, String title, String hint, IdSet set, ServerPlayer admin) {
        list(key, title, hint, set, Suggest.ITEM, List.of(), ForgeRegistries.ITEMS::containsKey,
                "Adicionar o da mão", () -> ForgeRegistries.ITEMS.getKey(heldItem(admin).getItem()));
    }

    public void scope(IdSet set, ServerPlayer admin) {
        list("scope", "Onde a regra vale", "Com a lista vazia, vale em todas as dimensões.", set, Suggest.DIMENSION,
                List.of(), id -> admin.server.getLevel(ResourceKey.create(Registries.DIMENSION, id)) != null,
                "Adicionar a atual", () -> admin.level().dimension().location());
    }

    public void bypass(String module, ServerPlayer admin) {
        String tag = RuleData.bypassTag(module);
        section("Jogadores liberados", "A regra não vale para eles.");
        help("Liberar: a regra deixa de valer para o jogador, que precisa estar online.",
                "✕: a regra volta a valer.",
                "Liberar de todas as regras: use /tag <nome> add ig.livre.");
        field("bypass", "Jogadores", "Nomes separados por espaço.", "", Suggest.PLAYER);
        buttons(button("bypass.add", "Liberar", form -> {
            List<ServerPlayer> online = form.players("bypass").stream()
                    .map(profile -> admin.server.getPlayerList().getPlayer(profile.getId()))
                    .filter(Objects::nonNull)
                    .toList();
            if (online.isEmpty())
                throw new IllegalArgumentException("Só dá para liberar quem está online.");
            online.forEach(player -> player.addTag(tag));
            return "§a" + online.size() + " jogador(es) liberado(s).";
        }).primary());
        for (ServerPlayer player : admin.server.getPlayerList().getPlayers()) {
            boolean everything = player.getTags().contains(RuleData.BYPASS_TAG);
            if (!everything && !player.getTags().contains(tag))
                continue;
            Btn[] remove = everything ? new Btn[0] : new Btn[]{button("bypass.del:" + player.getUUID(), "✕", form -> {
                player.removeTag(tag);
                return "§aA regra voltou a valer para " + player.getGameProfile().getName() + ".";
            })};
            entry("minecraft:player_head", player.getGameProfile().getName(),
                    everything ? "Liberado de todas as regras (ig.livre)" : "", remove);
        }
    }

    private void add(Kind kind, String icon, String text, String hint, Field field, Btn... buttons) {
        rows.add(new Row(kind, icon, text, hint, field, List.of(buttons)));
    }

    @FunctionalInterface
    public interface Action {
        String run(Form form);
    }
}
