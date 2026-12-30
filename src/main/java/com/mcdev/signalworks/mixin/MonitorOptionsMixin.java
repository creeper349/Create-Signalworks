package com.mcdev.signalworks.mixin;

import com.mcdev.signalworks.NativeMonitorContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Options.class)
abstract class MonitorOptionsMixin {
    @Inject(method = "getEffectiveRenderDistance", at = @At("HEAD"), cancellable = true)
    private void signalworks$monitorDistance(CallbackInfoReturnable<Integer> result) {
        if (NativeMonitorContext.active()) result.setReturnValue(NativeMonitorContext.distance());
    }
}

@Mixin(GameRenderer.class)
abstract class MonitorProjectionMixin {
    @Inject(method = "getProjectionMatrix", at = @At("RETURN"))
    private void signalworks$monitorAspect(double fov, CallbackInfoReturnable<Matrix4f> result) {
        if (!NativeMonitorContext.active()) return;
        var target = Minecraft.getInstance().getMainRenderTarget();
        Matrix4f matrix = result.getReturnValue();
        matrix.m00(matrix.m11() * target.height / target.width);
    }

    @Inject(method = "pick(F)V", at = @At("HEAD"), cancellable = true)
    private void signalworks$skipRemotePicking(float partialTick, CallbackInfo ci) {
        if (NativeMonitorContext.active()) ci.cancel();
    }
}
