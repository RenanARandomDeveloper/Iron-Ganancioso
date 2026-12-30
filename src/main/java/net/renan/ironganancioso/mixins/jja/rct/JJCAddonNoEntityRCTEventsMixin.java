package net.renan.ironganancioso.mixins.jja.rct;

import net.minecraftforge.eventbus.api.IEventBus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = "com.arf8vhg7.jja.jujutsu.rct.ReverseCursedTechniqueEventRegistrar", remap = false)
public abstract class JJCAddonNoEntityRCTEventsMixin {
    @Redirect(
            method = "register",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraftforge/eventbus/api/IEventBus;register(Ljava/lang/Object;)V",
                    ordinal = 0,
                    remap = false
            ),
            remap = false
    )
    private static void ironGanancioso$skipEntityEvents(IEventBus bus, Object listener) {
    }
}
