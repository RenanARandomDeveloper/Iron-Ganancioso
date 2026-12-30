package net.renan.ironganancioso.compat.jujutsualm;

import com.jujutsualm.data.CTEntry;
import com.jujutsualm.data.CTRegistry;
import net.mcreator.jujutsucraft.network.JujutsucraftModVariables;
import net.minecraft.server.level.ServerPlayer;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;

public final class CTSpinGuard {
    private static final int MAX_REROLLS = 50;
    private static final ThreadLocal<WeakReference<ServerPlayer>> ACTIVE_PLAYER = new ThreadLocal<>();

    private CTSpinGuard() {
    }

    public static void begin(ServerPlayer player) {
        ACTIVE_PLAYER.set(new WeakReference<>(player));
    }

    public static void end() {
        ACTIVE_PLAYER.remove();
    }

    public static int currentTechniqueId() {
        WeakReference<ServerPlayer> reference = ACTIVE_PLAYER.get();
        ServerPlayer player = reference == null ? null : reference.get();
        if (player == null) {
            return 0;
        }
        return player.getCapability(JujutsucraftModVariables.PLAYER_VARIABLES_CAPABILITY, null)
                .map(variables -> (int) Math.round(variables.PlayerCurseTechnique))
                .orElse(0);
    }

    public static List<CTEntry> withoutCurrent(List<CTEntry> entries) {
        int current = currentTechniqueId();
        if (current <= 0 || entries == null)
            return entries;
        return entries.stream()
                .filter(entry -> entry != null && entry.getTechniqueId() != current)
                .collect(Collectors.toList());
    }

    public static CTEntry rollDifferent(Random random) {
        int current = currentTechniqueId();
        CTEntry entry = CTRegistry.rollRandom(random);
        for (int attempt = 0; attempt < MAX_REROLLS && isTechnique(entry, current); attempt++)
            entry = CTRegistry.rollRandom(random);
        if (!isTechnique(entry, current))
            return entry;
        List<CTEntry> alternatives = withoutCurrent(CTRegistry.getAvailableTechniques());
        return alternatives == null || alternatives.isEmpty() ? entry : alternatives.get(random.nextInt(alternatives.size()));
    }

    private static boolean isTechnique(CTEntry entry, int id) {
        return id > 0 && entry != null && entry.getTechniqueId() == id;
    }
}
