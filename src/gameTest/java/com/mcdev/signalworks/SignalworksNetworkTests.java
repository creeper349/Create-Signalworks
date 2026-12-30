package com.mcdev.signalworks;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Signalworks.ID)
@PrefixGameTestTemplate(false)
public final class SignalworksNetworkTests {
    @GameTest(template = "empty_lab")
    public static void regionalRouting(GameTestHelper test) {
        var index = new NetworkIndex();
        var planner = new RoutingPlanner();
        var graph = FiberGraph.build(java.util.Map.of(), Set.of());
        var online = new HashSet<Long>();
        for (int i = 0; i < 100; i++) {
            var pos = at(i, 0);
            var kind = i == 0 ? DeviceKind.CORE_SWITCH : DeviceKind.SWITCH;
            put(index, pos, kind);
            online.add(pos.asLong());
            for (int j = 1; j <= 10; j++) {
                var endpoint = at(i, j);
                var model = j == 1 && i % 2 == 0 ? DeviceKind.BASE_STATION : DeviceKind.REDSTONE_CONTROLLER;
                put(index, endpoint, model);
                if (model.range() > 0) online.add(endpoint.asLong());
                if (j <= kind.ports()) {
                    int port = i == 0 && j == 10 ? 23 : j - 1;
                    index.addLink(new FiberLink(new FiberLink.Socket(pos, port), new FiberLink.Socket(endpoint, 0), pos.getCenter(), endpoint.getCenter()));
                }
            }
        }
        graph.publish(planner.update(index.takeChanges(online)));
        long saved = graph.routeAt(at(0, 10).asLong());
        test.assertTrue(saved == at(0, 0).asLong() && graph.towers().size() == 50, "24-port switch or stations missing");
        var first = at(84, 0);
        online.remove(first.asLong());
        index.touch(first.asLong());
        var patch = planner.update(index.takeChanges(online));
        var affected = graph.publish(patch);
        test.assertTrue(patch.affected().size() == 9 && !affected.contains(saved), "Remote topology change leaked to another LAN");
        test.assertTrue(graph.routeAt(at(0, 10).asLong()) == saved && graph.towers().size() == 49, "Unrelated route changed");
        test.assertTrue(graph.routeAt(at(84, 2).asLong()) == FiberGraph.DISCONNECTED && graph.routeAt(at(84, 1).asLong()) == FiberGraph.DISCONNECTED, "Unpowered switch still forwards traffic");
        var target = new FiberLink.Socket(at(0, 10), 0);
        index.removeLinks(target);
        graph.publish(planner.update(index.takeChanges(online)));
        test.assertTrue(graph.routeAt(target.position()) == FiberGraph.DISCONNECTED && index.atPosition(target.position()).isEmpty(), "Fiber removal left a ghost path");
        test.assertTrue(index.nearbyCables(at(0, 0)).size() < index.links().size() / 4, "Cable spatial filter missed");
        Signalworks.LOGGER.info("Routing fixture: 100 switches, 1000 terminals, 50 stations. Changed component contained {} nodes.", patch.affected().size());
        test.succeed();
    }

    @GameTest(template = "empty_lab")
    public static void redundantPaths(GameTestHelper test) {
        var index = new NetworkIndex();
        var planner = new RoutingPlanner();
        var graph = FiberGraph.build(java.util.Map.of(), Set.of());
        var online = Set.of(10L,20L,30L,40L);
        put(index, BlockPos.of(10),DeviceKind.CORE_SWITCH);
        put(index, BlockPos.of(20),DeviceKind.SWITCH);
        put(index, BlockPos.of(30),DeviceKind.SWITCH);
        put(index, BlockPos.of(40),DeviceKind.BASE_STATION);
        put(index, BlockPos.of(50),DeviceKind.CAMERA);
        put(index, BlockPos.of(60),DeviceKind.COMPUTER);
        put(index, BlockPos.of(70),DeviceKind.FIBER_JACK);
        for (var link : List.of(edge(10,0,20,0), edge(10,1,30,0), edge(20,1,30,1),
                edge(20,2,40,0), edge(30,2,70,6),edge(70,6,50,0),edge(30,3,60,0))) index.addLink(link);
        graph.publish(planner.update(index.takeChanges(online)));
        var local = graph.path(60,50);
        test.assertTrue(java.util.Arrays.equals(local.nodes(), new long[]{60,30,50}) && local.metres() == 90,
                "Passive coupler counted as equipment or incorrect cable length: " + local);
        test.assertTrue(java.util.Arrays.equals(graph.path(40,50).nodes(), new long[]{40,20,10,30,50}),
                "Loop failed to converge on a single tree");
        var budget = new LinkBudget();
        var capacity = (java.util.function.LongToIntFunction)id -> LinkBudget.capacity(index.at(id).kind());
        int quality = 0;
        for (int i=1; i<=8; i++) quality = budget.video(graph, i, 40, 50, 0, 100, capacity);
        test.assertTrue(quality == 55 && budget.streams(10) == 8 && budget.streams(70) == 0, "Radio capacity not applied to path");
        int independent = budget.video(graph, 9, 60, 50, 0, 100, capacity);
        test.assertTrue(independent == 100 && budget.streams(30) == 9 && budget.streams(10) == 8, "Local traffic crossed the backbone");
        index.removeLinks(new FiberLink.Socket(10,1));
        graph.publish(planner.update(index.takeChanges(online)));
        test.assertTrue(java.util.Arrays.equals(graph.path(40,50).nodes(), new long[]{40,20,30,50}),
                "Spare path did not take over");
        for (int i=1; i<=8; i++) budget.video(graph, i, 40, 50, 2, 100, capacity);
        test.assertTrue(budget.streams(10) == 0 && budget.streams(20) == 8, "Streaming traffic still on cut link");
        for (int i=1; i<=9; i++) budget.close(i);
        test.assertTrue(budget.streams(40) == 0 && budget.streams(30) == 0, "Closed video kept its reservations");
        for (int i=1; i<=4; i++) quality = budget.video(graph, i, 40, 40, 3, 100, capacity);
        test.assertTrue(quality == 55 && budget.streams(20) == 0, "Same-cell relay must use two radio directions");
        index.removeLinks(new FiberLink.Socket(70,6));
        graph.publish(planner.update(index.takeChanges(online)));
        test.assertTrue(graph.path(40,50) == null, "Removed passive run left a path");
        test.succeed();
    }

    private static FiberLink edge(long a, int pinA, long b, int pinB) {
        return new FiberLink(new FiberLink.Socket(a, pinA), new FiberLink.Socket(b, pinB),
                BlockPos.of(a).getCenter(), BlockPos.of(b).getCenter());
    }

    private static BlockPos at(int group, int port) { return new BlockPos(group * 48, 65, port); }

    private static void put(NetworkIndex index, BlockPos pos, DeviceKind type) {
        index.put(pos, new NetworkIndex.Part(type, null, "", false, null, false, false, 0));
    }

    @GameTest(template = "empty_lab")
    public static void radioRoaming(GameTestHelper test) {
        var a = new FiberGraph.Tower(BlockPos.ZERO, 1, DeviceKind.BASE_STATION);
        var b = new FiberGraph.Tower(BlockPos.ZERO.east(400), 2, DeviceKind.BASE_STATION);
        BlockPos between = a.block().east(202);
        var first = RadioCoverage.sample(List.of(a), between, null);
        var other = RadioCoverage.sample(List.of(a, b), between, null, first);
        test.assertTrue(first.strength() > other.strength() && other.tower() == first.tower(), "Neighboring network raised RSS or caused ping-pong");
        var handoff = RadioCoverage.sample(List.of(a, b), b.block(), null, other);
        test.assertTrue(handoff.route() == 2 && handoff.tower() == b.block().asLong(), "Roaming did not change cells");
        var service = new RadioCells();
        service.rebuild(List.of(a, b));
        test.assertTrue(service.at(b.block()).size() == 2 && service.at(b.block().east(2000)).isEmpty(), "Spatial station directory broken");
        test.succeed();
    }

    @GameTest(template = "empty_lab")
    public static void incrementalDirectory(GameTestHelper test) {
        var sender = new DirectoryDelta.Sender();
        var receiver = new DirectoryDelta.Receiver();
        var list = new java.util.ArrayList<SignalPackets.Device>();
        for (int i=0; i<1024; i++) list.add(new SignalPackets.Device(new BlockPos(i, 0, 0).asLong(), DeviceKind.SMART_LIGHT,
                "厂房照明 " + i, 1, 0, true, CameraRig.WIRED, 0, 0, 0, ""));
        var chat = List.of(new SignalPackets.Message("Inspection", "Power OK"));
        var initial = new SignalPackets.View(1,1,100,95,12,List.copyOf(list),chat);
        var packets = new java.util.ArrayList<DirectoryDelta>();
        sender.publish(initial, packets::add);
        test.assertTrue(packets.size() == 22, "Incomplete initial sync");
        var wire = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),test.getLevel().registryAccess());
        int bytes = 0;
        SignalPackets.View view = null;
        for (var delta : packets) {
            wire.clear();
            DirectoryDelta.CODEC.encode(wire,delta);
            bytes += wire.writerIndex();
            view = receiver.apply(DirectoryDelta.CODEC.decode(wire), BlockPos.ZERO);
            test.assertTrue(delta.changed().size() <= 48 && (view != null) == delta.last(), "Bad batch or early publish");
        }
        test.assertTrue(initial.equals(view), "Directory was truncated or reordered");
        packets.clear();
        sender.publish(initial, packets::add);
        test.assertTrue(packets.isEmpty(), "Idle directory produced traffic");
        var last = list.removeLast();
        list.add(new SignalPackets.Device(last.position(),last.kind(),last.label(),1,15,true,last.flags(),0,0,0,""));
        var updated = new SignalPackets.View(1,1,100,95,12,List.copyOf(list),chat);
        sender.publish(updated, packets::add);
        var patch = packets.getFirst();
        test.assertTrue(packets.size() == 1 && patch.changed().size() == 1 && patch.chat() == null, "Full resend for a single change");
        wire.clear();
        DirectoryDelta.CODEC.encode(wire,patch);
        test.assertTrue(updated.equals(receiver.apply(DirectoryDelta.CODEC.decode(wire),BlockPos.ZERO)), "Delta did not restore directory");
        Signalworks.LOGGER.info("SW_DIRECTORY devices=1024 initialBytes={} changeBytes={} idleBytes=0",bytes,wire.writerIndex());
        wire.release();
        packets.clear();
        var offline = new SignalPackets.View(1,0,99,0,0,List.of(),List.of());
        sender.publish(offline, packets::add);
        for (var delta : packets) view = receiver.apply(delta,BlockPos.ZERO);
        test.assertTrue(offline.equals(view), "Stale devices survived link loss");
        test.succeed();
    }

    @GameTest(template = "empty_lab")
    public static void sharedBudgetAndQueue(GameTestHelper test) {
        var scheduler = new LinkBudget();
        var queue = new ControlQueue();
        var graph = FiberGraph.build(java.util.Map.of(100L,DeviceKind.BASE_STATION,110L,DeviceKind.CAMERA), Set.of(100L),
                Set.of(edge(100,0,110,0)));
        int strength = 0;
        for (int i = 1; i <= 16; i++) strength = scheduler.video(graph, i, 100, 110, 0, 92, id -> 100);
        test.assertTrue(strength < 50 && scheduler.streams(100) == 16, "Shared base station bandwidth not enforced");
        scheduler.expire(22);
        test.assertTrue(scheduler.video(graph, 1, 100, 110, 23, 92, id -> 100) == 92, "Stale viewers consumed bandwidth");
        var cmd = new SignalPackets.Command(42, 1, SignalPackets.Operation.AUX_LIGHT, 2, 1, "");
        test.assertTrue(queue.offer(cmd, 15) && !queue.offer(cmd, 16) && queue.poll(16) == cmd && queue.poll(17) == null, "Command replayed");
        queue.offer(new SignalPackets.Command(42, 2, SignalPackets.Operation.WATCH, 3, 0, ""), 17);
        var last = new SignalPackets.Command(42, 3, SignalPackets.Operation.REDSTONE, 2, 15, "");
        queue.offer(last, 17);
        queue.finish();
        test.assertTrue(queue.poll(18) == last && queue.empty(), "Closing the UI lost an acknowledged output or kept a camera lease");
        test.succeed();
    }
}
