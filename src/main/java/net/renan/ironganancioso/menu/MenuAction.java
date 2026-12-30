package net.renan.ironganancioso.menu;

import net.minecraft.network.FriendlyByteBuf;

import java.util.HashMap;
import java.util.Map;

public record MenuAction(String page, String action, Map<String, String> values) {
    private static final int MAX_VALUES = 64;

    public static MenuAction read(FriendlyByteBuf buffer) {
        String page = buffer.readUtf(64);
        String action = buffer.readUtf(256);
        Map<String, String> values = buffer.readMap(
                FriendlyByteBuf.<Map<String, String>>limitValue(HashMap::new, MAX_VALUES),
                in -> in.readUtf(64), FriendlyByteBuf::readUtf);
        return new MenuAction(page, action, values);
    }

    public void write(FriendlyByteBuf buffer) {
        buffer.writeUtf(page);
        buffer.writeUtf(action);
        buffer.writeMap(values, FriendlyByteBuf::writeUtf, FriendlyByteBuf::writeUtf);
    }
}
