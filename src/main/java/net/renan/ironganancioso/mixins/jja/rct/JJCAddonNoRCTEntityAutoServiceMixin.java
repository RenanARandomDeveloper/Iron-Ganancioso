package net.renan.ironganancioso.mixins.jja.rct;

import com.arf8vhg7.jja.jujutsu.rct.RCTEntityAutoService;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;

@Mixin(value = RCTEntityAutoService.class, remap = false)
public abstract class JJCAddonNoRCTEntityAutoServiceMixin {
    @Overwrite
    static void tick(LivingEntity entity) {
    }

    @Overwrite
    public static void startDomainBrainRefresh(LivingEntity entity) {
    }

    @Overwrite
    public static boolean isManaged(Entity entity) {
        return false;
    }

    @Overwrite
    public static boolean isDomainAttemptLocked(Entity entity) {
        return false;
    }
}
