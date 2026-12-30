package net.renan.ironganancioso.menu.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;
import net.renan.ironganancioso.Network;
import net.renan.ironganancioso.menu.MenuAction;
import net.renan.ironganancioso.menu.MenuView;
import net.renan.ironganancioso.menu.MenuView.*;

import java.util.*;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class ConfigScreen extends Screen {
    private static final int SIDEBAR = 112;
    private static final int HEADER = 30;
    private static final int FOOTER = 20;
    private static final int CONTROL = 20;
    private final Map<String, String> typed = new HashMap<>();
    private final Map<String, String> sent = new HashMap<>();
    private final Map<EditBox, Field> inputs = new LinkedHashMap<>();
    private final Map<AbstractWidget, Integer> content = new LinkedHashMap<>();
    private final List<Consumer<GuiGraphics>> drawings = new ArrayList<>();
    private final Set<Integer> openHelp = new HashSet<>();
    private MenuView view;
    private int helpCount;
    private int sectionTop;
    private int left, top, panelWidth, panelHeight;
    private int contentX, viewTop, viewBottom, contentBottom;
    private int scroll;
    private boolean dragging;
    private String armed = "";
    private String focus = "";

    private ConfigScreen(MenuView view) {
        super(Component.literal("Iron Ganancioso"));
        this.view = view;
    }

    public static void show(MenuView view) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof PickerScreen picker) {
            picker.parent.apply(view);
        } else if (minecraft.screen instanceof ConfigScreen screen) {
            screen.apply(view);
            screen.rebuildWidgets();
        } else if (view.open()) {
            minecraft.setScreen(new ConfigScreen(view));
        }
    }

    private static Map<String, String> values(MenuView view) {
        return view.rows().stream().map(Row::field).filter(Objects::nonNull)
                .collect(Collectors.toMap(Field::id, Field::value, (first, second) -> first));
    }

    private static List<String> names(String text) {
        return new ArrayList<>(Arrays.stream(text.split("[,\\s]+")).filter(name -> !name.isEmpty()).toList());
    }

    private void apply(MenuView next) {
        if (next.page().equals(view.page())) {
            Map<String, String> before = values(view);
            values(next).forEach((id, value) -> {
                if (!value.equals(before.get(id)))
                    typed.remove(id);
            });
            Field focused = focusedField();
            focus = focused == null ? "" : focused.id();
        } else {
            typed.clear();
            openHelp.clear();
            scroll = 0;
            focus = "";
        }
        view = next;
        armed = "";
        sent.clear();
    }

    String message() {
        return view.message();
    }

    @Override
    protected void init() {
        drawings.clear();
        inputs.clear();
        content.clear();
        helpCount = 0;
        panelWidth = Math.min(width - 12, 540);
        panelHeight = Math.min(height - 12, 330);
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        contentX = left + SIDEBAR;
        viewTop = top + HEADER;
        viewBottom = top + panelHeight - FOOTER;
        sidebar();

        int cardX = contentX + 6;
        int cardWidth = panelWidth - SIDEBAR - 16;
        int y = viewTop;
        int cardTop = -1;
        for (Row row : view.rows()) {
            if (row.kind() == Kind.SECTION) {
                card(cardX, cardTop, cardWidth, y);
                y += 6;
                cardTop = y;
                sectionTop = y;
            }
            y = row(row, cardX + 8, y, cardWidth - 16);
        }
        card(cardX, cardTop, cardWidth, y);
        contentBottom = y + 12;
        scrollTo(scroll);
    }

    private void sidebar() {
        int y = viewTop + 4;
        for (Tab tab : view.tabs()) {
            boolean current = tab.id().equals(view.page());
            FlatButton button = new FlatButton(left + 5, y, SIDEBAR - 10, CONTROL, tab.title(),
                    current ? Style.PRIMARY : Style.NORMAL, () -> send(tab.id(), "", Map.of()));
            button.icon = Icons.of(tab.icon());
            button.setTooltip(Tooltip.create(Component.literal(tab.description())));
            addRenderableWidget(button);
            y += CONTROL + 2;
        }
        addRenderableWidget(new FlatButton(left + 5, top + panelHeight - 19, SIDEBAR - 10, 16, "⟳ Atualizar",
                Style.NORMAL, () -> send(view.page(), "", Map.of())));
    }

    private void card(int x, int y, int w, int bottom) {
        if (y >= 0)
            drawings.add(0, graphics -> Theme.box(graphics, x, y, w, bottom - y + 4, Theme.CARD, Theme.BORDER));
    }

    private int row(Row row, int x, int y, int w) {
        return switch (row.kind()) {
            case SECTION -> section(row, x, y, w);
            case HELP -> help(row, x, y, w);
            case TEXT -> y + text(row.text(), x, y + 3, w, Theme.MUTED) + 6;
            case BUTTONS -> y + buttons(row.buttons(), x, y + 2, w) + 4;
            case ENTRY -> entry(row, x, y, w);
            case PICKER -> {
                place(new FlatButton(x, y + 2, w, CONTROL, "+ " + row.text(), Style.PRIMARY,
                        () -> openPicker(row.text(), row.field())));
                yield y + CONTROL + 4;
            }
            case TOGGLE, CHOICE, FIELD -> setting(row, x, y, w);
        };
    }

    private int section(Row row, int x, int y, int w) {
        ItemStack icon = Icons.of(row.icon());
        int textX = icon.isEmpty() ? x : x + 20;
        String title = row.text().isEmpty() ? Icons.name(row.icon()).getString() : row.text();
        int room = x + w - textX - 46;
        if (!icon.isEmpty())
            drawings.add(graphics -> graphics.renderItem(icon, x, y + 6));
        int height = 7 + text("§l" + title, textX, y + 7, room, Theme.ACCENT);
        if (!row.hint().isEmpty())
            height += 1 + text(row.hint(), textX, y + height + 1, room, Theme.MUTED);
        return y + Math.max(height, icon.isEmpty() ? 0 : 22) + 5;
    }

    private int help(Row row, int x, int y, int w) {
        int key = helpCount++;
        boolean open = openHelp.contains(key);
        place(new FlatButton(x + w - 40, sectionTop + 4, 40, 14, "Ajuda", open ? Style.PRIMARY : Style.NORMAL,
                () -> toggleHelp(key)));
        if (!open)
            return y;
        List<FormattedCharSequence> lines = row.text().lines()
                .flatMap(line -> font.split(Component.literal(line), w - 12).stream())
                .toList();
        int height = lines.size() * 10 + 8;
        drawings.add(graphics -> {
            Theme.box(graphics, x, y, w, height, Theme.FIELD, Theme.ACCENT);
            draw(graphics, lines, x + 6, y + 5, Theme.TEXT);
        });
        return y + height + 6;
    }

    private void toggleHelp(int key) {
        if (!openHelp.remove(key))
            openHelp.add(key);
        focus = "";
        rebuildWidgets();
    }

    private int setting(Row row, int x, int y, int w) {
        int labelWidth = row.kind() == Kind.TOGGLE ? w - 40 : Math.max(96, w * 2 / 5);
        int textHeight = text(row.text(), x, y + 6, labelWidth - 6, Theme.TEXT);
        if (!row.hint().isEmpty())
            textHeight += text(row.hint(), x, y + 6 + textHeight, labelWidth - 6, Theme.MUTED);
        int controlHeight = switch (row.kind()) {
            case TOGGLE -> {
                Btn spec = row.buttons().get(0);
                place(new FlatButton(x + w - 32, y + 2, 32, 16, "", spec.style(), () -> press(spec)));
                yield CONTROL;
            }
            case CHOICE -> buttons(row.buttons(), x + labelWidth, y + 2, w - labelWidth);
            default -> field(row, x + labelWidth, y + 2, w - labelWidth);
        };
        return y + Math.max(controlHeight, textHeight + 6) + 6;
    }

    private int field(Row row, int x, int y, int w) {
        Field field = row.field();
        String value = typed.getOrDefault(field.id(), field.value());
        if (field.suggest() == Suggest.PLAYER) {
            box(field, value, x, y, w - 52);
            place(new FlatButton(x + w - 48, y, 48, CONTROL, "Online", Style.NORMAL, () -> openPicker(row.text(), field)));
            return CONTROL;
        }
        if (field.suggest() != Suggest.TEXT) {
            List<String> chosen = names(value);
            String label = chosen.isEmpty() ? "Escolher..." : chosen.size() == 1
                    ? Icons.name(value).getString() : chosen.size() + " selecionadas";
            FlatButton button = new FlatButton(x, y, w, CONTROL, label, Style.NORMAL, () -> openPicker(row.text(), field));
            button.icon = Icons.of(chosen.isEmpty() ? "" : chosen.get(0));
            if (chosen.size() > 1)
                button.setTooltip(Tooltip.create(Component.literal(String.join("\n", chosen))));
            place(button);
            return CONTROL;
        }
        int chips = field.presets().stream().mapToInt(preset -> font.width(preset) + 12).sum();
        boolean wrap = w - chips < 56;
        EditBox box = box(field, value, x, y, wrap || chips == 0 ? w : w - chips - 2);
        int chipX = x + w - chips + 2;
        for (String preset : field.presets()) {
            int chipWidth = font.width(preset) + 10;
            place(new FlatButton(chipX, wrap ? y + CONTROL + 2 : y, chipWidth, CONTROL, preset, Style.NORMAL, () -> {
                box.setValue(preset);
                commit(field);
            }));
            chipX += chipWidth + 2;
        }
        return wrap && chips > 0 ? CONTROL * 2 + 2 : CONTROL;
    }

    private EditBox box(Field field, String value, int x, int y, int w) {
        EditBox box = new EditBox(font, x + 5, y + 6, w - 10, 10, Component.literal(field.id()));
        box.setBordered(false);
        box.setMaxLength(256);
        box.setValue(value);
        box.setResponder(changed -> typed.put(field.id(), changed));
        drawings.add(graphics -> Theme.box(graphics, x, y, w, CONTROL, Theme.FIELD,
                box.isFocused() ? Theme.ACCENT : Theme.BORDER));
        inputs.put(box, field);
        place(box);
        if (field.id().equals(focus))
            setFocused(box);
        return box;
    }

    private int buttons(List<Btn> specs, int x, int y, int w) {
        List<List<Btn>> lines = new ArrayList<>();
        int used = w + 1;
        for (Btn spec : specs) {
            int needed = buttonWidth(spec, w);
            if (used + needed > w) {
                lines.add(new ArrayList<>());
                used = 0;
            }
            lines.get(lines.size() - 1).add(spec);
            used += needed + 4;
        }
        int lineY = y;
        for (List<Btn> line : lines) {
            int cursor = x + w - line.stream().mapToInt(spec -> buttonWidth(spec, w) + 4).sum() + 4;
            for (Btn spec : line) {
                button(spec, cursor, lineY, buttonWidth(spec, w));
                cursor += buttonWidth(spec, w) + 4;
            }
            lineY += CONTROL + 3;
        }
        return lineY - y - 3;
    }

    private int buttonWidth(Btn spec, int max) {
        return Math.min(max, Math.max(CONTROL, font.width(spec.label()) + 14));
    }

    private void button(Btn spec, int x, int y, int w) {
        FlatButton button = new FlatButton(x, y, w, CONTROL, spec.label(), spec.style(), () -> press(spec));
        button.confirming = () -> armed.equals(spec.id());
        if (!spec.hint().isEmpty())
            button.setTooltip(Tooltip.create(Component.literal(spec.hint())));
        place(button);
    }

    private void press(Btn spec) {
        if (spec.style() == Style.DANGER && !armed.equals(spec.id())) {
            armed = spec.id();
            return;
        }
        armed = "";
        send(view.page(), spec.id(), Map.of());
    }

    private int entry(Row row, int x, int y, int w) {
        ItemStack icon = Icons.of(row.icon());
        int textX = icon.isEmpty() ? x : x + 22;
        int buttonsWidth = row.buttons().stream().mapToInt(spec -> buttonWidth(spec, w) + 4).sum();
        String title = row.text().isEmpty() ? Icons.name(row.icon()).getString() : row.text();
        String hint = row.text().isEmpty() ? row.icon() : row.hint();
        drawings.add(graphics -> {
            graphics.fill(x, y, x + w, y + 1, Theme.BORDER);
            graphics.renderItem(icon, x, y + 4);
        });
        int textWidth = x + w - textX - buttonsWidth - 4;
        int height = text(title, textX, y + 5, textWidth, Theme.TEXT);
        if (!hint.isEmpty())
            height += text(hint, textX, y + 5 + height, textWidth, Theme.MUTED);
        if (!row.buttons().isEmpty())
            buttons(row.buttons(), x + w - buttonsWidth, y + 4, buttonsWidth);
        return y + Math.max(26, height + 8);
    }

    private int text(String text, int x, int y, int maxWidth, int color) {
        if (text.isEmpty())
            return 0;
        List<FormattedCharSequence> lines = font.split(Component.literal(text), maxWidth);
        drawings.add(graphics -> draw(graphics, lines, x, y, color));
        return lines.size() * 10;
    }

    private void draw(GuiGraphics graphics, List<FormattedCharSequence> lines, int x, int y, int color) {
        for (int i = 0; i < lines.size(); i++)
            graphics.drawString(font, lines.get(i), x, y + i * 10, color, false);
    }

    private void place(AbstractWidget widget) {
        content.put(addWidget(widget), widget.getY());
    }

    private void scrollTo(int target) {
        scroll = Mth.clamp(target, 0, Math.max(0, contentBottom - viewBottom));
        content.forEach((widget, y) -> {
            widget.setY(y - scroll);
            widget.visible = widget.getY() + widget.getHeight() > viewTop && widget.getY() < viewBottom;
        });
    }

    private void commit(Field field) {
        String value = typed.get(field.id());
        if (!field.action().isEmpty() && value != null && !value.equals(field.value())
                && !value.equals(sent.put(field.id(), value)))
            send(view.page(), field.action(), Map.of());
    }

    private void commit() {
        Field focused = focusedField();
        if (focused != null)
            commit(focused);
    }

    private Field focusedField() {
        return getFocused() instanceof EditBox box ? inputs.get(box) : null;
    }

    private void send(String page, String action, Map<String, String> overrides) {
        Map<String, String> values = new HashMap<>(values(view));
        values.putAll(typed);
        values.putAll(overrides);
        Network.CHANNEL.sendToServer(new MenuAction(page, action, values));
    }

    private void openPicker(String title, Field field) {
        String id = field.id();
        boolean list = !field.action().isEmpty();
        boolean many = field.suggest() == Suggest.PLAYER || field.suggest() == Suggest.ADVANCEMENT;
        boolean grid = field.suggest() == Suggest.ITEM || field.suggest() == Suggest.BLOCK;

        Consumer<String> pick;
        if (list)
            pick = chosen -> send(view.page(), field.action(), Map.of(id, chosen));
        else if (many)
            pick = name -> {
                List<String> names = names(typed.getOrDefault(id, field.value()));
                if (!names.remove(name))
                    names.add(name);
                typed.put(id, String.join(" ", names));
            };
        else
            pick = chosen -> typed.put(id, chosen);

        minecraft.setScreen(new PickerScreen(this, title, entries(field), grid, list || many, () -> {
            if (many)
                return names(typed.getOrDefault(id, field.value()));
            if (!list)
                return List.of(typed.getOrDefault(id, field.value()));
            return view.rows().stream()
                    .map(Row::field)
                    .filter(other -> other != null && other.id().equals(id))
                    .flatMap(other -> other.selected().stream())
                    .toList();
        }, pick));
    }

    private List<PickerScreen.Entry> entries(Field field) {
        if (field.suggest() == Suggest.PLAYER) {
            ItemStack head = new ItemStack(Items.PLAYER_HEAD);
            return Stream.concat(Stream.of("@a"), minecraft.player.connection.getOnlinePlayers().stream()
                            .map(info -> info.getProfile().getName()))
                    .map(name -> new PickerScreen.Entry(name, head, name.equals("@a") ? "Todos online (@a)" : name))
                    .toList();
        }
        Stream<String> ids = !field.options().isEmpty() ? field.options().stream()
                : field.suggest() == Suggest.DIMENSION
                ? minecraft.player.connection.levels().stream().map(key -> key.location().toString())
                : ForgeRegistries.ITEMS.getKeys().stream().map(Object::toString).filter(id -> !id.equals("minecraft:air"));
        return ids.sorted()
                .map(id -> new PickerScreen.Entry(id, Icons.of(id), Icons.name(id).getString()))
                .toList();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!(getFocused() instanceof EditBox box && box.isMouseOver(mouseX, mouseY)))
            commit();
        if (mouseX >= left + panelWidth - 8 && mouseX < left + panelWidth && mouseY >= viewTop && mouseY < viewBottom) {
            dragging = true;
            return mouseDragged(mouseX, mouseY, button, 0, 0);
        }
        if (mouseX >= contentX && (mouseY < viewTop || mouseY >= viewBottom))
            return false;
        for (EditBox input : inputs.keySet())
            if (input.visible && mouseX >= input.getX() - 5 && mouseX < input.getX() + input.getWidth() + 5
                    && mouseY >= input.getY() - 6 && mouseY < input.getY() + 14) {
                setFocused(input);
                input.mouseClicked(mouseX, input.getY() + 1, button);
                return true;
            }
        if (super.mouseClicked(mouseX, mouseY, button))
            return true;
        setFocused(null);
        armed = "";
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (!dragging)
            return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        double ratio = (mouseY - viewTop) / (viewBottom - viewTop);
        scrollTo((int) (ratio * (contentBottom - viewTop) - (viewBottom - viewTop) / 2.0));
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        dragging = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        scrollTo(scroll - (int) (delta * 24));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER || key == InputConstants.KEY_TAB)
            commit();
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public void onClose() {
        commit();
        super.onClose();
    }

    @Override
    public void tick() {
        inputs.keySet().forEach(EditBox::tick);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        int right = left + panelWidth;
        int bottom = top + panelHeight;
        Theme.box(graphics, left, top, panelWidth, panelHeight, Theme.PANEL, Theme.BORDER);
        graphics.fill(left + 1, top + 1, right - 1, viewTop, Theme.BAR);
        graphics.fill(left + 1, viewTop, contentX, bottom - 1, Theme.BAR);
        graphics.fill(left + 1, viewTop - 1, right - 1, viewTop, Theme.ACCENT);

        graphics.drawString(font, "§lIron Ganancioso", left + 9, top + 11, Theme.ACCENT);
        view.tabs().stream().filter(tab -> tab.id().equals(view.page())).findFirst().ifPresent(tab -> {
            int room = panelWidth - SIDEBAR - 12;
            graphics.drawString(font, "§l" + tab.title(), contentX + 6, top + 6, Theme.TEXT);
            graphics.drawString(font, font.plainSubstrByWidth(tab.description(), room), contentX + 6, top + 17, Theme.MUTED);
        });

        graphics.enableScissor(contentX, viewTop, right - 1, viewBottom);
        graphics.pose().pushPose();
        graphics.pose().translate(0, -scroll, 0);
        drawings.forEach(drawing -> drawing.accept(graphics));
        graphics.pose().popPose();
        int hoverY = mouseY >= viewTop && mouseY < viewBottom ? mouseY : -1;
        content.keySet().forEach(widget -> widget.render(graphics, mouseX, hoverY, partialTick));
        graphics.disableScissor();

        super.render(graphics, mouseX, mouseY, partialTick);

        int viewHeight = viewBottom - viewTop;
        int total = contentBottom - viewTop;
        if (total > viewHeight) {
            int bar = Math.max(16, viewHeight * viewHeight / total);
            int barY = viewTop + (viewHeight - bar) * scroll / (total - viewHeight);
            graphics.fill(right - 6, barY, right - 3, barY + bar, dragging ? Theme.ACCENT : Theme.HOVER);
        }

        String message = view.message();
        if (!message.isEmpty()) {
            int color = message.startsWith("§c") ? Theme.DANGER : message.startsWith("§e") ? Theme.ACCENT : Theme.ON;
            graphics.fill(contentX + 6, bottom - 16, contentX + 8, bottom - 4, color);
            graphics.drawString(font, font.plainSubstrByWidth(message, panelWidth - SIDEBAR - 20),
                    contentX + 13, bottom - 14, Theme.TEXT);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
