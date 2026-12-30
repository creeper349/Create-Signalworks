package com.mcdev.signalworks;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Owned by the routing thread. Mutations contain both ends of a changed cable. */
final class RoutingPlanner {
    record Node(long id, DeviceKind type, boolean powered, Set<FiberLink> links) { }
    record Patch(Set<Long> affected, FiberGraph graph) { }
    private final Map<Long, Node> nodes = new HashMap<>();

    Patch update(List<Node> changes) {
        var pending = new ArrayDeque<Long>();
        for (Node node : changes) {
            var old = node.type == null ? nodes.remove(node.id) : nodes.put(node.id, node);
            pending.add(node.id);
            if (old != null && old.type == DeviceKind.FIBER) neighbors(node.id, pending);
        }
        var affected = new HashSet<Long>();
        var area = new HashMap<Long, DeviceKind>();
        var powered = new HashSet<Long>();
        var edges = new HashSet<FiberLink>();
        while (!pending.isEmpty()) {
            long id = pending.removeFirst();
            if (!affected.add(id)) continue;
            Node node = nodes.get(id);
            if (node == null) continue;
            area.put(id, node.type);
            if (node.powered) powered.add(id);
            for (var link : node.links) {
                if (edges.add(link)) {
                    pending.add(link.a().position());
                    pending.add(link.b().position());
                }
            }
            if (node.type == DeviceKind.FIBER) neighbors(id, pending);
            else if (node.type.wired()) {
                for (var direction : Direction.values()) {
                    long next = BlockPos.offset(id, direction);
                    var other = nodes.get(next);
                    if (other != null && other.type == DeviceKind.FIBER) pending.add(next);
                }
            }
        }
        return new Patch(affected, FiberGraph.build(area, powered, edges));
    }

    private void neighbors(long id, ArrayDeque<Long> pending) {
        for (var direction : Direction.values()) {
            long next = BlockPos.offset(id, direction);
            if (nodes.containsKey(next)) pending.add(next);
        }
    }
}
