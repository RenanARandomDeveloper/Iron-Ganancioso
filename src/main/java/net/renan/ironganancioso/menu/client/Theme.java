package net.renan.ironganancioso.menu.client;

import net.minecraft.client.gui.GuiGraphics;

final class Theme {
    static final int PANEL = 0xF5121419;
    static final int BAR = 0xFF181B22;
    static final int CARD = 0xFF1C2029;
    static final int CONTROL = 0xFF2A303C;
    static final int HOVER = 0xFF373F4F;
    static final int FIELD = 0xFF0D0F13;
    static final int BORDER = 0xFF2E3442;
    static final int ACCENT = 0xFFD9A62E;
    static final int ON = 0xFF3BA55D;
    static final int DANGER = 0xFFB23B3B;
    static final int TEXT = 0xFFE8EAF0;
    static final int MUTED = 0xFF8E96A8;

    private Theme() {
    }

    static void box(GuiGraphics graphics, int x, int y, int w, int h, int fill, int border) {
        graphics.fill(x + 1, y, x + w - 1, y + h, border);
        graphics.fill(x, y + 1, x + w, y + h - 1, border);
        graphics.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
    }
}
