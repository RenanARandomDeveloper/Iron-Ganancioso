package net.renan.ironganancioso.mixins.itemdrop;

import net.minecraft.server.commands.GiveCommand;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(GiveCommand.class)
public abstract class GiveCommandMixin {
    @Redirect(method = "giveItem", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/server/level/ServerPlayer;drop(Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/entity/item/ItemEntity;"))
    private static ItemEntity iron_ganancioso$spawnFakeItem(ServerPlayer player, ItemStack stack, boolean includeThrowerName) {
        return player.drop(stack, false, includeThrowerName);
    }
}
