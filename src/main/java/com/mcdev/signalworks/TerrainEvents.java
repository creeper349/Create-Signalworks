package com.mcdev.signalworks;

import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

public final class TerrainEvents {
    private static final Map<ServerLevel, RadioTerrain> TERRAIN = new IdentityHashMap<>();

    static void load(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level && event.getChunk() instanceof LevelChunk chunk) {
            level.getServer().execute(() -> {
                obtain(level).observe(chunk);
                PhoneLifetime.observeChunk(chunk);
            });
        }
    }

    static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) TERRAIN.remove(level);
    }

    static RadioTerrain obtain(ServerLevel level) {
        return TERRAIN.computeIfAbsent(level, RadioTerrain::of);
    }

    static final java.util.Set<ServerLevel> WATCHED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    public static void cameraBlock(ServerLevel level, BlockPos pos) {
        if (WATCHED.contains(level) && level.getServer().isSameThread()) {
            WorldNetwork world = SignalNetwork.existing(level);
            if (world != null) world.cameraChanged(pos);
        }
    }

    public static void cameraLight(ServerLevel level, net.minecraft.world.level.LightLayer layer, net.minecraft.core.SectionPos pos) {
        if (WATCHED.contains(level)) level.getServer().execute(() -> {
            WorldNetwork world = SignalNetwork.existing(level);
            if (world != null) world.cameraLight(layer, pos);
        });
    }

    public static void changed(LevelChunk chunk, BlockPos pos) {
        if (chunk.getLevel() instanceof ServerLevel level && level.getServer().isSameThread()) {
            cameraBlock(level, pos);
            RadioTerrain terrain = TERRAIN.get(level);
            if (terrain != null) terrain.observe(chunk, pos);
        }
    }
}
