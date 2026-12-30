package com.mcdev.signalworks.mixin;

import com.mcdev.signalworks.NativeMonitorContext;
import net.minecraft.client.renderer.ViewArea;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

// Center only the vanilla terrain grid. Sodium owns setupRender and uses the Camera directly.
@Mixin(ViewArea.class)
abstract class MonitorTerrainMixin {
    @ModifyVariable(method = "repositionCamera(DD)V", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private double signalworks$gridX(double x) {
        var eye = NativeMonitorContext.eye();
        return eye == null ? x : eye.x;
    }

    @ModifyVariable(method = "repositionCamera(DD)V", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private double signalworks$gridZ(double z) {
        var eye = NativeMonitorContext.eye();
        return eye == null ? z : eye.z;
    }
}
