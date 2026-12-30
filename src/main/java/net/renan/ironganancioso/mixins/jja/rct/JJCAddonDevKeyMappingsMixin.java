package net.renan.ironganancioso.mixins.jja.rct;

import com.arf8vhg7.jja.jujutsu.rct.client.RCTKeyMappings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = RCTKeyMappings.class, remap = false)
public abstract class JJCAddonDevKeyMappingsMixin {
    @Redirect(method = "registerKeyMappings",
            at = @At(value = "INVOKE", target = "Lcom/arf8vhg7/jja/jujutsu/rct/RCTSettings;outputEnabled()Z"))
    private static boolean ironGanancioso$outputEnabled() {
        return true;
    }

    @Redirect(method = "registerKeyMappings",
            at = @At(value = "INVOKE", target = "Lcom/arf8vhg7/jja/jujutsu/rct/RCTSettings;brainDestructionEnabled()Z"))
    private static boolean ironGanancioso$brainDestructionEnabled() {
        return true;
    }

    @Redirect(method = "registerKeyMappings",
            at = @At(value = "INVOKE", target = "Lcom/arf8vhg7/jja/jujutsu/rct/RCTSettings;brainRegenerationEnabled()Z"))
    private static boolean ironGanancioso$brainRegenerationEnabled() {
        return true;
    }

    @Redirect(method = "registerKeyMappings",
            at = @At(value = "INVOKE", target = "Lcom/arf8vhg7/jja/jujutsu/rct/RCTSettings;autoEnabled()Z"))
    private static boolean ironGanancioso$autoEnabled() {
        return true;
    }
}