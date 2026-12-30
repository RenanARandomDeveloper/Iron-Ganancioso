package net.renan.ironganancioso.mixins.jujutsualm;

import com.jujutsualm.data.CTEntry;
import com.jujutsualm.data.CTRarity;
import com.jujutsualm.data.CTRegistry;
import com.jujutsualm.network.CTSpinRequestPacket;
import net.minecraftforge.network.NetworkEvent;
import net.renan.ironganancioso.compat.jujutsualm.CTSpinGuard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.Random;

@Mixin(value = CTSpinRequestPacket.class, remap = false)
public abstract class JujutsuAlmNoRepeatCTSpinMixin {
    @Inject(method = "lambda$handle$0", at = @At("HEAD"))
    private static void ironganancioso$beginSpin(NetworkEvent.Context context, CallbackInfo ci) {
        CTSpinGuard.begin(context.getSender());
    }

    @Inject(method = "lambda$handle$0", at = @At("RETURN"))
    private static void ironganancioso$endSpin(NetworkEvent.Context context, CallbackInfo ci) {
        CTSpinGuard.end();
    }

    @Redirect(
            method = "lambda$handle$0",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/jujutsualm/data/CTRegistry;rollRandom(Ljava/util/Random;)Lcom/jujutsualm/data/CTEntry;"
            )
    )
    private static CTEntry ironganancioso$rollDifferentTechnique(Random random) {
        return CTSpinGuard.rollDifferent(random);
    }

    @Redirect(
            method = "lambda$handle$0",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/jujutsualm/data/CTRegistry;getAvailableByRarity(Lcom/jujutsualm/data/CTRarity;)Ljava/util/List;"
            )
    )
    private static List<CTEntry> ironganancioso$excludeCurrentFromFakeoutPool(CTRarity rarity) {
        return CTSpinGuard.withoutCurrent(CTRegistry.getAvailableByRarity(rarity));
    }
}
