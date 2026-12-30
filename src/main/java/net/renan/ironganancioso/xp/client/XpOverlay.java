package net.renan.ironganancioso.xp.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.renan.ironganancioso.xp.XpBoost;

@Mod.EventBusSubscriber(value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class XpOverlay {
    private static final int MARGIN = 4;

    private static int cachedPercent;
    private static long cachedSeconds;
    private static Component cachedText = Component.empty();

    private XpOverlay() {
    }

    @SubscribeEvent
    public static void registerOverlay(RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("xp_boost", (gui, graphics, partialTick, screenWidth, screenHeight) -> render(graphics));
    }

    private static void render(GuiGraphics graphics) {
        Minecraft minecraft = Minecraft.getInstance();
        int percent = XpClientState.percent();
        if (percent == 0 || minecraft.player == null || minecraft.options.hideGui || minecraft.options.renderDebug)
            return;

        long ticks = XpClientState.ticks();
        long seconds = XpBoost.seconds(ticks);
        if (percent != cachedPercent || seconds != cachedSeconds) {
            cachedPercent = percent;
            cachedSeconds = seconds;
            cachedText = buildText(percent, seconds);
        }
        graphics.drawString(minecraft.font, cachedText, MARGIN, MARGIN, 0xFFFFFF);
    }

    private static Component buildText(int percent, long seconds) {
        Component time = seconds == XpBoost.INFINITE
                ? Component.translatable("hud.iron_ganancioso.infinite")
                : Component.literal(formatClock(seconds));
        ChatFormatting color = seconds == XpBoost.INFINITE || seconds > 60L ? ChatFormatting.WHITE
                : seconds > 10L ? ChatFormatting.YELLOW : ChatFormatting.RED;
        return Component.translatable("hud.iron_ganancioso.xp", XpBoost.label(percent))
                .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)
                .append(Component.literal("  |  ").withStyle(ChatFormatting.WHITE))
                .append(time.copy().withStyle(color));
    }

    private static String formatClock(long totalSeconds) {
        long hours = totalSeconds / 3600L;
        long minutes = (totalSeconds % 3600L) / 60L;
        long seconds = totalSeconds % 60L;
        return hours > 0
                ? String.format("%d:%02d:%02d", hours, minutes, seconds)
                : String.format("%02d:%02d", minutes, seconds);
    }
}
