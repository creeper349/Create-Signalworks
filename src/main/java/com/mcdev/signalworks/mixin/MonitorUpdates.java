package com.mcdev.signalworks.mixin;

import com.mcdev.signalworks.TerrainEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LightLayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerChunkCache.class)
abstract class MonitorUpdates {
    @Shadow @Final public ServerLevel level;

    @Inject(method = "blockChanged", at = @At("HEAD"))
    private void signalworks$block(BlockPos pos, CallbackInfo ci) {
        TerrainEvents.cameraBlock(level, pos);
    }

    @Inject(method = "onLightUpdate", at = @At("HEAD"))
    private void signalworks$light(LightLayer layer, SectionPos pos, CallbackInfo ci) {
        TerrainEvents.cameraLight(level, layer, pos);
    }
}
