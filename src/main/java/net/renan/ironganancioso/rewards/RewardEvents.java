package net.renan.ironganancioso.rewards;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.AdvancementEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.renan.ironganancioso.itemdrop.WaitingList;

import java.util.List;
import java.util.function.Predicate;

@Mod.EventBusSubscriber
public final class RewardEvents {
    private RewardEvents() {
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player)
            grantPending(player);
    }

    @SubscribeEvent
    public static void onAdvancement(AdvancementEvent.AdvancementEarnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            String id = event.getAdvancement().getId().toString();
            grant(player, reward -> reward.goals().anyMatch(id::equals) && reward.due(player));
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player))
            return;
        RewardData data = RewardData.get(player.server);
        int played = Reward.playTime(player);
        for (Reward reward : data.rewards()) {
            int ticks = reward.period() * 20;
            if (reward.trigger() == Reward.Trigger.PLAYTIME && played % ticks == 0
                    || reward.trigger() == Reward.Trigger.MILESTONE && played == ticks
                    && data.claim(reward, player.getUUID()))
                reward.grant(player.server, player.getUUID());
        }
        if (data.raffle() && played % (data.rafflePeriod() * 20) == 0)
            draw(data.pool(), player);
    }

    static void grantPending(ServerPlayer player) {
        grant(player, reward -> reward.due(player));
    }

    private static void grant(ServerPlayer player, Predicate<Reward> filter) {
        RewardData data = RewardData.get(player.server);
        for (Reward reward : data.rewards())
            if (filter.test(reward) && data.claim(reward, player.getUUID()))
                reward.grant(player.server, player.getUUID());
    }

    private static void draw(List<ItemStack> pool, ServerPlayer player) {
        if (pool.isEmpty())
            return;
        ItemStack prize = pool.get(player.getRandom().nextInt(pool.size()));
        WaitingList.deliver(player.server, player.getUUID(), prize, prize.getCount());
    }
}
