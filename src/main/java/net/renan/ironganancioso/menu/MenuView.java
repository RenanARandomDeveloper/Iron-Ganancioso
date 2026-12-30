package net.renan.ironganancioso.menu;

import net.minecraft.network.FriendlyByteBuf;

import java.util.List;

public record MenuView(boolean open, String page, List<Tab> tabs, List<Row> rows, String message) {
    public static MenuView read(FriendlyByteBuf buffer) {
        return new MenuView(buffer.readBoolean(), buffer.readUtf(),
                buffer.readList(in -> new Tab(in.readUtf(), in.readUtf(), in.readUtf(), in.readUtf())),
                buffer.readList(in -> new Row(in.readEnum(Kind.class), in.readUtf(), in.readUtf(), in.readUtf(),
                        in.readNullable(f -> new Field(f.readUtf(), f.readUtf(), f.readEnum(Suggest.class), f.readUtf(),
                                f.readList(FriendlyByteBuf::readUtf), f.readList(FriendlyByteBuf::readUtf),
                                f.readList(FriendlyByteBuf::readUtf))),
                        in.readList(b -> new Btn(b.readUtf(), b.readUtf(), b.readUtf(), b.readEnum(Style.class))))),
                buffer.readUtf());
    }

    public void write(FriendlyByteBuf buffer) {
        buffer.writeBoolean(open);
        buffer.writeUtf(page);
        buffer.writeCollection(tabs, (out, tab) -> {
            out.writeUtf(tab.id());
            out.writeUtf(tab.title());
            out.writeUtf(tab.icon());
            out.writeUtf(tab.description());
        });
        buffer.writeCollection(rows, (out, row) -> {
            out.writeEnum(row.kind());
            out.writeUtf(row.icon());
            out.writeUtf(row.text());
            out.writeUtf(row.hint());
            out.writeNullable(row.field(), (o, field) -> {
                o.writeUtf(field.id());
                o.writeUtf(field.value());
                o.writeEnum(field.suggest());
                o.writeUtf(field.action());
                o.writeCollection(field.presets(), FriendlyByteBuf::writeUtf);
                o.writeCollection(field.options(), FriendlyByteBuf::writeUtf);
                o.writeCollection(field.selected(), FriendlyByteBuf::writeUtf);
            });
            out.writeCollection(row.buttons(), (o, button) -> {
                o.writeUtf(button.id());
                o.writeUtf(button.label());
                o.writeUtf(button.hint());
                o.writeEnum(button.style());
            });
        });
        buffer.writeUtf(message);
    }

    public enum Kind {SECTION, TEXT, TOGGLE, CHOICE, FIELD, PICKER, BUTTONS, ENTRY, HELP}

    public enum Suggest {TEXT, PLAYER, ITEM, BLOCK, DIMENSION, ADVANCEMENT}

    public enum Style {NORMAL, PRIMARY, DANGER, ON, OFF}

    public record Tab(String id, String title, String icon, String description) {
    }

    public record Field(String id, String value, Suggest suggest, String action,
                        List<String> presets, List<String> options, List<String> selected) {
    }

    public record Btn(String id, String label, String hint, Style style) {
        public Btn hint(String text) {
            return new Btn(id, label, text, style);
        }

        public Btn primary() {
            return as(Style.PRIMARY);
        }

        public Btn danger() {
            return as(Style.DANGER);
        }

        Btn as(Style next) {
            return new Btn(id, label, hint, next);
        }
    }

    public record Row(Kind kind, String icon, String text, String hint, Field field, List<Btn> buttons) {
    }
}
