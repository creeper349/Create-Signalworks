package com.mcdev.signalworks.mixin;

import com.mcdev.signalworks.TerrainEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelChunk.class)
abstract class HeightmapMixin {
    @Inject(method = "setBlockState", at = @At("RETURN"))
    private void signalworks$columnChanged(BlockPos pos, BlockState state, boolean moving, CallbackInfoReturnable<BlockState> cir) {
        if (cir.getReturnValue() != null) TerrainEvents.changed((LevelChunk) (Object) this, pos);
    }
}
