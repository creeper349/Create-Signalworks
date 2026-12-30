package com.mcdev.signalworks.mixin;

import com.mcdev.signalworks.NativeMonitorContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(LevelRenderer.class)
abstract class MonitorSkyMixin {
    @Redirect(method = "renderSky", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getEyePosition(F)Lnet/minecraft/world/phys/Vec3;"), require = 0)
    private Vec3 signalworks$cameraHorizon(LocalPlayer player, float partial) {
        return NativeMonitorContext.active() ? Minecraft.getInstance().gameRenderer.getMainCamera().getPosition() : player.getEyePosition(partial);
    }
}
