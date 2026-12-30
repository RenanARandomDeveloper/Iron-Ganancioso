package net.renan.ironganancioso.menu;

import net.minecraft.server.level.ServerPlayer;

import java.util.function.BiConsumer;

public record MenuPage(MenuView.Tab tab, BiConsumer<Menu, ServerPlayer> body) {
    public MenuPage(String id, String title, String icon, String description, BiConsumer<Menu, ServerPlayer> body) {
        this(new MenuView.Tab(id, title, icon, description), body);
    }
}
