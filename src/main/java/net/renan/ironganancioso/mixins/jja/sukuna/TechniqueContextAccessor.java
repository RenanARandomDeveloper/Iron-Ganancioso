package net.renan.ironganancioso.mixins.jja.sukuna;

import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(targets = "com.arf8vhg7.jja.jujutsu.ct.registration.TechniqueRegistrationCandidateContext", remap = false)
public interface TechniqueContextAccessor {
    @Invoker(value = "player", remap = false)
    ServerPlayer ironGanancioso$player();

    @Invoker(value = "curseTechniqueId", remap = false)
    int ironGanancioso$curseTechniqueId();
}
