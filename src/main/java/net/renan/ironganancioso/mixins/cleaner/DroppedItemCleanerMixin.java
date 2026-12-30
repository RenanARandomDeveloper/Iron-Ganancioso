package net.renan.ironganancioso.mixins.cleaner;

import net.minecraft.world.entity.item.ItemEntity;
import net.renan.ironganancioso.cleaner.CleanerData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemEntity.class)
public abstract class DroppedItemCleanerMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void iron_ganancioso$onItemTick(CallbackInfo ci) {
        if (CleanerData.expire((ItemEntity) (Object) this))
            ci.cancel();
    }
}
