package com.mcdev.signalworks.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mcdev.signalworks.NativeMonitorContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public interface MonitorMinecraftAccess {
    @Mutable @Accessor("mainRenderTarget")
    void signalworks$target(RenderTarget target);
    @Mutable @Accessor("levelRenderer")
    void signalworks$renderer(LevelRenderer renderer);
}

@Mixin(Minecraft.class)
abstract class MonitorTransparencyMixin {
    @Inject(method = "useShaderTransparency", at = @At("HEAD"), cancellable = true)
    private static void signalworks$monitorTransparency(CallbackInfoReturnable<Boolean> result) {
        if (NativeMonitorContext.active()) result.setReturnValue(false);
    }
}
