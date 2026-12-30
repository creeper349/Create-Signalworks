package com.mcdev.signalworks;

import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;

final class WorldNetwork {
    private static final TicketType<BlockPos> CAMERA_TICKET = TicketType.create("signalworks_camera", Comparator.comparingLong(BlockPos::asLong), 60);
    private static final TicketType<UUID> WORKER = TicketType.create("signalworks_robot", UUID::compareTo, 90);
    final Map<UUID, ThreePhaseMeter> meters = new HashMap<>();
    final Map<UUID, RobotEntity> robots = new HashMap<>();
    private final Map<UUID, Set<ChunkPos>> working = new HashMap<>();
    final ServerLevel level;
    final NetworkIndex index;
    final LinkBudget traffic = new LinkBudget();
    private final Map<Long, MachineEntity> loaded = new HashMap<>();
    private final Set<Long> poweredTowers = new HashSet<>();
    private final Map<Long, CameraLease> cameras = new HashMap<>();
    private final Map<Long, ChatLog> chats = new HashMap<>();
    private final RoutingPlanner planner = new RoutingPlanner();
    private final FiberGraph graph = FiberGraph.build(Map.of(), Set.of());
    private final RadioCells cells = new RadioCells();
    private final Map<Long, List<Long>> wirelessByRoute = new HashMap<>();
    private boolean directoryDirty = true;
    private int directoryRetry = Integer.MAX_VALUE;
    private long revision = 1;
    private long cableRevision = 1;
    private int clock;
    private ExecutorService routing;
    private final RadioTerrain terrain;
    private final Map<Long, RadioQuery> reception = new HashMap<>();
    private long submitted;
    private long published;
    private Future<RoutingPlanner.Patch> task;
    private final NativeCameraFeed.ActorSamples samples = new NativeCameraFeed.ActorSamples();
    private int viewers;

    WorldNetwork(ServerLevel level) {
        this.level = level;
        index = NetworkIndex.of(level);
        terrain = TerrainEvents.obtain(level);
    }

    void addRobot(RobotEntity robot) {
        robots.put(robot.getUUID(), robot);
        if (robot.job.busy()) keepRobot(robot, true);
    }

    void removeRobot(RobotEntity robot) {
        if (robots.remove(robot.getUUID(), robot)) keepRobot(robot, false);
    }

    void keepRobot(RobotEntity robot, boolean active) {
        UUID id = robot.getUUID();
        var last = working.getOrDefault(id, Set.of());
        if (!active || robot.energy() <= 0 || robots.get(id) != robot) {
            for (var pos : last) level.getChunkSource().removeRegionTicket(WORKER, pos, 2, id);
            working.remove(id);
            return;
        }
        if (last.isEmpty() && working.size() >= SignalConfig.WORKERS.get()) return;

        // A worker crossing into a non-ticking chunk cannot renew its own ticket.
        int x = robot.getBlockX(), z = robot.getBlockZ();
        var min = new ChunkPos((x - 3) >> 4, (z - 3) >> 4);
        var max = new ChunkPos((x + 3) >> 4, (z + 3) >> 4);
        int count = (max.x - min.x + 1) * (max.z - min.z + 1);
        if (last.size() == count && last.contains(min) && last.contains(max)) return;
        Set<ChunkPos> occupied = new HashSet<>(4);
        for (int cx = min.x; cx <= max.x; cx++)
            for (int cz = min.z; cz <= max.z; cz++)
                occupied.add(new ChunkPos(cx, cz));
        for (var pos : occupied) {
            if (!last.contains(pos))
                level.getChunkSource().addRegionTicket(WORKER, pos, 2, id);
        }
        for (var pos : last) if (!occupied.contains(pos)) level.getChunkSource().removeRegionTicket(WORKER, pos, 2, id);
        working.put(id, occupied);
    }

    void addFiber(BlockPos pos) {
        if (index.put(pos, NetworkIndex.Part.FIBER)) revision++;
    }

    void addJack(BlockPos pos, int mask) {
        if (index.put(pos, new NetworkIndex.Part(DeviceKind.FIBER_JACK, null, "", false, null, false, false, mask))) revision++;
    }

    String connect(FiberLink link) {
        if (link.a().equals(link.b()) || !know(link.a()) || !know(link.b())) return "fiber_bad_endpoint";
        for (FiberLink existing : index.atPosition(link.a().position())) {
            if (existing.touches(link.a()) && existing.touches(link.b())) return "fiber_duplicate";
        }
        if (full(link.a()) || full(link.b())) return "fiber_full";
        index.addLink(link);
        revision++;
        cableRevision++;
        return "fiber_connected";
    }

    boolean know(FiberLink.Socket socket) {
        var part = index.at(socket.position());
        if (part == null) {
            BlockPos pos = BlockPos.of(socket.position());
            if (!level.hasChunkAt(pos)) return false;
            if (level.getBlockEntity(pos) instanceof MachineEntity machine) attach(machine);
            else if (level.getBlockState(pos).getBlock() instanceof FiberJackBlock) addJack(pos, FiberJackBlock.mask(level.getBlockState(pos)));
            else if (FiberSpoolItem.portCount(level.getBlockState(pos)) > 0) addJack(pos, (1 << FiberSpoolItem.portCount(level.getBlockState(pos))) - 1);
            part = index.at(socket.position());
        }
        if (part == null || socket.port() < 0) return false;
        if (part.kind() == DeviceKind.FIBER_JACK) return socket.port() < 8 && (part.sockets() & (1 << socket.port())) != 0;
        if (part.kind().switchUnit()) return socket.port() < part.kind().ports();
        return part.kind().wired() && socket.port() == 0;
    }

    private boolean full(FiberLink.Socket socket) {
        int capacity = index.at(socket.position()).kind() == DeviceKind.FIBER_JACK ? 2 : 1;
        return index.atPosition(socket.position()).stream().filter(link -> link.touches(socket)).limit(capacity).count() >= capacity;
    }

    boolean cutConcealed(FiberLink.Socket socket, ServerPlayer player) {
        for (var link : index.atPosition(socket.position())) {
            if (!link.concealed() || !link.touches(socket)) continue;
            var other = index.at(link.a().equals(socket) ? link.b().position() : link.a().position());
            if (other != null && !other.visibleTo(player)) continue;
            index.dropLink(link);
            index.setDirty();
            revision++;
            cableRevision++;
            return true;
        }
        return false;
    }

    boolean disconnect(FiberLink.Socket socket) {
        return disconnect(socket, true);
    }

    boolean disconnect(FiberLink.Socket socket, boolean includeConcealed) {
        if (!index.removeLinks(socket,includeConcealed)) return false;
        revision++;
        cableRevision++;
        return true;
    }

    void reorient(BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        if (!index.hidden.all().isEmpty()) index.hidden.refresh(pos,com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData.load(level));
        long packed = pos.asLong();
        for (var link : Set.copyOf(index.atPosition(packed))) {
            var first = link.a().position() == packed ? FiberSpoolItem.point(state, pos, link.a().port()) : link.first();
            var second = link.b().position() == packed ? FiberSpoolItem.point(state, pos, link.b().port()) : link.second();
            index.dropLink(link);
            index.addLink(new FiberLink(link.a(), link.b(), first, second,link.bends()));
            cableRevision++;
            revision++;
        }
    }

    long cableRevision() { return cableRevision; }

    List<FiberLink> visibleFibers(BlockPos pos) {
        var point = net.minecraft.world.phys.Vec3.atCenterOf(pos);
        return index.nearbyCables(pos).stream().filter(link -> {
            var delta = link.second().subtract(link.first());
            double t = delta.lengthSqr() < .001 ? 0 : net.minecraft.util.Mth.clamp(point.subtract(link.first()).dot(delta) / delta.lengthSqr(), 0, 1);
            return link.first().add(delta.scale(t)).distanceToSqr(point) < 144 * 144;
        }).limit(768).toList();
    }

    void removePart(BlockPos pos) {
        if (index.remove(pos)) {
            directoryDirty = true;
            revision++;
            cableRevision++;
        }
        long packed = pos.asLong();
        loaded.remove(packed);
        reception.remove(packed);
        if (poweredTowers.remove(packed)) revision++;
    }

    void cameraChanged(BlockPos pos) {
        for (CameraLease lease : cameras.values()) lease.video.dirty(pos);
    }

    void cameraLight(net.minecraft.world.level.LightLayer layer, net.minecraft.core.SectionPos pos) {
        int base = level.getChunkSource().getLightEngine().getMinLightSection();
        for (CameraLease lease : cameras.values()) lease.video.light(layer, pos, base);
    }

    void attach(MachineEntity machine) {
        BlockPos pos = machine.getBlockPos();
        loaded.put(pos.asLong(), machine);
        var old = index.at(pos.asLong());
        var part = machine.part();
        if (index.put(pos, part)) revision++;
        if (old == null || old.radio() != part.radio()) {
            directoryDirty = true;
            if (!part.radio()) reception.remove(pos.asLong());
        }
    }

    void detach(MachineEntity machine) {
        long position = machine.getBlockPos().asLong();
        loaded.remove(position, machine);
    }

    private void updateTowers() {
        if (index.towerPositions().isEmpty()) return;
        var devices = DevicesSavedData.load(level);
        for (long position : index.towerPositions()) {
            ElectricalLoad device = devices.getDevice(BlockPos.of(position), ElectricalLoad.class);
            boolean powered = device != null && device.supply().online();
            if (powered ? poweredTowers.add(position) : poweredTowers.remove(position)) {
                index.touch(position);
                revision++;
            }
        }
    }

    void tick(ExecutorService worker, ExecutorService radio, int now) {
        routing = radio;
        clock = now;
        if (!meters.isEmpty()) meters.entrySet().removeIf(entry -> entry.getValue().tick(level, level.getServer().getPlayerList().getPlayer(entry.getKey())));
        if (now % 5 == 0) updateTowers();
        if (now % 40 == 0) {
            // The first entity tick can arrive after the initial ticket expires on a slow chunk load.
            working.forEach((id, area) -> {
                for (var pos : area) level.getChunkSource().addRegionTicket(WORKER, pos, 2, id);
            });
            if (!index.hidden.all().isEmpty()) index.hidden.purge(com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData.load(level));
        }
        if (task != null && task.isDone()) {
            try {
                var oldTowers = graph.towers();
                var changed = graph.publish(task.get());
                changed.forEach(chats::remove);
                if (oldTowers != graph.towers()) cells.rebuild(graph.towers());
                directoryDirty = true;
                published = submitted;
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
            } catch (ExecutionException error) {
                index.topology().keySet().forEach(index::touch);
                Signalworks.LOGGER.error("Signalworks could not update the fiber topology", error.getCause());
            }
            task = null;
        }
        if (task == null && !ready()) {
            var updates = index.takeChanges(poweredTowers);
            submitted = revision;
            task = worker.submit(() -> planner.update(updates));
        }
        if (now % 20 == 0) {
            traffic.expire(now);
            cameras.values().forEach(this::refreshTicket);
            directoryDirty = true;
        }
        if (now % 200 == 0) chats.values().removeIf(log -> now - log.lastMessage > 20 * 60 * 15);
    }

    boolean ready() { return revision == published; }
    boolean initialized() { return published != 0; }

    FiberGraph graph() { return graph; }

    RadioCoverage signalAt(BlockPos pos) {
        if (routing == null || graph.towers().isEmpty()) return RadioCoverage.NONE;
        long key = pos.asLong();
        return sample(reception.computeIfAbsent(key, id -> new RadioQuery()), pos);
    }

    RadioCoverage sample(RadioQuery query, BlockPos pos) {
        if (routing == null) return RadioCoverage.NONE;
        var towers = cells.at(pos);
        if (query.towers != towers) {
            if (query.pending != null) query.pending.cancel(false);
            query.pending = null;
            query.towers = towers;
            if (towers.stream().noneMatch(t -> t.route() == query.coverage.route() && t.block().asLong() == query.coverage.tower()))
                query.coverage = RadioCoverage.NONE;
            query.refresh = 0;
        }
        if (towers.isEmpty()) return RadioCoverage.NONE;
        if (query.pending != null && query.pending.isDone()) {
            try {
                query.coverage = query.pending.get();
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
            } catch (ExecutionException error) {
                Signalworks.LOGGER.warn("Signalworks radio calculation failed", error.getCause());
            }
            query.pending = null;
        }
        boolean moving = query.location != null && pos.distSqr(query.location) >= 4;
        if (query.pending == null && (clock >= query.refresh || moving)) {
            BlockPos location = pos.immutable();
            var previous = query.coverage;
            try {
                query.pending = routing.submit(() -> RadioCoverage.sample(towers, location, terrain, previous));
                query.location = location;
                query.refresh = clock + 40;
            } catch (java.util.concurrent.RejectedExecutionException busy) {
                query.refresh = clock + 2;
            }
        }
        return query.coverage;
    }

    int capacity(long pos) {
        var part = index.at(pos);
        return part == null ? 1000 : LinkBudget.capacity(part.kind());
    }

    long routeAt(long pos) {
        NetworkIndex.Part part = index.at(pos);
        long wired = graph.routeAt(pos);
        return wired == FiberGraph.DISCONNECTED && part != null && part.radio() ? signalAt(BlockPos.of(pos)).route() : wired;
    }

    MachineEntity machine(long position) {
        MachineEntity machine = loaded.get(position);
        if (machine == null || machine.isRemoved()) return null;
        var chunk = new ChunkPos(machine.getBlockPos());
        return level.getChunkSource().getChunkNow(chunk.x, chunk.z) == null ? null : machine;
    }

    boolean refreshWirelessDirectory() {
        if (directoryDirty || clock >= directoryRetry) {
            wirelessByRoute.clear();
            directoryRetry = Integer.MAX_VALUE;
            for (long pos : index.wirelessPositions()) {
                if (graph.routeAt(pos) != FiberGraph.DISCONNECTED) continue;
                long network = routeAt(pos);
                if (network != FiberGraph.DISCONNECTED) wirelessByRoute.computeIfAbsent(network, id -> new ArrayList<>()).add(pos);
                else {
                    var radio = reception.get(pos);
                    if (radio != null && radio.pending != null) directoryRetry = clock + 2;
                }
            }
            directoryDirty = false;
        }
        return directoryRetry != Integer.MAX_VALUE;
    }

    List<SignalPackets.Device> devices(ServerPlayer player, long route, java.util.UUID address) {
        List<Long> nearby = new ArrayList<>();
        for (long pos : graph.endpoints(route)) {
            NetworkIndex.Part part = index.at(pos);
            if (part != null && part.visibleTo(player)) nearby.add(pos);
        }
        refreshWirelessDirectory();
        for (long pos : wirelessByRoute.getOrDefault(route, List.of())) {
            NetworkIndex.Part part = index.at(pos);
            if (part != null && part.kind().remote() && part.visibleTo(player)) nearby.add(pos);
        }
        List<SignalPackets.Device> result = new ArrayList<>(nearby.size());
        var screens = new HashMap<Long, SignalPackets.Device>();
        var mail = MailStore.of(level.getServer());
        for (long pos : nearby) {
            NetworkIndex.Part part = index.at(pos);
            MachineEntity machine = machine(pos);
            int status = SignalPackets.Device.OFFLINE;
            int value = 0;
            if (machine != null && machine.powered()) {
                status = machine.printing() ? SignalPackets.Device.BUSY : SignalPackets.Device.ONLINE;
                value = machine.setpoint();
            } else if (machine == null && part.video()) {
                status = SignalPackets.Device.SLEEPING;
            }
            if (machine != null && machine.furnace() != null) value = machine.furnace().progress();
            if (machine != null && machine.kind().display()) value = machine.panel().enabled() ? 1 : 0;
            if (machine != null && machine.kind().turret()) value = machine.ammunition().getStackInSlot(0).getCount();
            if (machine != null && machine.kind().speaker()) value = machine.speaker().mode();
            boolean paired = !SignalNetwork.requiresPair(part.kind()) || part.identity() != null
                    && mail.paired(address, SignalNetwork.binding(this, part));
            int flags = machine != null ? NativeCameraFeed.rigFlags(machine) : (part.video() ? CameraRig.VIDEO : 0)
                    | (part.kind().motorized() ? CameraRig.MOTORIZED : 0);
            if (graph.routeAt(pos) != FiberGraph.DISCONNECTED) flags |= CameraRig.WIRED;
            var device = new SignalPackets.Device(pos, part.kind(), part.label(), status, value, paired, flags,
                    machine == null ? 0 : Math.round(machine.rig().yaw()), machine == null ? 0 : Math.round(machine.rig().pitch()),
                    machine == null ? CameraRig.MAX_POWER : machine.rig().launchPower(),
                    paired && machine != null && part.kind().turret() ? machine.rig().targets().text() : "");
            if (machine != null && part.kind().display()) {
                long root = machine.panel().layout().anchor().asLong();
                var previous = screens.get(root);
                if (previous == null || selectPanel(root, device, previous)) screens.put(root, device);
            } else result.add(device);
        }
        result.addAll(screens.values());
        return result;
    }

    private static boolean selectPanel(long root, SignalPackets.Device a, SignalPackets.Device b) {
        if (a.status() != b.status()) return a.status() == SignalPackets.Device.ONLINE;
        if (a.paired() != b.paired()) return a.paired();
        if (a.position() == root || b.position() == root) return a.position() == root;
        return a.position() < b.position();
    }

    void message(long route, SignalPackets.Message message, int now) {
        if (chats.size() >= 256 && !chats.containsKey(route)) {
            chats.entrySet().stream().min(Comparator.comparingInt(entry -> entry.getValue().lastMessage))
                    .ifPresent(entry -> chats.remove(entry.getKey()));
        }
        ChatLog log = chats.computeIfAbsent(route, ignored -> new ChatLog());
        if (log.messages.size() >= SignalPackets.CHAT_HISTORY) log.messages.removeFirst();
        log.messages.addLast(message);
        log.lastMessage = now;
    }

    List<SignalPackets.Message> messages(long route) {
        ChatLog log = chats.get(route);
        return log == null ? List.of() : List.copyOf(log.messages);
    }

    boolean retainCamera(long pos) {
        if (viewers >= SignalConfig.VIEWERS.get() || cameras.size() >= SignalConfig.CAMERAS.get() && !cameras.containsKey(pos)) return false;
        CameraLease lease = cameras.get(pos);
        if (lease == null) {
            lease = new CameraLease(BlockPos.of(pos), samples);
            cameras.put(pos, lease);
            TerrainEvents.WATCHED.add(level);
            refreshTicket(lease);
        }
        lease.viewers++;
        viewers++;
        return true;
    }

    private void refreshTicket(CameraLease lease) {
        for (ChunkPos chunk : lease.video.area()) level.getChunkSource().addRegionTicket(CAMERA_TICKET, chunk, lease.ticketRadius(chunk), lease.position);
    }

    void releaseCamera(long position) {
        CameraLease lease = cameras.get(position);
        if (lease == null) return;
        viewers--;
        if (--lease.viewers == 0) {
            cameras.remove(position);
            if (cameras.isEmpty()) {
                samples.clear();
                TerrainEvents.WATCHED.remove(level);
            }
            removeTickets(lease);
        }
    }


    NativeCameraFeed video(long camera) { return cameras.get(camera).video; }

    private void removeTickets(CameraLease lease) {
        for (ChunkPos chunk : lease.video.area()) level.getChunkSource().removeRegionTicket(CAMERA_TICKET, chunk, lease.ticketRadius(chunk), lease.position);
    }

    void close() {
        for (CameraLease lease : cameras.values()) {
            removeTickets(lease);
        }
        cameras.clear();
        working.forEach((id, area) -> area.forEach(pos -> level.getChunkSource().removeRegionTicket(WORKER, pos, 2, id)));
        robots.clear();
        working.clear();
        TerrainEvents.WATCHED.remove(level);
        if (task != null) task.cancel(true);
    }

    static final class RadioQuery {
        List<FiberGraph.Tower> towers;
        BlockPos location;
        Future<RadioCoverage> pending;
        RadioCoverage coverage = RadioCoverage.NONE;
        int refresh;
    }

    private static final class ChatLog {
        final ArrayDeque<SignalPackets.Message> messages = new ArrayDeque<>();
        int lastMessage;
    }

    private static final class CameraLease {
        final BlockPos position;
        final ChunkPos chunk;
        final int simulation;
        int viewers;
        final NativeCameraFeed video;

        CameraLease(BlockPos position, NativeCameraFeed.ActorSamples samples) {
            this.position = position;
            chunk = new ChunkPos(position);
            int radius = SignalConfig.CAMERA_RADIUS.get();
            video = new NativeCameraFeed(chunk, radius, samples);
            simulation = Math.min(radius, SignalConfig.SIMULATION.get());
        }

        int ticketRadius(ChunkPos target) {
            return target.getChessboardDistance(chunk) <= simulation ? 2 : 0;
        }
    }
}
