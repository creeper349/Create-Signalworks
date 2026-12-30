package com.mcdev.signalworks;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicIntegerArray;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.BitStorage;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.util.ZeroBitStorage;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;

final class RadioTerrain extends SavedData {
    private static final Factory<RadioTerrain> FACTORY = new Factory<>(RadioTerrain::new, RadioTerrain::load);
    private static final BitStorage FLAT = new ZeroBitStorage(256);
    private final Map<Long, Tile> columns = new ConcurrentHashMap<>();

    private record Tile(int base, BitStorage offsets, AtomicIntegerArray edits) {
        static Tile pack(int[] values) {
            int low = values[0], high = low;
            for (int value : values) {
                low = Math.min(low, value);
                high = Math.max(high, value);
            }
            if (low == high) return new Tile(low, FLAT, null);
            int bits = 32 - Integer.numberOfLeadingZeros(high - low);
            for (int i = 0; i < values.length; i++) values[i] -= low;
            return new Tile(low, new SimpleBitStorage(bits, 256, values), null);
        }

        int get(int i) { return edits != null ? edits.get(i) : base + offsets.get(i); }

        int[] heights() {
            int[] values = new int[256];
            for (int i=0; i<256; i++) values[i] = get(i);
            return values;
        }
    }

    static RadioTerrain of(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, "signalworks_radio_terrain");
    }

    static RadioTerrain load(CompoundTag tag, HolderLookup.Provider registries) {
        RadioTerrain terrain = new RadioTerrain();
        for (Tag value : tag.getList("Chunks", Tag.TAG_COMPOUND)) {
            CompoundTag chunk = (CompoundTag) value;
            long pos = chunk.getLong("Pos");
            if (chunk.contains("Heights")) {
                int[] heights = chunk.getIntArray("Heights");
                if (heights.length == 256) terrain.columns.put(pos, Tile.pack(heights.clone()));
                terrain.setDirty();
            } else {
                int bits = chunk.getByte("Bits");
                var offsets = bits == 0 ? FLAT : new SimpleBitStorage(bits, 256, chunk.getLongArray("Y"));
                terrain.columns.put(pos, new Tile(chunk.getInt("Base"), offsets, null));
            }
        }
        return terrain;
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag chunks = new ListTag();
        columns.forEach((position, tile) -> {
            if (tile.edits != null) {
                var compact = Tile.pack(tile.heights());
                columns.replace(position, tile, compact);
                tile = compact;
            }
            CompoundTag entry = new CompoundTag();
            entry.putLong("Pos", position);
            entry.putInt("Base", tile.base);
            if (tile.offsets != FLAT) {
                entry.putByte("Bits", (byte)tile.offsets.getBits());
                entry.putLongArray("Y", tile.offsets.getRaw());
            }
            chunks.add(entry);
        });
        tag.put("Chunks", chunks);
        return tag;
    }

    void observe(LevelChunk chunk) {
        long pos = chunk.getPos().toLong();
        Tile prior = columns.get(pos);
        int[] values = new int[256];
        boolean changed = false;
        for (int i = 0; i < 256; i++) {
            values[i] = height(chunk, i & 15, i >> 4);
            if (!changed && (prior == null || values[i] != prior.get(i))) changed = true;
        }
        if (changed) {
            columns.put(pos, Tile.pack(values));
            setDirty();
        }
    }

    void observe(LevelChunk chunk, BlockPos pos) {
        long key = chunk.getPos().toLong();
        Tile tile = columns.get(key);
        if (tile == null) { observe(chunk); return; }
        int x = pos.getX() & 15, z = pos.getZ() & 15;
        int next = height(chunk, x, z);
        int i = z * 16 + x;
        if (next == tile.get(i)) return;
        // Only chunks with unsaved edits require individually writable columns.
        if (tile.edits == null) {
            tile = new Tile(0, null, new AtomicIntegerArray(tile.heights()));
            columns.put(key, tile);
        }
        tile.edits.set(i, next);
        setDirty();
    }

    private static int height(LevelChunk chunk, int x, int z) {
        return chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) + 1;
    }

    int height(int x, int z) {
        var tile = columns.get(ChunkPos.asLong(x >> 4, z >> 4));
        return tile == null ? Integer.MIN_VALUE : tile.get((z & 15) * 16 + (x & 15));
    }

    final class Trace {
        private long previous = Long.MIN_VALUE;
        private Tile tile;

        int height(int x, int z) {
            long key = ChunkPos.asLong(x >> 4, z >> 4);
            if (key != previous) {
                previous = key;
                tile = columns.get(key);
            }
            return tile == null ? Integer.MIN_VALUE : tile.get((z & 15) * 16 + (x & 15));
        }
    }
}
