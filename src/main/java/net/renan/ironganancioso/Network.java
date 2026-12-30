package net.renan.ironganancioso;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import net.renan.ironganancioso.menu.MenuAction;
import net.renan.ironganancioso.menu.MenuService;
import net.renan.ironganancioso.menu.MenuView;
import net.renan.ironganancioso.menu.client.ConfigScreen;
import net.renan.ironganancioso.xp.client.XpClientState;

@Mod.EventBusSubscriber(bus = Mod.EventBusSubscriber.Bus.MOD)
public final class Network {
    private static final String VERSION = "5";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(Ironganancioso.MODID, "main"), () -> VERSION, VERSION::equals, VERSION::equals);

    private Network() {
    }

    @SubscribeEvent
    public static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            CHANNEL.messageBuilder(XpSync.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                    .encoder(XpSync::write).decoder(XpSync::read)
                    .consumerMainThread((sync, context) -> XpClientState.update(sync.percent(), sync.ticks()))
                    .add();
            CHANNEL.messageBuilder(MenuView.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                    .encoder(MenuView::write).decoder(MenuView::read)
                    .consumerMainThread((view, context) ->
                            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ConfigScreen.show(view)))
                    .add();
            CHANNEL.messageBuilder(MenuAction.class, 2, NetworkDirection.PLAY_TO_SERVER)
                    .encoder(MenuAction::write).decoder(MenuAction::read)
                    .consumerMainThread((action, context) -> {
                        ServerPlayer sender = context.get().getSender();
                        if (sender != null)
                            MenuService.handle(sender, action);
                    })
                    .add();
        });
    }

    public static void send(ServerPlayer player, Object message) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), message);
    }

    public record XpSync(int percent, long ticks) {
        void write(FriendlyByteBuf buffer) {
            buffer.writeInt(percent);
            buffer.writeLong(ticks);
        }

        static XpSync read(FriendlyByteBuf buffer) {
            return new XpSync(buffer.readInt(), buffer.readLong());
        }
    }
}
