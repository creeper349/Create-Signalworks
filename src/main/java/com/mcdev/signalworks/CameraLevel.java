package com.mcdev.signalworks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** A finite render-only world. Its lifetime is independent of the player's dimension. */
public final class CameraLevel extends ClientLevel {
    private final ChunkPos center;
    private final int radius;

    CameraLevel(Minecraft game, ClientLevel base, LevelRenderer renderer, ChunkPos center, MonitorPackets.Scene first) {
        super(game.getConnection(), new ClientLevelData(Difficulty.NORMAL, false, first.flat()),
                base.dimension(), base.dimensionTypeRegistration(), first.radius(), first.radius(),
                game::getProfiler, renderer, false, first.biomeSeed());
        this.center = center;
        this.radius = first.radius();
        getChunkSource().updateViewCenter(center.x, center.z);
    }

    @Override public ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean required) {
        // Vanilla needs neighbors outside the finite feed to compile the outermost sections.
        boolean edge = center != null && Math.max(Math.abs(x - center.x), Math.abs(z - center.z)) == radius + 1;
        return super.getChunk(x, z, status, required || edge && status == ChunkStatus.FULL);
    }
}
