package net.renan.ironganancioso.mixins.jja.drop;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;

@Mixin(targets = "com.arf8vhg7.jja.world.entity.drop.JjcGuaranteedMobLootRules", remap = false)
public abstract class JJCAddonGuaranteedDropMixin {
    @Overwrite(remap = false)
    public static boolean shouldGuaranteeDrop(boolean first, boolean second) {
        return !first && second;
    }
}
