package net.renan.ironganancioso.compat;

import com.bawnorton.mixinsquared.api.MixinCanceller;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class DisabledMixinCanceller implements MixinCanceller {
    private static final String JJA = "com.arf8vhg7.jja.mixin.jjc.";

    private static final Set<String> DISABLED = Stream.concat(
            Stream.of(
                    "AIBlueProcedure",
                    "AISukunaProcedure",
                    "BlueEntity",
                    "CanSeeSukunaSlashProcedure",
                    "ChangeDamage1Procedure",
                    "CleaveProcedure",
                    "CursedTechniqueHanamiProcedure",
                    "DamageFixProcedure",
                    "HanamiFlowerOfferingProcedure",
                    "HanamiHandRightclickedProcedure",
                    "HanamiSpear1Procedure",
                    "HanamiSpear2Procedure",
                    "HanamiSpearProcedure",
                    "KeyReverseCursedTechniqueOnKeyPressedProcedure",
                    "KeyReverseCursedTechniqueOnKeyReleasedProcedure",
                    "MahoragaCutTheWorldProcedure",
                    "MahoragaSwimmingProcedure",
                    "PiercingBloodProcedure",
                    "ReverseCursedTechniqueOnEffectActiveTickProcedure",
                    "SkillSukunaCombo1Procedure",
                    "SkillSukunaCombo2Procedure",
                    "SkillSukunaCombo3Procedure",
                    "SkillTakabaKickProcedure",
                    "SukunaEffectEffectExpiresProcedure",
                    "SukunaEffectEffectStartedappliedProcedure",
                    "SukunaFingerFoodEatenProcedure",
                    "SukunaPerfectEntity",
                    "SummonMahoragaProcedure",
                    "TakabaLookOutProcedure",
                    "TechniqueBlueProcedure",
                    "TechniqueBluePunchProcedure",
                    "TransformToSukunaProcedure"
            ).map(name -> JJA + name + "Mixin"),
            Stream.of("net.mcreator.jujutsucrafts.mixins.WhenRespawnMixin",
                    "net.mcreator.jujutsucraftv.mixins.SixEyesOnEffectActiveTickProcedureMixin",
                    "net.mcreator.jujutsucraftv.mixins.LogicSwordProcedureMixin",
                    "net.mcreator.jujutsucraftv.mixins.AttackStrongOkkotsuProcedureMixin",
                    "net.mcreator.jujutsucraftv.mixins.CursedTechniqueRozetsuProcedureMixin",
                    "net.mcreator.jujutsucraftv.mixins.BulletSkeletonBulletHitsBlockProcedureMixin")
    ).collect(Collectors.toUnmodifiableSet());

    @Override
    public boolean shouldCancel(List<String> targetClassNames, String mixinClassName) {
        return DISABLED.contains(mixinClassName);
    }
}
