package net.renan.ironganancioso.mixins.dimensions;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.renan.ironganancioso.dimensions.DimensionTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelChunk.class)
public abstract class BlockChangeDetectorMixin {
    @Inject(method = "setBlockState", at = @At("HEAD"))
    private void iron_ganancioso$onSetBlockState(BlockPos pos, BlockState newState, boolean isMoving, CallbackInfoReturnable<BlockState> cir) {
        DimensionTracker.onBlockChange((LevelChunk) (Object) this, pos, newState);
    }
}
