package com.mcdev.signalworks;

import java.util.HashMap;
import java.util.Map;
import java.util.function.LongToIntFunction;

/** Capacities in Mbit/s. A full-rate monitor reserves 20 Mbit/s per radio direction. */
final class LinkBudget {
    private static final int HD_VIDEO = 20;
    private static final class Load {
        final Map<Long, Integer> last = new HashMap<>();
        int sameCell;
    }
    private final Map<Long, Load> demand = new HashMap<>();
    private final Map<Long, Stream> streams = new HashMap<>();

    private record Stream(long from, long to, long revision, FiberGraph.Path path) { }

    int video(FiberGraph graph, long viewer, long from, long to, int now, int signal, LongToIntFunction capacity) {
        var stream = streams.get(viewer);
        if (stream == null || stream.from != from || stream.to != to || stream.revision != graph.revision()) {
            close(viewer);
            var path = graph.path(from, to);
            if (path == null) return 0;
            stream = new Stream(from, to, graph.revision(), path);
            streams.put(viewer, stream);
        }
        for (long node : stream.path.nodes()) {
            var load = demand.computeIfAbsent(node, key -> new Load());
            if (load.last.put(viewer, now) == null && from == to) load.sameCell++;
            int directions = load.last.size() + load.sameCell;
            int share = Math.max(1, capacity.applyAsInt(node) * 9 / 10 / directions);
            signal = Math.min(signal, share * 100 / HD_VIDEO);
        }
        return signal;
    }

    void close(long viewer) {
        var stream = streams.remove(viewer);
        if (stream == null) return;
        for (long node : stream.path.nodes()) {
            var load = demand.get(node);
            load.last.remove(viewer);
            if (stream.from == stream.to) load.sameCell--;
            if (load.last.isEmpty()) demand.remove(node);
        }
    }

    void expire(int now) {
        if (streams.isEmpty()) return;
        var stale = new java.util.ArrayList<Long>();
        streams.forEach((viewer, stream) -> {
            if (now - demand.get(stream.from).last.get(viewer) > 20) stale.add(viewer);
        });
        stale.forEach(this::close);
    }

    int streams(long link) {
        var load = demand.get(link);
        return load == null ? 0 : load.last.size();
    }

    static int capacity(DeviceKind kind) {
        return switch (kind) {
            case BASE_STATION -> 100;
            case BASE_STATION_MEDIUM -> 500;
            case CORE_SWITCH -> 10000;
            default -> 1000;
        };
    }
}
