package net.renan.ironganancioso.menu.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.renan.ironganancioso.menu.MenuView.Style;

import java.util.function.BooleanSupplier;

final class FlatButton extends AbstractButton {
    private final Style style;
    private final Runnable action;
    ItemStack icon = ItemStack.EMPTY;
    BooleanSupplier confirming = () -> false;

    FlatButton(int x, int y, int w, int h, String label, Style style, Runnable action) {
        super(x, y, w, h, Component.literal(label));
        this.style = style;
        this.action = action;
    }

    @Override
    public void onPress() {
        action.run();
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        boolean hover = isHoveredOrFocused();
        if (style == Style.ON || style == Style.OFF) {
            boolean on = style == Style.ON;
            Theme.box(graphics, getX(), getY(), width, height, on ? Theme.ON : Theme.CONTROL, hover ? Theme.TEXT : Theme.BORDER);
            int knob = height - 6;
            int x = on ? getX() + width - knob - 3 : getX() + 3;
            graphics.fill(x, getY() + 3, x + knob, getY() + 3 + knob, on ? Theme.TEXT : Theme.MUTED);
            return;
        }
        boolean armed = confirming.getAsBoolean();
        int fill = armed ? Theme.DANGER : style == Style.PRIMARY ? Theme.ACCENT : hover ? Theme.HOVER : Theme.CONTROL;
        int border = style == Style.DANGER ? Theme.DANGER : hover ? Theme.ACCENT : Theme.BORDER;
        Theme.box(graphics, getX(), getY(), width, height, fill, border);

        Font font = Minecraft.getInstance().font;
        Component label = armed ? Component.literal("Confirmar?") : getMessage();
        int textY = getY() + (height - 8) / 2;
        int color = !armed && style == Style.PRIMARY ? Theme.FIELD : Theme.TEXT;
        String text = font.plainSubstrByWidth(label.getString(), width - (icon.isEmpty() ? 4 : 24));
        int textX = icon.isEmpty() ? getX() + (width - font.width(text)) / 2 : getX() + 22;
        if (!icon.isEmpty())
            graphics.renderItem(icon, getX() + 3, getY() + (height - 16) / 2);
        graphics.drawString(font, text, textX, textY, color, false);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
