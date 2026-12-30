package net.renan.ironganancioso.itemdrop;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber
public final class ItemDropManager {
    private ItemDropManager() {
    }

    static void setEnabled(MinecraftServer server, boolean value) {
        if (!value)
            SlotOriginTracker.clear();
        ItemDropData.get(server).setEnabled(value);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        SlotOriginTracker.clear();
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player))
            return;
        WaitingList.process(player);
        if (ItemDropData.get(player.server).isEnabled())
            SlotOriginTracker.tick(player);
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        SlotOriginTracker.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onItemToss(ItemTossEvent event) {
        ItemTossHandler.handle(event);
    }
}
