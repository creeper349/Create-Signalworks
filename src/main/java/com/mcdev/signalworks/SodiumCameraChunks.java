package com.mcdev.signalworks;

import java.lang.reflect.Method;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.fml.ModList;

/** The monitor applies light packets itself, outside Sodium's ClientPacketListener hook. */
final class SodiumCameraChunks {
    private static final int LIGHT = 2, BLOCKS_AND_LIGHT = 3;
    private final Object tracker;
    private final Method add;

    private SodiumCameraChunks(ClientLevel level) throws ReflectiveOperationException {
        Class<?> holder = Class.forName("net.caffeinemc.mods.sodium.client.render.chunk.map.ChunkTrackerHolder");
        tracker = holder.getMethod("get", ClientLevel.class).invoke(null, level);
        add = tracker.getClass().getMethod("onChunkStatusAdded", int.class, int.class, int.class);
    }

    static SodiumCameraChunks open(ClientLevel level, ChunkPos center, int radius) {
        if (!ModList.get().isLoaded("sodium")) return null;
        try {
            var chunks = new SodiumCameraChunks(level);
            // The outermost real sections need a complete 3 x 3 neighborhood, including corners.
            int border = radius + 1;
            for (int x = -border; x <= border; x++) for (int z = -border; z <= border; z++)
                if (Math.max(Math.abs(x), Math.abs(z)) == border)
                    chunks.add.invoke(chunks.tracker, center.x + x, center.z + z, BLOCKS_AND_LIGHT);
            return chunks;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot initialize Sodium monitor chunks", e);
        }
    }

    void lit(int x, int z) {
        try {
            add.invoke(tracker, x, z, LIGHT);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot update Sodium monitor lighting", e);
        }
    }
}
