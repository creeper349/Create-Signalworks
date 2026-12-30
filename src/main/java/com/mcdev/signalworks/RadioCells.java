package com.mcdev.signalworks;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;

/** Immutable candidate lists shared with the signal worker until this cell changes. */
final class RadioCells {
    private final Map<Long, List<FiberGraph.Tower>> cells = new HashMap<>();

    void rebuild(List<FiberGraph.Tower> towers) {
        Map<Long, List<FiberGraph.Tower>> next = new HashMap<>();
        for (var tower : towers) {
            int range = tower.model().range();
            int x = tower.block().getX(), z = tower.block().getZ();
            for (int i = (x - range) >> 9; i <= (x + range) >> 9; i++)
                for (int j = (z - range) >> 9; j <= (z + range) >> 9; j++)
                    next.computeIfAbsent(ChunkPos.asLong(i, j), ignored -> new ArrayList<>()).add(tower);
        }
        cells.keySet().retainAll(next.keySet());
        next.forEach((key, list) -> {
            if (!list.equals(cells.get(key))) cells.put(key, List.copyOf(list));
        });
    }

    List<FiberGraph.Tower> at(BlockPos pos) {
        return cells.getOrDefault(ChunkPos.asLong(pos.getX() >> 9, pos.getZ() >> 9), List.of());
    }
}
