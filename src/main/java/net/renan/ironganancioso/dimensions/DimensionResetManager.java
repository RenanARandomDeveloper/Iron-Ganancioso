package net.renan.ironganancioso.dimensions;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerAbilitiesPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityTravelToDimensionEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.renan.ironganancioso.Ironganancioso;
import net.renan.ironganancioso.dimensions.ResetConfig.Setting;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static net.renan.ironganancioso.Ironganancioso.LOGGER;

@Mod.EventBusSubscriber
public final class DimensionResetManager {
    private static final int TICKS_PER_SECOND = 20;
    private static final int MAX_ATTEMPTS = 3;
    private static final int RESTART_COOLDOWN_TICKS = TICKS_PER_SECOND;
    private static final int FAILURE_COOLDOWN_TICKS = 20 * TICKS_PER_SECOND;
    private static final int UNLOCK_COOLDOWN_TICKS = 60 * TICKS_PER_SECOND;
    private static final int PORTAL_SOUND_EVENT = 1032;
    private static final Component FORCED_MESSAGE =
            Component.literal("§c✖ Você foi retirado desta dimensão porque ela começou a ser reiniciada.");
    private static final Component LOCKED_MESSAGE =
            Component.literal("§c✖ A dimensão onde você estava está reiniciando, então levamos você para o Overworld.");

    private static final Map<ResourceKey<Level>, Slot> SLOTS = new HashMap<>();
    private static ResetConfig config;
    private static int ticksSinceScan;
    private static boolean scanRequested;

    private DimensionResetManager() {
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        config(event.getServer());
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END)
            return;
        MinecraftServer server = event.getServer();
        ResetConfig settings = config(server);
        if (!settings.enabled())
            return;
        if (server.getTickCount() % TICKS_PER_SECOND == 0)
            ResetSchedule.get(server).tickSecond(server);
        boolean scan = scanRequested || ++ticksSinceScan >= settings.value(Setting.SCAN_SECONDS) * TICKS_PER_SECOND;
        if (scan) {
            ticksSinceScan = 0;
            scanRequested = false;
        }
        for (ResourceKey<Level> key : settings.dimensions())
            startIfReady(server, key, scan);
        runSessions(server, event.haveTime());
    }

    @SubscribeEvent
    public static void onTravelToDimension(EntityTravelToDimensionEvent event) {
        SelectiveResetSession session = session(event.getDimension());
        if (session == null || !session.isLocked())
            return;
        event.setCanceled(true);
        if (event.getEntity() instanceof ServerPlayer player)
            player.displayClientMessage(Component.literal("§c✖ Essa dimensão está reiniciando ("
                    + session.progress() + "%). Tente de novo daqui a pouco."), true);
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        requestScan();
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        requestScan();
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        abortAll();
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        SLOTS.clear();
        config = null;
        ticksSinceScan = 0;
        scanRequested = false;
    }

    static ResetConfig config(MinecraftServer server) {
        if (config == null)
            config = ResetConfig.get(server);
        return config;
    }

    static boolean isTracking(ServerLevel level) {
        return config != null && config.enabled() && config.dimensions().contains(level.dimension());
    }

    static void requestScan() {
        scanRequested = true;
    }

    static void setEnabled(MinecraftServer server, boolean enabled) {
        config(server).setEnabled(enabled);
        if (enabled) {
            requestScan();
        } else {
            abortAll();
            ResetSchedule.get(server).hideAll();
        }
        LOGGER.info("[DimensionReset] Sistema de restauração {}.", enabled ? "ativado" : "desativado");
    }

    static ResetResult unmanage(MinecraftServer server, ResourceKey<Level> key) {
        ResetResult result = checkIdle(server, key);
        if (result != ResetResult.OK)
            return result;
        config.remove(key);
        ResetSchedule.get(server).cancel(key);
        SLOTS.remove(key);
        ServerLevel level = server.getLevel(key);
        if (level != null)
            DimensionBaselineData.get(level).clear();
        return ResetResult.OK;
    }

    static ResetResult checkpoint(MinecraftServer server, ResourceKey<Level> key) {
        ResetResult result = checkIdle(server, key);
        if (result != ResetResult.OK)
            return result;
        ServerLevel level = server.getLevel(key);
        if (level == null)
            return ResetResult.NOT_FOUND;
        DimensionBaselineData.get(level).clear();
        SLOTS.remove(key);
        LOGGER.info("[DimensionReset] Novo checkpoint definido para {}.", key.location());
        return ResetResult.OK;
    }

    static ResetResult forceReset(MinecraftServer server, ResourceKey<Level> key) {
        ResetResult result = checkIdle(server, key);
        if (result != ResetResult.OK)
            return result;
        if (!config.enabled())
            return ResetResult.DISABLED;
        ServerLevel level = server.getLevel(key);
        if (level == null)
            return ResetResult.NOT_FOUND;
        expel(server, level, FORCED_MESSAGE);
        Slot slot = slot(key);
        slot.attempts = 0;
        slot.reported = false;
        start(server, level, slot, true);
        return ResetResult.OK;
    }

    static ResetResult unlock(MinecraftServer server, ResourceKey<Level> key) {
        if (!config(server).dimensions().contains(key))
            return ResetResult.NOT_MANAGED;
        Slot slot = slot(key);
        abort(slot);
        slot.attempts = 0;
        slot.resumeAt = server.getTickCount() + UNLOCK_COOLDOWN_TICKS;
        return ResetResult.OK;
    }

    static String describe(MinecraftServer server, ResourceKey<Level> key) {
        SelectiveResetSession session = session(key);
        if (session != null)
            return (session.isLocked() ? "reiniciando (acesso bloqueado)" : "restaurando (acesso liberado)")
                    + " [" + session.progress() + "% | " + session.summary() + "]";
        ServerLevel level = server.getLevel(key);
        if (level == null)
            return "não existe neste servidor";
        DimensionBaselineData data = DimensionBaselineData.get(level);
        if (!data.hasPendingWork())
            return "sem alterações";
        String pending = " [" + data.pendingBlocks() + " bloco(s) alterado(s)]";
        Slot slot = SLOTS.get(key);
        int wait = slot == null ? 0 : slot.resumeAt - server.getTickCount();
        if (wait > TICKS_PER_SECOND)
            return "com alterações (nova tentativa em " + wait / TICKS_PER_SECOND + "s)" + pending;
        return (config(server).mode() == RestorationMode.EMPTY_DIMENSION
                ? "com alterações (esperando ficar vazia)"
                : "com alterações (esperando os jogadores se afastarem)") + pending;
    }

    static int activeSessions() {
        int count = 0;
        for (Slot slot : SLOTS.values())
            if (slot.session != null)
                count++;
        return count;
    }

    private static ResetResult checkIdle(MinecraftServer server, ResourceKey<Level> key) {
        if (!config(server).dimensions().contains(key))
            return ResetResult.NOT_MANAGED;
        return session(key) == null ? ResetResult.OK : ResetResult.BUSY;
    }

    private static Slot slot(ResourceKey<Level> key) {
        return SLOTS.computeIfAbsent(key, ignored -> new Slot());
    }

    private static SelectiveResetSession session(ResourceKey<Level> key) {
        Slot slot = SLOTS.get(key);
        return slot == null ? null : slot.session;
    }

    private static void startIfReady(MinecraftServer server, ResourceKey<Level> key, boolean scan) {
        ServerLevel level = server.getLevel(key);
        if (level == null)
            return;
        Slot slot = slot(key);
        if (slot.session != null || server.getTickCount() < slot.resumeAt)
            return;
        DimensionBaselineData data = DimensionBaselineData.get(level);
        if (!data.hasPendingWork())
            return;
        boolean ready = level.players().isEmpty() || config.mode() == RestorationMode.PROXIMITY && scan
                && SelectiveResetSession.hasWorkAwayFromPlayers(level, data, config.value(Setting.RADIUS));
        if (ready)
            start(server, level, slot, false);
    }

    private static void start(MinecraftServer server, ServerLevel level, Slot slot, boolean forced) {
        RestorationMode mode = config.mode();
        slot.session = new SelectiveResetSession(level, mode, config.value(Setting.RADIUS), forced);
        ResourceLocation id = level.dimension().location();
        LOGGER.info("[DimensionReset] Reset de {} iniciado (modo {}{}).", id, mode.ordinal(), forced ? ", forçado" : "");
        if (mode == RestorationMode.EMPTY_DIMENSION && !slot.reported)
            broadcast(server, "§e[Dimensões] §f" + id + (slot.attempts == 0
                    ? " está sendo restaurada..."
                    : " ainda está sendo restaurada. Tentando de novo."));
    }

    private static void runSessions(MinecraftServer server, boolean serverHasTime) {
        int active = activeSessions();
        if (active == 0)
            return;
        long slice = config.value(Setting.BUDGET_MILLIS) * 1_000_000L / active / (serverHasTime ? 1 : 2);
        long deadline = System.nanoTime();
        for (Slot slot : SLOTS.values()) {
            SelectiveResetSession session = slot.session;
            if (session == null)
                continue;
            deadline += slice;
            try {
                if (session.isLocked())
                    expel(server, session.level(), LOCKED_MESSAGE);
                if (session.tick(new SelectiveResetSession.Budget(deadline)))
                    finish(server, slot);
            } catch (Exception ex) {
                ResourceLocation id = session.level().dimension().location();
                LOGGER.error("[DimensionReset] Erro inesperado ao restaurar {}; dimensão destravada.", id, ex);
                abort(slot);
                giveUp(server, slot, "§c[Dimensões] §f" + id + " teve um erro na restauração. "
                        + "O acesso foi liberado e vamos tentar de novo (detalhes no log).");
            }
        }
    }

    private static void finish(MinecraftServer server, Slot slot) {
        SelectiveResetSession session = slot.session;
        slot.session = null;
        slot.resumeAt = server.getTickCount() + RESTART_COOLDOWN_TICKS;
        ResourceLocation id = session.level().dimension().location();
        LOGGER.info("[DimensionReset] Reset de {} concluído em {}ms ({} tick(s)): {}.",
                id, session.elapsedMillis(), session.ticks(), session.summary());

        if (session.failedChunks() > 0) {
            if (++slot.attempts < MAX_ATTEMPTS)
                start(server, session.level(), slot, session.forced());
            else
                giveUp(server, slot, "§c[Dimensões] §f" + id + " não foi totalmente restaurada depois de " + MAX_ATTEMPTS
                        + " tentativas (detalhes no log). O acesso foi liberado, mas ainda há alterações.");
            return;
        }
        slot.attempts = 0;
        slot.reported = false;
        if (session.mode() == RestorationMode.EMPTY_DIMENSION && !DimensionBaselineData.get(session.level()).hasPendingWork())
            broadcast(server, "§a[Dimensões] §f" + id + " foi restaurada e já está liberada.");
    }

    private static void giveUp(MinecraftServer server, Slot slot, String message) {
        slot.attempts = 0;
        slot.resumeAt = server.getTickCount() + FAILURE_COOLDOWN_TICKS;
        if (slot.reported)
            return;
        slot.reported = true;
        Component component = Component.literal(message);
        for (ServerPlayer player : server.getPlayerList().getPlayers())
            if (player.hasPermissions(Ironganancioso.OWNER_PERMISSION_LEVEL))
                player.sendSystemMessage(component);
    }

    private static void abort(Slot slot) {
        SelectiveResetSession session = slot.session;
        slot.session = null;
        if (session == null)
            return;
        try {
            session.abort();
        } catch (Exception ex) {
            LOGGER.warn("[DimensionReset] Falha ao cancelar o reset de {}.", session.level().dimension().location(), ex);
        }
    }

    private static void abortAll() {
        SLOTS.values().forEach(DimensionResetManager::abort);
    }

    private static void broadcast(MinecraftServer server, String message) {
        server.getPlayerList().broadcastSystemMessage(Component.literal(message), false);
    }

    private static void expel(MinecraftServer server, ServerLevel level, Component message) {
        if (level.players().isEmpty())
            return;
        ServerLevel overworld = server.overworld();
        BlockPos spawn = overworld.getSharedSpawnPos();
        for (ServerPlayer player : List.copyOf(level.players())) {
            if (player.isDeadOrDying())
                continue;
            player.teleportTo(overworld, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, overworld.getSharedSpawnAngle(), 0F);
            player.connection.send(new ClientboundPlayerAbilitiesPacket(player.getAbilities()));
            for (MobEffectInstance effect : player.getActiveEffects())
                player.connection.send(new ClientboundUpdateMobEffectPacket(player.getId(), effect));
            player.connection.send(new ClientboundLevelEventPacket(PORTAL_SOUND_EVENT, spawn, 0, false));
            player.sendSystemMessage(message);
        }
    }

    private static final class Slot {
        private SelectiveResetSession session;
        private int attempts;
        private int resumeAt;
        private boolean reported;
    }
}
