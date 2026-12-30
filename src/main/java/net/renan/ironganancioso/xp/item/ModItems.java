package net.renan.ironganancioso.xp.item;

import net.minecraft.world.item.Item;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.renan.ironganancioso.Ironganancioso;

public class ModItems {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, Ironganancioso.MODID);

    public static final RegistryObject<Item> XP_MULTIPLIER = ITEMS.register("xp_multiplier",
            () -> new XpMultiplierItem(new Item.Properties()));

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
    }
}
