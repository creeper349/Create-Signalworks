package com.mcdev.signalworks.mixin;

import com.mcdev.signalworks.NativeMonitorContext;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = FogRenderer.class, priority = 900)
abstract class MonitorFogMixin {
    // Distant Horizons may turn off the vanilla terrain fog after the viewport event.
    @Inject(method = "setupFog", at = @At("RETURN"))
    private static void signalworks$limitFog(Camera camera, FogRenderer.FogMode mode, float distance,
            boolean thick, float partialTick, CallbackInfo ci) {
        if (!NativeMonitorContext.active() || mode != FogRenderer.FogMode.FOG_TERRAIN ||
                camera.getFluidInCamera() != FogType.NONE) return;
        float limit = NativeMonitorContext.fogLimit();
        if (RenderSystem.getShaderFogEnd() > limit) {
            RenderSystem.setShaderFogStart(Math.min(RenderSystem.getShaderFogStart(), limit * .68f));
            RenderSystem.setShaderFogEnd(limit);
        }
    }
}
