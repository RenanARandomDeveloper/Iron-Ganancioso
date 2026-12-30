package net.renan.ironganancioso.mixins.jja.command;

import com.arf8vhg7.jja.social.teleportrequest.TeleportRequestCommand;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.renan.ironganancioso.Ironganancioso;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(TeleportRequestCommand.class)
public abstract class JJCAddonNoTpCommandMixin {
    @Redirect(method = "registerCommand", at = @At(value = "INVOKE", target = "Lnet/minecraft/commands/Commands;literal(Ljava/lang/String;)Lcom/mojang/brigadier/builder/LiteralArgumentBuilder;"))
    private static LiteralArgumentBuilder<CommandSourceStack> jja$requirePermissionLevel4(String name) {
        return Commands.literal(name).requires(source -> source.hasPermission(Ironganancioso.OWNER_PERMISSION_LEVEL));
    }
}
