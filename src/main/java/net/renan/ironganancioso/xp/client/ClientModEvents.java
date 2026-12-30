package net.renan.ironganancioso.xp.client;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.renan.ironganancioso.Ironganancioso;
import net.renan.ironganancioso.xp.client.model.XpModel;

@Mod.EventBusSubscriber(modid = Ironganancioso.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class ClientModEvents {
    @SubscribeEvent
    public static void registerLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(XpModel.LAYER_LOCATION, XpModel::createBodyLayer);
    }
}
