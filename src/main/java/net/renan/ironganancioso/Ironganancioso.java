package net.renan.ironganancioso;

import com.mojang.logging.LogUtils;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.renan.ironganancioso.xp.item.ModItems;
import org.slf4j.Logger;

@Mod(Ironganancioso.MODID)
public class Ironganancioso {
    public static final String MODID = "iron_ganancioso";
    public static final int OWNER_PERMISSION_LEVEL = 4;
    public static final Logger LOGGER = LogUtils.getLogger();

    public Ironganancioso(FMLJavaModLoadingContext context) {
        IEventBus bus = context.getModEventBus();
        ModItems.register(bus);
        bus.addListener(this::addCreative);
    }

    private void addCreative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(ModItems.XP_MULTIPLIER);
        }
    }
}
