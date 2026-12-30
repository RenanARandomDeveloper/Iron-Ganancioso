package net.renan.ironganancioso.menu.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.renan.ironganancioso.menu.MenuView.Style;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

final class PickerScreen extends Screen {
    private static final int CELL = 20;
    final ConfigScreen parent;
    private final List<Entry> entries;
    private final boolean grid;
    private final boolean keepOpen;
    private final Supplier<Collection<String>> selected;
    private final Consumer<String> onPick;
    private List<Entry> shown;
    private String query = "";
    private int scroll;
    private int left, top, panelWidth, panelHeight, columns, rows;

    PickerScreen(ConfigScreen parent, String title, List<Entry> entries, boolean grid, boolean keepOpen,
                 Supplier<Collection<String>> selected, Consumer<String> onPick) {
        super(Component.literal(title));
        this.parent = parent;
        this.entries = entries;
        this.shown = entries;
        this.grid = grid;
        this.keepOpen = keepOpen;
        this.selected = selected;
        this.onPick = onPick;
    }

    @Override
    protected void init() {
        panelWidth = Math.min(width - 16, 9 * CELL * 2 + 16);
        panelHeight = Math.min(height - 16, 240);
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        columns = grid ? (panelWidth - 16) / CELL : 1;
        rows = (panelHeight - 66) / CELL;

        EditBox search = new EditBox(font, left + 8, top + 20, panelWidth - 16, 16, Component.literal("Buscar"));
        search.setHint(Component.literal("Busque por nome, ID ou @mod"));
        search.setValue(query);
        search.setResponder(value -> {
            query = value.toLowerCase(Locale.ROOT).trim();
            shown = entries.stream().filter(entry -> entry.matches(query)).toList();
            scroll = 0;
        });
        addRenderableWidget(search);
        setInitialFocus(search);
        addRenderableWidget(new FlatButton(left + panelWidth - 62, top + panelHeight - 24, 54, 18, "Concluir",
                Style.PRIMARY, this::onClose));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        Theme.box(graphics, left, top, panelWidth, panelHeight, Theme.PANEL, Theme.ACCENT);
        graphics.drawString(font, title, left + 8, top + 7, Theme.ACCENT);
        super.render(graphics, mouseX, mouseY, partialTick);

        Collection<String> chosen = selected.get();
        Entry hovered = null;
        int first = scroll * columns;
        for (int i = first; i < Math.min(shown.size(), first + rows * columns); i++) {
            Entry entry = shown.get(i);
            int x = left + 8 + (i - first) % columns * CELL;
            int y = top + 40 + (i - first) / columns * CELL;
            int w = grid ? CELL : panelWidth - 16;
            boolean over = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + CELL;
            boolean marked = chosen.contains(entry.id());
            if (marked || over)
                graphics.fill(x, y, x + w, y + CELL, marked ? Theme.ON : Theme.HOVER);
            graphics.renderItem(entry.icon(), x + 2, y + 2);
            if (!grid)
                graphics.drawString(font, entry.name() + (marked ? " §a✔" : ""), x + 24, y + 6, 0xFFFFFF);
            if (over)
                hovered = entry;
        }

        String footer = shown.isEmpty() ? "Nada encontrado" : shown.size() + " resultado(s)"
                + (keepOpen ? " • clique para marcar ou desmarcar" : "");
        graphics.drawString(font, font.plainSubstrByWidth(footer, panelWidth - 78), left + 8, top + panelHeight - 22, Theme.MUTED);
        graphics.drawString(font, font.plainSubstrByWidth(parent.message(), panelWidth - 78), left + 8, top + panelHeight - 11, Theme.TEXT);
        if (hovered != null)
            graphics.renderComponentTooltip(font, List.of(Component.literal(hovered.name()),
                    Component.literal("§8" + hovered.id())), mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int x = (int) mouseX - left - 8;
        int y = (int) mouseY - top - 40;
        if (button == 0 && x >= 0 && y >= 0 && y < rows * CELL && x < (grid ? columns * CELL : panelWidth - 16)) {
            int index = scroll * columns + y / CELL * columns + (grid ? x / CELL : 0);
            if (index < shown.size()) {
                onPick.accept(shown.get(index).id());
                if (!keepOpen)
                    onClose();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        int totalRows = (shown.size() + columns - 1) / columns;
        scroll = Mth.clamp(scroll - (int) Math.signum(delta), 0, Math.max(0, totalRows - rows));
        return true;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    record Entry(String id, ItemStack icon, String name) {
        boolean matches(String query) {
            if (query.startsWith("@") && id.indexOf(':') > 0)
                return id.startsWith(query.substring(1));
            return name.toLowerCase(Locale.ROOT).contains(query) || id.toLowerCase(Locale.ROOT).contains(query);
        }
    }
}
