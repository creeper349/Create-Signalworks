package com.mcdev.signalworks;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.ChunkPos;

final class TerrainLab {
    private static int height(int x,int z) {
        if (z < -256) return 62;
        return (int)(69+11*Math.cos(x*.023)*Math.sin(z*.012)+5*Math.sin((x+z)*.11)+Math.abs((x*9139 ^ z*34111)%4));
    }

    private static CompoundTag chunks() {
        var list = new ListTag();
        for (int x=-32; x<32; x++) for (int z=-32; z<32; z++) {
            var c = new CompoundTag();
            c.putLong("Pos",ChunkPos.asLong(x,z));
            int[] heights = new int[256];
            for (int i=0; i<256; i++) heights[i] = height(16*x+i%16,16*z+i/16);
            c.putIntArray("Heights",heights);
            list.add(c);
        }
        var tag = new CompoundTag();
        tag.put("Chunks",list);
        return tag;
    }

    private static int bytes(CompoundTag tag) {
        var data = new ByteArrayOutputStream();
        try { NbtIo.write(tag,new DataOutputStream(data)); }
        catch (IOException e) { throw new IllegalStateException(e); }
        return data.size();
    }

    static void run(GameTestHelper test) {
        var raw = chunks();
        var provider = test.getLevel().registryAccess();
        var data = RadioTerrain.load(raw, provider);
        var packed = data.save(new CompoundTag(),provider);
        var map = RadioTerrain.load(packed,provider);
        for (int x=-512; x<512; x++) for (int z=-512;z<512;z++)
            if (map.height(x,z)!=height(x,z)) throw new IllegalStateException("Mismatch " + x + " " + z);
        var stations = new ArrayList<FiberGraph.Tower>();
        for (int x : new int[]{-490,0,490}) for (int z : new int[]{-490,0,490}) {
            if (x != 0 || z != 0) stations.add(new FiberGraph.Tower(new BlockPos(x,102,z), x==0 ? 2 : 1,DeviceKind.BASE_STATION_LONG));
        }
        var times = new ArrayList<Long>();
        long total=0;
        var random = new Random(764);
        for (int i=0;i<5000;i++) {
            int x = random.nextInt(1024)-512, z = random.nextInt(1024)-512;
            var at = new BlockPos(x,height(x,z)+1,z);
            long start = System.nanoTime();
            var value = RadioCoverage.sample(stations,at,map);
            long duration = System.nanoTime()-start;
            if (i>=1000) times.add(duration);
            total+=value.strength();
        }
        Signalworks.LOGGER.info("SW_RADIO chunks=4096 sampled_columns=1048576 stations=8 shots=4000 raw={} packed={} score={} refresh_us={}",
                bytes(raw),bytes(packed),total,TestClock.quantiles(times));
        test.succeed();
    }
}
