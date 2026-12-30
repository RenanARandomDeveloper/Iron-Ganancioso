package net.renan.ironganancioso.mixins.jja.drop;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.mcreator.jujutsucraft.procedures.CursedSpiritGrade37RightClickedOnEntityProcedure", remap = false)
public abstract class JJCAddonNoCursedSpiritRewardMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void ironGanancioso$cancel(CallbackInfo ci) {
        ci.cancel();
    }
}
