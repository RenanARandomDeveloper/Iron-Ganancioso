package net.renan.ironganancioso.cleaner;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraftforge.event.entity.item.ItemExpireEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber
public final class CleanerEvents {
    private static final int EXTRA_LIFE_TICKS = 6_000;

    private CleanerEvents() {
    }

    @SubscribeEvent
    public static void onItemExpire(ItemExpireEvent event) {
        ItemEntity item = event.getEntity();
        MinecraftServer server = item.level().getServer();
        if (server == null || !CleanerData.get(server).keeps(item))
            return;
        event.setExtraLife(EXTRA_LIFE_TICKS);
        event.setCanceled(true);
    }
}
