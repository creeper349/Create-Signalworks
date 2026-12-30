package com.mcdev.signalworks.mixin;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GameRenderer.class)
public interface MonitorCameraAccess {
    @Mutable @Accessor("mainCamera") void signalworks$camera(Camera camera);
    @Mutable @Accessor("lightTexture") void signalworks$lights(LightTexture lights);
    @Accessor("renderDistance") void signalworks$distance(float value);
    @Accessor("renderHand") boolean signalworks$hand();
    @Accessor("renderBlockOutline") boolean signalworks$outline();
    @Accessor("fov") float signalworks$fov();
    @Accessor("oldFov") float signalworks$oldFov();
    @Accessor("fov") void signalworks$fov(float value);
    @Accessor("oldFov") void signalworks$oldFov(float value);
}
