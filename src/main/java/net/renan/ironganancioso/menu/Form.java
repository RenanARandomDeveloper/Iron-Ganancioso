package net.renan.ironganancioso.menu;

import com.mojang.authlib.GameProfile;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.*;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record Form(Map<String, String> values, ServerPlayer admin) {
    private static final Pattern DURATION =
            Pattern.compile("(?:(\\d{1,9})d)?(?:(\\d{1,9})h)?(?:(\\d{1,9})m)?(?:(\\d{1,9})s)?");

    private static long part(Matcher matcher, int group) {
        String number = matcher.group(group);
        return number == null ? 0L : Long.parseLong(number);
    }

    public String raw(String key) {
        return values.getOrDefault(key, "").trim();
    }

    public String text(String key) {
        String value = raw(key);
        if (value.isEmpty())
            throw new IllegalArgumentException("Preencha o campo primeiro.");
        return value;
    }

    public int integer(String key, int min, int max) {
        try {
            int value = Integer.parseInt(text(key));
            if (value >= min && value <= max)
                return value;
        } catch (NumberFormatException ignored) {
        }
        throw new IllegalArgumentException("Digite um número inteiro entre " + min + " e " + max + ".");
    }

    public int seconds(String key, int min, int max) {
        String value = text(key).toLowerCase(Locale.ROOT);
        long seconds = -1;
        Matcher matcher = DURATION.matcher(value);
        if (value.matches("\\d{1,10}"))
            seconds = Long.parseLong(value);
        else if (matcher.matches())
            seconds = part(matcher, 1) * 86_400 + part(matcher, 2) * 3_600 + part(matcher, 3) * 60 + part(matcher, 4);
        if (seconds < min || seconds > max)
            throw new IllegalArgumentException("Não entendi a duração. Tente algo como 45s, 10m, 1h30m ou 2d.");
        return (int) seconds;
    }

    public long ticks(String key) {
        return text(key).toLowerCase(Locale.ROOT).startsWith("inf") ? -1L : seconds(key, 1, Integer.MAX_VALUE) * 20L;
    }

    public ResourceLocation id(String key) {
        ResourceLocation id = ResourceLocation.tryParse(text(key).toLowerCase(Locale.ROOT));
        if (id == null)
            throw new IllegalArgumentException("Esse ID não é válido.");
        return id;
    }

    public List<GameProfile> players(String key) {
        MinecraftServer server = admin.server;
        List<GameProfile> result = new ArrayList<>();
        for (String name : text(key).split("[,\\s]+")) {
            if (name.equals("@a")) {
                server.getPlayerList().getPlayers().forEach(player -> result.add(player.getGameProfile()));
                continue;
            }
            ServerPlayer online = server.getPlayerList().getPlayerByName(name);
            result.add(online != null ? online.getGameProfile() : server.getProfileCache().get(name)
                    .orElseThrow(() -> new IllegalArgumentException("Não encontrei o jogador " + name + ".")));
        }
        return result.stream().distinct().toList();
    }

    public int forEachPlayer(String key, Consumer<UUID> action) {
        List<GameProfile> targets = players(key);
        targets.forEach(target -> action.accept(target.getId()));
        return targets.size();
    }
}
