package net.renan.ironganancioso.mixins.jja.sukuna;

import com.arf8vhg7.jja.jujutsu.ct.registration.TechniqueRegistrationCandidate;
import com.arf8vhg7.jja.jujutsu.progression.PlayerAdvancementService;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

@Mixin(targets = "com.arf8vhg7.jja.jujutsu.ct.registration.ObservedTechniqueRegistrationCandidateSource", remap = false)
public abstract class JJCAddonSukunaTechniquesMixin {
    @Inject(method = "collect", at = @At("HEAD"), cancellable = true, remap = false)
    private void ironGanancioso$collectSukuna(@Coerce Object context, CallbackInfoReturnable<List<TechniqueRegistrationCandidate>> cir) {
        TechniqueContextAccessor accessor = (TechniqueContextAccessor) context;
        if (accessor.ironGanancioso$curseTechniqueId() != 1) {
            return;
        }
        List<TechniqueRegistrationCandidate> candidates = new ArrayList<>();
        candidates.add(ironGanancioso$technique(5, "dismantle", 100.0D, false));
        candidates.add(ironGanancioso$technique(6, "cleave", 200.0D, false));
        if (ironGanancioso$canUseOpen(accessor.ironGanancioso$player())) {
            candidates.add(ironGanancioso$technique(7, "open", 1000.0D, false));
        }
        candidates.add(ironGanancioso$technique(11, "dismantle1", 100.0D, true));
        candidates.add(ironGanancioso$technique(12, "dismantle2", 100.0D, true));
        candidates.add(ironGanancioso$technique(13, "dismantle3", 100.0D, true));
        candidates.add(ironGanancioso$technique(20, "malevolent_shrine", 1250.0D, false));
        cir.setReturnValue(candidates);
    }

    @Unique
    private static boolean ironGanancioso$canUseOpen(ServerPlayer player) {
        return PlayerAdvancementService.has(player, ResourceLocation.fromNamespaceAndPath("jujutsucraft", "skill_open"));
    }

    @Unique
    private static TechniqueRegistrationCandidate ironGanancioso$technique(int id, String key, double cost, boolean physical) {
        return new TechniqueRegistrationCandidate(1, id, "jujutsu.technique." + key, cost, false, physical);
    }
}
