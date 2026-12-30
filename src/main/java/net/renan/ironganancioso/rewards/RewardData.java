package net.renan.ironganancioso.rewards;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.renan.ironganancioso.core.ItemStacks;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

final class RewardData extends SavedData {
    private static final String NAME = "ironganancioso_rewards";
    private static final String TAG_REWARDS = "Rewards";
    private static final String TAG_CLAIMS = "Claims";
    private static final String TAG_RAFFLE = "Raffle";
    private static final String TAG_RAFFLE_PERIOD = "RafflePeriod";
    private static final String TAG_POOL = "Pool";

    private final List<Reward> rewards = new ArrayList<>();
    private final Map<String, Long> claims = new HashMap<>();
    private final List<ItemStack> pool = new ArrayList<>();
    private boolean raffle;
    private int rafflePeriod = 3_600;

    static RewardData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(RewardData::load, RewardData::new, NAME);
    }

    private static RewardData load(CompoundTag tag) {
        RewardData data = new RewardData();
        tag.getList(TAG_REWARDS, Tag.TAG_COMPOUND)
                .forEach(entry -> data.rewards.add(Reward.load((CompoundTag) entry)));
        CompoundTag claims = tag.getCompound(TAG_CLAIMS);
        claims.getAllKeys().forEach(key -> data.claims.put(key, claims.getLong(key)));
        data.raffle = tag.getBoolean(TAG_RAFFLE);
        if (tag.contains(TAG_RAFFLE_PERIOD))
            data.rafflePeriod = tag.getInt(TAG_RAFFLE_PERIOD);
        data.pool.addAll(ItemStacks.load(tag, TAG_POOL));
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.put(TAG_REWARDS, rewards.stream().<Tag>map(Reward::save).collect(Collectors.toCollection(ListTag::new)));
        CompoundTag saved = new CompoundTag();
        claims.forEach(saved::putLong);
        tag.put(TAG_CLAIMS, saved);
        tag.putBoolean(TAG_RAFFLE, raffle);
        tag.putInt(TAG_RAFFLE_PERIOD, rafflePeriod);
        tag.put(TAG_POOL, ItemStacks.save(pool));
        return tag;
    }

    List<Reward> rewards() {
        return Collections.unmodifiableList(rewards);
    }

    void add(Reward reward) {
        rewards.add(reward);
        setDirty();
    }

    void remove(Reward reward) {
        rewards.remove(reward);
        claims.keySet().removeIf(key -> key.startsWith(reward.id().toString()));
        setDirty();
    }

    boolean claim(Reward reward, UUID player) {
        String key = reward.id() + "/" + player;
        long today = LocalDate.now().toEpochDay();
        Long last = claims.get(key);
        if (last != null && (reward.trigger() != Reward.Trigger.DAILY || last >= today))
            return false;
        claims.put(key, today);
        setDirty();
        return true;
    }

    boolean raffle() {
        return raffle;
    }

    void setRaffle(boolean value) {
        raffle = value;
        setDirty();
    }

    int rafflePeriod() {
        return rafflePeriod;
    }

    void setRafflePeriod(int seconds) {
        rafflePeriod = seconds;
        setDirty();
    }

    List<ItemStack> pool() {
        return Collections.unmodifiableList(pool);
    }

    void addToPool(ItemStack stack) {
        pool.add(stack);
        setDirty();
    }

    void removeFromPool(ItemStack stack) {
        pool.removeIf(entry -> entry == stack);
        setDirty();
    }
}
