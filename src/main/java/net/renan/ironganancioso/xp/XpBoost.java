package net.renan.ironganancioso.xp;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.renan.ironganancioso.Network;
import net.renan.ironganancioso.core.TimeFormatUtil;
import net.renan.ironganancioso.xp.item.XpMultiplierItem;

import java.math.BigDecimal;
import java.util.*;

public final class XpBoost {
    public static final long INFINITE = -1L;
    public static final int DEFAULT_PERCENT = 200;
    private static final int MIN_PERCENT = 110;
    private static final int MAX_PERCENT = 10_000;
    private static final long TICKS_PER_SECOND = 20L;
    private static final int SYNC_INTERVAL_TICKS = 100;

    private XpBoost() {
    }

    public static int clamp(int percent) {
        return Mth.clamp(percent, MIN_PERCENT, MAX_PERCENT);
    }

    public static int parse(String text) {
        try {
            int percent = (int) Math.round(Double.parseDouble(text.toLowerCase(Locale.ROOT).replace("x", "").replace(',', '.')) * 100);
            if (percent >= MIN_PERCENT && percent <= MAX_PERCENT)
                return percent;
        } catch (NumberFormatException ignored) {
        }
        throw new IllegalArgumentException("Use um multiplicador entre 1,1 e 100.");
    }

    public static String label(int percent) {
        return BigDecimal.valueOf(percent, 2).stripTrailingZeros().toPlainString().replace('.', ',') + "x";
    }

    public static long seconds(long ticks) {
        return ticks == INFINITE ? INFINITE : (ticks + TICKS_PER_SECOND - 1L) / TICKS_PER_SECOND;
    }

    static String time(long ticks) {
        return ticks == INFINITE ? "sem prazo"
                : TimeFormatUtil.format((int) Math.min(seconds(ticks), Integer.MAX_VALUE));
    }

    static void setEnabled(MinecraftServer server, boolean enabled) {
        XpData data = XpData.get(server);
        data.enabled = enabled;
        data.setDirty();
        server.getPlayerList().getPlayers().forEach(player -> sync(player, data));
    }

    static void setGlobal(MinecraftServer server, int percent, long ticks) {
        XpData data = XpData.get(server);
        data.globalPercent = percent;
        data.globalTicks = ticks;
        data.setDirty();
        broadcast(server, data, ticks == 0 ? "§cO bônus de XP para todos foi encerrado." : globalMessage(data));
    }

    static void setCycle(MinecraftServer server, XpData.Cycle cycle) {
        XpData data = XpData.get(server);
        data.cycle = cycle;
        data.setDirty();
        if (cycle != null)
            setGlobal(server, cycle.percent(), cycle.duration());
    }

    public static void add(MinecraftServer server, UUID id, int percent, long ticks) {
        XpData data = XpData.get(server);
        NavigableMap<Integer, Long> own = data.boosts.computeIfAbsent(id, key -> new TreeMap<>());
        boolean extended = own.containsKey(percent);
        own.merge(percent, ticks, XpBoost::sum);
        data.setDirty();
        announce(server, data, id, percent, extended);
    }

    static void set(MinecraftServer server, UUID id, int percent, long ticks) {
        XpData data = XpData.get(server);
        NavigableMap<Integer, Long> own = new TreeMap<>(Map.of(percent, ticks));
        NavigableMap<Integer, Long> previous = data.boosts.put(id, own);
        data.setDirty();
        announce(server, data, id, percent, previous != null && previous.containsKey(percent));
    }

    static boolean subtract(MinecraftServer server, UUID id, int percent, long ticks) {
        XpData data = XpData.get(server);
        NavigableMap<Integer, Long> own = data.boosts.get(id);
        Long left = own == null ? null : own.get(percent);
        if (left == null || left == INFINITE)
            return false;
        if (left <= ticks)
            return remove(server, id, percent);

        own.put(percent, left - ticks);
        data.setDirty();
        ServerPlayer player = server.getPlayerList().getPlayer(id);
        if (player != null)
            sync(player, data);
        return true;
    }

    static boolean remove(MinecraftServer server, UUID id, int percent) {
        XpData data = XpData.get(server);
        NavigableMap<Integer, Long> own = data.boosts.get(id);
        if (own == null || (percent != 0 && own.remove(percent) == null))
            return false;
        if (percent == 0 || own.isEmpty())
            data.boosts.remove(id);
        data.setDirty();

        ServerPlayer player = server.getPlayerList().getPlayer(id);
        if (player != null) {
            int next = data.activePercent(id);
            String ended = percent == 0 ? "§cSeus bônus de XP foram removidos." : "§cSeu bônus de XP " + label(percent) + " terminou.";
            tell(player, next == 0 ? ended : ended + " §7Agora está valendo o de " + label(next) + ".");
            sync(player, data);
        }
        return true;
    }

    public static Optional<String> redeem(ServerPlayer player, int percent, int seconds) {
        XpData data = XpData.get(player.server);
        if (data.globalActivePercent() >= percent)
            return Optional.of("message.iron_ganancioso.xp_global");
        NavigableMap<Integer, Long> own = data.boosts.get(player.getUUID());
        if (own != null && own.tailMap(percent, true).containsValue(INFINITE))
            return Optional.of("message.iron_ganancioso.xp_infinite");

        add(player.server, player.getUUID(), percent, seconds * TICKS_PER_SECOND);
        return Optional.empty();
    }

    public static void applyItemDefaults(MinecraftServer server, ItemStack stack) {
        XpData data = XpData.get(server);
        XpMultiplierItem.configure(stack, data.itemPercent, data.itemSeconds);
    }

    static void syncOnLogin(ServerPlayer player) {
        XpData data = XpData.get(player.server);
        sync(player, data);
        if (data.enabled && data.globalTicks != 0)
            tell(player, globalMessage(data));
    }

    static void tick(MinecraftServer server) {
        XpData data = XpData.get(server);
        if (!data.enabled)
            return;
        if (data.cycle != null)
            advanceCycle(server, data);
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        int global = data.globalActivePercent();

        if (data.globalTicks > 0) {
            data.setDirty();
            if (--data.globalTicks == 0)
                broadcast(server, data, "§cO bônus de XP para todos acabou.");
        }

        boolean syncNow = server.getTickCount() % SYNC_INTERVAL_TICKS == 0;
        for (ServerPlayer player : players) {
            NavigableMap<Integer, Long> own = data.boosts.get(player.getUUID());
            if (own != null && own.lastKey() > global) {
                int percent = own.lastKey();
                long left = own.get(percent);
                if (left != INFINITE) {
                    data.setDirty();
                    if (left <= 1) {
                        remove(server, player.getUUID(), percent);
                        continue;
                    }
                    own.put(percent, left - 1);
                }
            }
            if (syncNow && data.activePercent(player.getUUID()) > 0)
                sync(player, data);
        }
    }

    private static void advanceCycle(MinecraftServer server, XpData data) {
        XpData.Cycle cycle = data.cycle;
        data.cycle = cycle.advance();
        data.setDirty();
        boolean wouldDowngrade = data.globalTicks != 0
                && (data.globalTicks == INFINITE || data.globalPercent > cycle.percent());
        if (cycle.due() && !wouldDowngrade)
            setGlobal(server, cycle.percent(), cycle.duration());
    }

    static int apply(ServerPlayer player, int amount) {
        if (amount <= 0)
            return amount;
        XpData data = XpData.get(player.server);
        int percent = data.enabled ? data.activePercent(player.getUUID()) : 0;
        if (percent == 0)
            return amount;
        long scaled = (long) amount * percent;
        long result = scaled / 100 + (player.getRandom().nextInt(100) < scaled % 100 ? 1 : 0);
        return (int) Math.min(result, Integer.MAX_VALUE);
    }

    private static void announce(MinecraftServer server, XpData data, UUID id, int percent, boolean extended) {
        ServerPlayer player = server.getPlayerList().getPlayer(id);
        if (player == null)
            return;
        String left = time(data.boosts.get(id).get(percent));
        String off = data.enabled ? "" : " §c(o bônus está desligado no servidor; o tempo só conta quando ligarem)";
        if (data.activePercent(id) > percent || data.globalActivePercent() == percent)
            tell(player, "§eBônus de XP " + label(percent) + " guardado (" + left + "): começa quando o maior terminar.");
        else
            tell(player, "§aBônus de XP " + label(percent) + (extended ? " atualizado! " : " ativado! ") + "§7Tempo: §f" + left + off);
        sync(player, data);
    }

    private static void sync(ServerPlayer player, XpData data) {
        int percent = data.enabled ? data.activePercent(player.getUUID()) : 0;
        long ticks = percent == 0 ? 0L
                : percent == data.globalActivePercent() ? data.globalTicks
                : data.boosts.get(player.getUUID()).get(percent);
        Network.send(player, new Network.XpSync(percent, ticks));
    }

    private static String globalMessage(XpData data) {
        return "§aXP " + label(data.globalPercent) + " para todos! §7Tempo: §f" + time(data.globalTicks);
    }

    private static void broadcast(MinecraftServer server, XpData data, String message) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            tell(player, message);
            sync(player, data);
        }
    }

    private static void tell(ServerPlayer player, String message) {
        player.displayClientMessage(Component.literal("§7[XP] " + message), false);
    }

    private static long sum(long a, long b) {
        if (a == INFINITE || b == INFINITE)
            return INFINITE;
        long total = a + b;
        return total < 0 ? Long.MAX_VALUE : total;
    }
}
