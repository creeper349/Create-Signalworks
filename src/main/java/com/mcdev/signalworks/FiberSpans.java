package com.mcdev.signalworks;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Join sleeves first. A span connects equipment ports, independent of how many supports it passes. */
final class FiberSpans {
    record Edge(long other, double metres) { }
    private final Map<FiberLink.Socket, FiberLink.Socket> parent = new HashMap<>();
    private final Map<FiberLink.Socket, Double> lengths = new HashMap<>();
    private final Map<FiberLink.Socket, Long> firstTerminal = new HashMap<>();
    private static final Comparator<FiberLink.Socket> SOCKET_ORDER =
            Comparator.comparingLong(FiberLink.Socket::position).thenComparingInt(FiberLink.Socket::port);

    Map<Long, List<Edge>> build(Map<Long, DeviceKind> parts, Set<Long> powered, Set<FiberLink> links, List<Long> order) {
        var wired = new HashSet<Long>();
        for (var link : links) {
            if (!valid(parts, link.a()) || !valid(parts, link.b())) continue;
            if (off(parts, powered, link.a().position()) || off(parts, powered, link.b().position())) continue;
            union(parent, link.a(), link.b());
            wired.add(link.a().position());
            wired.add(link.b().position());
        }
        // The original solid fibre block was a shared bus.
        for (var entry : parts.entrySet()) {
            long pos = entry.getKey();
            var kind = entry.getValue();
            if (kind != DeviceKind.FIBER && (!kind.wired() || wired.contains(pos) || off(parts, powered, pos))) continue;
            for (var direction : Direction.values()) {
                long other = BlockPos.offset(pos, direction);
                if (parts.get(other) != DeviceKind.FIBER) continue;
                union(parent, socket(pos, 0), socket(other, 0));
                if (kind != DeviceKind.FIBER) break;
            }
        }
        for (var link : links) {
            if (parent.containsKey(link.a()) && parent.containsKey(link.b()))
                lengths.merge(root(parent, link.a()), link.path().length(), Double::sum);
        }
        var adjacent = new HashMap<Long, List<Edge>>();
        for (long pos : order) {
            var kind = parts.get(pos);
            for (int port = 0; port < kind.ports(); port++) {
                var socket = socket(pos, port);
                if (!parent.containsKey(socket)) continue;
                var wire = root(parent, socket);
                Long head = firstTerminal.putIfAbsent(wire, pos);
                if (head == null || head == pos) continue;
                Double length = lengths.get(wire);
                double metres = length != null ? length : Math.sqrt(BlockPos.of(head).distSqr(BlockPos.of(pos)));
                adjacent.computeIfAbsent(head, k -> new ArrayList<>()).add(new Edge(pos, metres));
                adjacent.computeIfAbsent(pos, k -> new ArrayList<>()).add(new Edge(head, metres));
            }
        }
        return adjacent;
    }

    private static boolean off(Map<Long, DeviceKind> parts, Set<Long> powered, long pos) {
        return parts.get(pos).switchUnit() && !powered.contains(pos);
    }

    private static boolean valid(Map<Long, DeviceKind> parts, FiberLink.Socket socket) {
        DeviceKind kind = parts.get(socket.position());
        if (kind == null || socket.port() < 0) return false;
        return socket.port() < kind.ports();
    }

    private static FiberLink.Socket socket(long position, int port) { return new FiberLink.Socket(position, port); }

    private static FiberLink.Socket root(Map<FiberLink.Socket, FiberLink.Socket> parent, FiberLink.Socket entry) {
        parent.putIfAbsent(entry, entry);
        FiberLink.Socket root = entry;
        while (!parent.get(root).equals(root)) root = parent.get(root);
        while (!entry.equals(root)) {
            FiberLink.Socket next = parent.put(entry, root);
            entry = next;
        }
        return root;
    }

    private static void union(Map<FiberLink.Socket, FiberLink.Socket> parent, FiberLink.Socket a, FiberLink.Socket b) {
        FiberLink.Socket first = root(parent, a);
        FiberLink.Socket second = root(parent, b);
        if (SOCKET_ORDER.compare(first, second) <= 0) parent.put(second, first);
        else parent.put(first, second);
    }
}
