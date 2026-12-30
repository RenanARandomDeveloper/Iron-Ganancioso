package net.renan.ironganancioso.rewards;

import net.minecraft.advancements.Advancement;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.item.ItemStack;
import net.renan.ironganancioso.core.TimeFormatUtil;
import net.renan.ironganancioso.itemdrop.WaitingList;
import net.renan.ironganancioso.xp.XpBoost;

import java.util.Arrays;
import java.util.UUID;
import java.util.stream.Stream;

record Reward(UUID id, Trigger trigger, int period, String advancements, ItemStack item, int percent, int seconds) {
    static Reward load(CompoundTag tag) {
        return new Reward(tag.getUUID("Id"), Trigger.valueOf(tag.getString("Trigger")), tag.getInt("Period"),
                tag.getString("Advancement"), ItemStack.of(tag.getCompound("Item")),
                tag.getInt("Percent"), tag.getInt("Seconds"));
    }

    static int playTime(ServerPlayer player) {
        return player.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME));
    }

    private static boolean completed(ServerPlayer player, String id) {
        Advancement goal = player.server.getAdvancements().getAdvancement(new ResourceLocation(id));
        return goal != null && player.getAdvancements().getOrStartProgress(goal).isDone();
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("Id", id);
        tag.putString("Trigger", trigger.name());
        tag.putInt("Period", period);
        tag.putString("Advancement", advancements);
        tag.put("Item", item.save(new CompoundTag()));
        tag.putInt("Percent", percent);
        tag.putInt("Seconds", seconds);
        return tag;
    }

    boolean due(ServerPlayer player) {
        return switch (trigger) {
            case ONCE, DAILY -> true;
            case PLAYTIME -> false;
            case MILESTONE -> playTime(player) >= period * 20;
            case ADVANCEMENT -> goals().anyMatch(goal -> completed(player, goal));
            case ADVANCEMENT_ALL -> goals().allMatch(goal -> completed(player, goal));
        };
    }

    Stream<String> goals() {
        return Arrays.stream(advancements.split(" "));
    }

    void grant(MinecraftServer server, UUID player) {
        if (!item.isEmpty())
            WaitingList.deliver(server, player, item, item.getCount());
        if (percent > 0)
            XpBoost.add(server, player, percent, seconds * 20L);
    }

    String describe() {
        String items = item.isEmpty() ? "" : item.getCount() + "x " + item.getHoverName().getString();
        String xp = percent == 0 ? "" : "XP " + XpBoost.label(percent) + " por " + TimeFormatUtil.format(seconds);
        return items.isEmpty() || xp.isEmpty() ? items + xp : items + " + " + xp;
    }

    String schedule() {
        return switch (trigger) {
            case PLAYTIME -> "A cada " + TimeFormatUtil.format(period) + " de jogo";
            case MILESTONE -> "Após " + TimeFormatUtil.format(period) + " de jogo";
            case ADVANCEMENT -> "Ao concluir " + String.join(" ou ", advancements.split(" "));
            case ADVANCEMENT_ALL -> "Ao concluir " + String.join(" e ", advancements.split(" "));
            case ONCE, DAILY -> trigger.label;
        };
    }

    enum Trigger {
        ONCE("Uma vez"), DAILY("Diária"), PLAYTIME("A cada tempo"), MILESTONE("Após tempo"), ADVANCEMENT("Conquista (OR)"),
        ADVANCEMENT_ALL("Conquistas (AND)");

        final String label;

        Trigger(String label) {
            this.label = label;
        }
    }
}
