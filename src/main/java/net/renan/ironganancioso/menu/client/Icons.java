package net.renan.ironganancioso.menu.client;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.registries.ForgeRegistries;

final class Icons {
    private Icons() {
    }

    static ItemStack of(String id) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        if (id.isEmpty() || key == null)
            return ItemStack.EMPTY;
        Item item = switch (key.getPath()) {
            case "overworld" -> Items.GRASS_BLOCK;
            case "the_nether" -> Items.NETHERRACK;
            case "the_end" -> Items.END_STONE;
            case "chest_boat" -> Items.OAK_CHEST_BOAT;
            default -> ForgeRegistries.ITEMS.getValue(key);
        };
        if (missing(item) && ForgeRegistries.BLOCKS.containsKey(key))
            item = ForgeRegistries.BLOCKS.getValue(key).asItem();
        if (missing(item))
            item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(key.getNamespace(), key.getPath() + "_spawn_egg"));
        if (missing(item))
            item = ForgeRegistries.BLOCKS.containsKey(key) ? Items.BARRIER : Items.COMPASS;
        return new ItemStack(item);
    }

    static Component name(String id) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        if (key == null)
            return Component.literal(id);
        Block block = ForgeRegistries.BLOCKS.containsKey(key) ? ForgeRegistries.BLOCKS.getValue(key) : null;
        if (block != null)
            return block.getName();
        if (ForgeRegistries.ITEMS.containsKey(key))
            return ForgeRegistries.ITEMS.getValue(key).getDescription();
        if (ForgeRegistries.ENTITY_TYPES.containsKey(key))
            return ForgeRegistries.ENTITY_TYPES.getValue(key).getDescription();
        return Component.literal(switch (key.getPath()) {
            case "overworld" -> "Overworld";
            case "the_nether" -> "Nether";
            case "the_end" -> "End";
            default -> key.getPath();
        });
    }

    private static boolean missing(Item item) {
        return item == null || item == Items.AIR;
    }
}
