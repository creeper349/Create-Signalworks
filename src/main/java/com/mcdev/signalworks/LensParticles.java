package com.mcdev.signalworks;

import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.TreeMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.TrackingEmitter;
import net.minecraft.core.particles.ParticleGroup;
import net.neoforged.neoforge.client.ClientHooks;

public final class LensParticles {
    public interface Engine {
        void signalworks$exchange(LensParticles particles);
    }

    public ClientLevel level;
    public Map<ParticleRenderType, Queue<Particle>> layers;
    public Queue<TrackingEmitter> emitters = new ArrayDeque<>();
    public Queue<Particle> pending = new ArrayDeque<>();
    public Object2IntOpenHashMap<ParticleGroup> groups = new Object2IntOpenHashMap<>();

    LensParticles(ClientLevel level) { this.level = level; }

    public void initialize(List<ParticleRenderType> order) {
        layers = new TreeMap<>(ClientHooks.makeParticleRenderTypeComparator(order));
    }

    int count() { return layers == null ? 0 : layers.values().stream().mapToInt(Queue::size).sum(); }
}
