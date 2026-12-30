package net.renan.ironganancioso.xp.client;

public final class XpClientState {
    private static int percent;
    private static long ticks;

    private XpClientState() {
    }

    public static void update(int newPercent, long newTicks) {
        percent = newPercent;
        ticks = newTicks;
    }

    static void tick() {
        if (ticks > 0L)
            ticks--;
    }

    static int percent() {
        return percent;
    }

    static long ticks() {
        return ticks;
    }
}
