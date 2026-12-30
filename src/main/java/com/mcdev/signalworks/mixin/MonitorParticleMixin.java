package com.mcdev.signalworks.mixin;

import com.mcdev.signalworks.LensParticles;
import com.mcdev.signalworks.NativeMonitorContext;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.TrackingEmitter;
import net.minecraft.core.particles.ParticleGroup;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ParticleEngine.class)
abstract class MonitorParticleMixin implements LensParticles.Engine {
    @Shadow @Final private static List<ParticleRenderType> RENDER_ORDER;
    @Shadow protected ClientLevel level;
    @Shadow @Final @Mutable private Map<ParticleRenderType, Queue<Particle>> particles;
    @Shadow @Final @Mutable private Queue<TrackingEmitter> trackingEmitters;
    @Shadow @Final @Mutable private Queue<Particle> particlesToAdd;
    @Shadow @Final @Mutable private Object2IntOpenHashMap<ParticleGroup> trackedParticleCounts;

    // Share the registered factories and sprite atlas while keeping each level's live effects separate.
    @Override public void signalworks$exchange(LensParticles side) {
        if (side.layers == null) side.initialize(RENDER_ORDER);
        var world = level;
        level = side.level;
        side.level = world;
        var drawn = particles;
        particles = side.layers;
        side.layers = drawn;
        var incoming = particlesToAdd;
        particlesToAdd = side.pending;
        side.pending = incoming;
        var attached = trackingEmitters;
        trackingEmitters = side.emitters;
        side.emitters = attached;
        var counts = trackedParticleCounts;
        trackedParticleCounts = side.groups;
        side.groups = counts;
    }
}

@Mixin(ClientLevel.class)
abstract class MonitorAmbientSoundMixin {
    @Inject(method = "playLocalSound", at = @At("HEAD"), cancellable = true)
    private void signalworks$muteRemoteAnimations(CallbackInfo ci) {
        if (NativeMonitorContext.active()) ci.cancel();
    }
}
