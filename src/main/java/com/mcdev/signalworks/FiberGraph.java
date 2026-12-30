package com.mcdev.signalworks;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import java.util.ArrayDeque;

final class FiberGraph {
    static final long DISCONNECTED = Long.MIN_VALUE;
    private record Branch(long route, long upstream, int depth, double metres) { }
    record Path(long[] nodes, double metres) { }
    private final Map<Long, Branch> routes = new HashMap<>();
    private final Map<Long, List<Long>> endpoints = new HashMap<>();
    private List<Tower> towers = List.of();
    private long revision;

    static FiberGraph build(Map<Long, DeviceKind> parts, Set<Long> powered, Set<FiberLink> links) {
        var graph = new FiberGraph();
        var ordered = parts.keySet().stream().filter(id -> parts.get(id).wired())
                .sorted(Comparator.<Long>comparingInt(id -> parts.get(id) == DeviceKind.CORE_SWITCH ? -1 : parts.get(id).switchUnit() ? 0 : 1)
                        .thenComparingLong(Long::longValue)).toList();
        var adjacent = new FiberSpans().build(parts, powered, links, ordered);
        var pending = new ArrayDeque<Long>();
        var towers = new ArrayList<Tower>();
        var priority = Comparator.comparingDouble(FiberSpans.Edge::metres).thenComparingLong(FiberSpans.Edge::other);
        // Prefer a core switch, then use a loop-free minimum-hop tree for each LAN.
        for (long root : ordered) {
            if (!adjacent.containsKey(root) || graph.routes.containsKey(root)) continue;
            graph.routes.put(root, new Branch(root, root, 0, 0));
            pending.add(root);
            while (!pending.isEmpty()) {
                long here = pending.removeFirst();
                var branch = graph.routes.get(here);
                var neighbours = adjacent.get(here);
                if (neighbours.size() > 1) neighbours.sort(priority);
                for (var edge : neighbours) {
                    if (graph.routes.containsKey(edge.other())) continue;
                    graph.routes.put(edge.other(), new Branch(root, here, branch.depth + 1, branch.metres + edge.metres()));
                    pending.addLast(edge.other());
                }
            }
        }
        for (long pos : ordered) {
            var branch = graph.routes.get(pos);
            if (branch == null) continue;
            var kind = parts.get(pos);
            if (kind.remote()) graph.endpoints.computeIfAbsent(branch.route, id -> new ArrayList<>()).add(pos);
            if (kind.range() > 0 && powered.contains(pos)) towers.add(new Tower(BlockPos.of(pos), branch.route, kind));
        }
        graph.towers = List.copyOf(towers);
        return graph;
    }

    static FiberGraph build(Map<Long, DeviceKind> parts, Set<Long> powered) { return build(parts, powered, Set.of()); }

    long revision() { return revision; }

    Path path(long from, long to) {
        var a = routes.get(from);
        var b = routes.get(to);
        if (a == null || b == null || a.route != b.route) return null;
        double total = a.metres + b.metres;
        var left = new ArrayList<Long>();
        var right = new ArrayList<Long>();
        while (from != to) {
            if (a.depth >= b.depth) {
                left.add(from);
                from = a.upstream;
                a = routes.get(from);
            } else {
                right.add(to);
                to = b.upstream;
                b = routes.get(to);
            }
        }
        long[] nodes = new long[left.size() + 1 + right.size()];
        for (int i = 0; i < left.size(); i++) nodes[i] = left.get(i);
        nodes[left.size()] = from;
        for (int i = 0; i < right.size(); i++) nodes[nodes.length - 1 - i] = right.get(i);
        return new Path(nodes, total - 2 * a.metres);
    }

    Set<Long> publish(RoutingPlanner.Patch patch) {
        revision++;
        Set<Long> changed = new HashSet<>();
        for (long pos : patch.affected()) {
            var before = routes.remove(pos);
            long old = before == null ? DISCONNECTED : before.route;
            long next = patch.graph().routeAt(pos);
            if (old != next) {
                if (old != DISCONNECTED) changed.add(old);
                if (next != DISCONNECTED) changed.add(next);
            }
            if (old != DISCONNECTED) endpoints.remove(old);
        }
        routes.putAll(patch.graph().routes);
        endpoints.putAll(patch.graph().endpoints);
        if (!patch.graph().towers.isEmpty() || towers.stream().anyMatch(t -> patch.affected().contains(t.block.asLong()))) {
            var next = new ArrayList<Tower>();
            for (var tower : towers) if (!patch.affected().contains(tower.block.asLong())) next.add(tower);
            next.addAll(patch.graph().towers);
            next.sort(Comparator.comparingLong(tower -> tower.block.asLong()));
            if (!next.equals(towers)) towers = List.copyOf(next);
        }
        return changed;
    }

    long routeAt(long pos) {
        Branch b = routes.get(pos);
        return b == null ? DISCONNECTED : b.route;
    }
    List<Long> endpoints(long route) { return endpoints.getOrDefault(route, List.of()); }
    List<Tower> towers() { return towers; }

    record Tower(BlockPos block, long route, DeviceKind model) { }
}
