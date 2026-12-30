package com.mcdev.signalworks;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

final class SignalNetwork {
    private static final long NO_POSITION = FiberGraph.DISCONNECTED;
    private static final int SESSION_IDLE = 20 * 12;
    private static final int CAMERA_WARMUP = 20 * 7;
    private static final Map<MinecraftServer, SignalNetwork> SERVERS = new IdentityHashMap<>();
    private final MinecraftServer server;
    private final PhoneLifetime phones;
    private final Map<ServerLevel, WorldNetwork> worlds = new IdentityHashMap<>();
    private final Map<UUID, Session> sessions = new HashMap<>();
    private final Map<UUID, Inspector> inspectors = new HashMap<>();
    private final Map<UUID, WireView> wireViews = new HashMap<>();
    private final Map<UUID, StationPackets.Snapshot> stationViews = new HashMap<>();
    private final Map<UUID, Integer> lastMessage = new HashMap<>();
    private final Map<UUID, Listener> listeners = new HashMap<>();
    private final ExecutorService worker = Executors.newSingleThreadExecutor(job -> {
        Thread thread = new Thread(job, "Signalworks fiber routing");
        thread.setDaemon(true);
        return thread;
    });
    private final ExecutorService radio = new java.util.concurrent.ThreadPoolExecutor(1, 2, 20L,
            java.util.concurrent.TimeUnit.SECONDS, new java.util.concurrent.ArrayBlockingQueue<>(4096), job -> {
        Thread thread = new Thread(job, "Signalworks radio coverage");
        thread.setDaemon(true);
        return thread;
    });
    private long nextSession;
    private int now;

    private SignalNetwork(MinecraftServer server) {
        this.server = server;
        phones = PhoneLifetime.of(server);
    }

    static SignalNetwork get(MinecraftServer server) { return SERVERS.computeIfAbsent(server, SignalNetwork::new); }

    static WorldNetwork level(ServerLevel level) {
        return get(level.getServer()).worlds.computeIfAbsent(level, WorldNetwork::new);
    }

    static WorldNetwork existing(ServerLevel level) {
        SignalNetwork network = SERVERS.get(level.getServer());
        return network == null ? null : network.worlds.get(level);
    }

    static void detach(ServerLevel level, MachineEntity machine) {
        SignalNetwork signals = SERVERS.get(level.getServer());
        if (signals != null) {
            WorldNetwork world = signals.worlds.get(level);
            if (world != null) world.detach(machine);
        }
    }

    static void onServerStarted(net.neoforged.neoforge.event.server.ServerStartedEvent event) {
        for (ServerLevel world : event.getServer().getAllLevels()) level(world);
    }

    static void onServerTick(ServerTickEvent.Post event) {
        SignalNetwork network = SERVERS.get(event.getServer());
        if (network != null) network.tick();
    }

    static void onServerStopping(ServerStoppingEvent event) {
        SignalNetwork network = SERVERS.remove(event.getServer());
        if (network == null) return;
        network.worlds.values().forEach(WorldNetwork::close);
        network.worker.shutdownNow();
        network.radio.shutdownNow();
    }

    static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SignalNetwork network = SERVERS.get(player.server);
            if (network != null) {
                network.close(player.getUUID());
                network.lastMessage.remove(player.getUUID());
                network.listeners.remove(player.getUUID());
                network.wireViews.remove(player.getUUID());
                network.inspectors.remove(player.getUUID());
                network.stationViews.remove(player.getUUID());
            }
        }
    }

    static void onLevelUnload(LevelEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        SignalNetwork network = SERVERS.get(level.getServer());
        if (network == null) return;
        WorldNetwork world = network.worlds.remove(level);
        if (world != null) world.close();
    }

    void openComputer(ServerPlayer player, MachineEntity computer) {
        if (!computer.powered()) { MachineEntity.tell(player, "no_power"); return; }
        MailStore.of(server).register(computer.identity(), computer.terminalName());
        open(player, new Session(++nextSession, level(player.serverLevel()), now, computer, null, null, computer.identity()));
    }

    void openHandset(ServerPlayer player, InteractionHand hand, ItemStack handset) {
        if (!player.getAbilities().instabuild && HandsetItem.charge(handset) == 0) {
            MachineEntity.tell(player, "battery_empty");
            return;
        }
        String label = handset.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME) ? handset.getHoverName().getString() : player.getGameProfile().getName();
        UUID address = HandsetItem.identity(MailStore.of(server), handset, label);
        open(player, new Session(++nextSession, level(player.serverLevel()), now, null, hand, handset, address));
    }

    private void open(ServerPlayer player, Session session) {
        close(player.getUUID());
        sessions.put(player.getUUID(), session);
        PacketDistributor.sendToPlayer(player, new SignalPackets.Open(session.id, session.mobile()));
        sendView(player, session);
        sendInbox(player, session, true);
    }

    private void close(UUID player) {
        Session session = sessions.remove(player);
        if (session != null) session.stopCamera();
    }

    private void tick() {
        now++;
        phones.tick(server);
        if (now % 5 == 0) for (var player : server.getPlayerList().getPlayers()) {
            if (!ConduitTool.held(player)) { inspectors.remove(player.getUUID()); continue; }
            var world = level(player.serverLevel());
            var state = new Inspector(world,world.cableRevision(),world.index.hidden.revision(),player.chunkPosition().toLong());
            if (!state.equals(inspectors.put(player.getUUID(),state)))
                PacketDistributor.sendToPlayer(player,ConduitView.inspect(player,world));
        }
        if (now % 20 == 0) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                syncWires(player);
                if (now % 40 == 0) syncStations(player);
            }
        }
        worlds.values().forEach(world -> world.tick(worker, radio, now));
        if (!listeners.isEmpty()) listeners.entrySet().removeIf(entry -> deliver(entry.getKey(),entry.getValue()));
        Iterator<Map.Entry<UUID, Session>> active = sessions.entrySet().iterator();
        while (active.hasNext()) {
            var entry = active.next();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            Session session = entry.getValue();
            if (player == null || !valid(player, session) || now - session.lastSeen > SESSION_IDLE) {
                session.stopCamera();
                if (player != null) notify(player, session, "terminal_closed", true, true);
                active.remove();
                continue;
            }
            if (session.mobile() && !player.getAbilities().instabuild && now - session.lastDrain >= 20) {
                session.lastDrain = now;
                int battery = HandsetItem.charge(session.handset) - 1;
                HandsetItem.setCharge(session.handset, battery);
                if (battery <= 0) {
                    session.stopCamera();
                    notify(player, session, "battery_empty", true, true);
                    active.remove();
                    continue;
                }
            }
            var command = session.commands.poll(now);
            if (command != null) {
                execute(player, session, command);
                PacketDistributor.sendToPlayer(player, new SignalPackets.Receipt(session.id, command.serial()));
            }
            if (session.closing) {
                if (session.commands.empty()) active.remove();
                continue;
            }
            if (session.scripting != null && now % 8 == 0) sendScript(player, session, false);
            if (session.fleet && now % 10 == 0) sendFleet(player, session);
            if (session.inspect != NO_POSITION && now % 5 == 0) sendReadout(player, session);
            if (session.camera != NO_POSITION && session.world.initialized()) tickCamera(player, session);
            if (now % 20 == 0 || now >= session.refreshDirectory) sendView(player, session);
            if (now % 20 == 0) sendInbox(player, session, false);
        }
    }

    private void syncWires(ServerPlayer player) {
        WorldNetwork world = level(player.serverLevel());
        WireView state = new WireView(world, world.cableRevision(), player.chunkPosition().toLong());
        if (!state.equals(wireViews.put(player.getUUID(), state))) {
            PacketDistributor.sendToPlayer(player, new SignalPackets.Fibers(player.serverLevel().dimension().location().toString(),
                    world.visibleFibers(player.blockPosition())));
        }
    }

    private void syncStations(ServerPlayer player) {
        WorldNetwork world = level(player.serverLevel());
        var pos = player.blockPosition();
        var active = world.graph().towers().stream().map(tower -> tower.block().asLong()).collect(java.util.stream.Collectors.toSet());
        var stations = world.index.towerPositions().stream()
                .filter(key -> BlockPos.of(key).distSqr(pos) <= 2048L * 2048)
                .sorted(java.util.Comparator.comparingDouble(key -> BlockPos.of(key).distSqr(pos)))
                .filter(key -> world.index.at(key).kind().range() > 0 && world.index.at(key).visibleTo(player))
                .limit(StationPackets.LIMIT)
                .map(key -> {
                    var item = world.index.at(key);
                    return new StationPackets.Station(key, item.kind(), item.label(), active.contains(key));
                }).toList();
        var snapshot = new StationPackets.Snapshot(world.level.dimension().location(), stations);
        var previous = stationViews.put(player.getUUID(), snapshot);
        if (!snapshot.equals(previous) || now % 200 == 0) PacketDistributor.sendToPlayer(player, snapshot);
    }

    private boolean valid(ServerPlayer player, Session session) {
        if (!player.isAlive() || player.isSpectator() || player.serverLevel() != session.world.level) return false;
        if (session.mobile()) return player.getItemInHand(session.hand) == session.handset
                && session.address.equals(HandsetItem.existingIdentity(session.handset))
                && (player.getAbilities().instabuild || HandsetItem.charge(session.handset) > 0);
        return session.world.machine(session.computer.getBlockPos().asLong()) == session.computer
                && player.distanceToSqr(Vec3.atCenterOf(session.computer.getBlockPos())) < 64;
    }

    private Link link(ServerPlayer player, Session session) {
        if (!session.world.initialized()) return new Link(SignalPackets.View.UPDATING, NO_POSITION, NO_POSITION, 0);
        FiberGraph graph = session.world.graph();
        if (session.mobile()) {
            RadioCoverage radio = session.world.sample(session.radio, player.blockPosition());
            if (radio.route() != NO_POSITION) return new Link(SignalPackets.View.CONNECTED, radio.route(), radio.tower(), radio.strength());
        } else {
            if (!session.computer.powered()) return new Link(SignalPackets.View.NO_POWER, NO_POSITION, NO_POSITION, 0);
            var pos = session.computer.getBlockPos();
            long route = graph.routeAt(pos.asLong());
            if (route != NO_POSITION) return new Link(SignalPackets.View.CONNECTED, route, NO_POSITION, 100);
            if (session.computer.radioInstalled()) {
                RadioCoverage radio = session.world.signalAt(pos);
                if (radio.route() != NO_POSITION) return new Link(SignalPackets.View.CONNECTED, radio.route(), radio.tower(), radio.strength());
            }
        }
        return new Link(SignalPackets.View.OFFLINE, NO_POSITION, NO_POSITION, 0);
    }

    private void sendView(ServerPlayer player, Session session) {
        Link link = link(player, session);
        boolean pending = session.world.refreshWirelessDirectory();
        if (link.route == NO_POSITION) {
            pending |= !session.world.initialized() || session.radio.pending != null;
        }
        session.refreshDirectory = pending ? now + 2 : Integer.MAX_VALUE;
        int battery = session.mobile() ? (player.getAbilities().instabuild ? 100 : HandsetItem.percent(session.handset)) : -1;
        List<SignalPackets.Device> devices = link.route == NO_POSITION ? List.of() : session.world.devices(player, link.route, session.address);
        List<SignalPackets.Message> messages = link.route == NO_POSITION ? List.of() : session.world.messages(link.route);
        SignalPackets.View view = new SignalPackets.View(session.id, link.status, battery, link.signal, link.tower, devices, messages);
        session.directory.publish(view, delta -> PacketDistributor.sendToPlayer(player, delta));
    }

    private void sendFleet(ServerPlayer player, Session session) {
        var packet = FleetPacket.collect(session.id, session.world, player, session.address, link(player, session).route);
        if (!packet.equals(session.lastFleet)) {
            session.lastFleet = packet;
            PacketDistributor.sendToPlayer(player, packet);
        }
    }

    private void sendReadout(ServerPlayer player, Session session) {
        long pos = session.inspect;
        var machine = session.world.machine(pos);
        var part = session.world.index.at(pos);
        var link = link(player, session);
        var state = new net.minecraft.nbt.CompoundTag();
        if (machine != null && machine.powered() && part != null && part.visibleTo(player) && paired(session, part)
                && link.route != NO_POSITION && session.world.routeAt(pos) == link.route) {
            state = MachineReadout.measure(machine);
        }
        if (!state.equals(session.lastReadout)) {
            session.lastReadout = state;
            PacketDistributor.sendToPlayer(player, new MachineReadout(session.id, pos, state));
        }
    }

    void command(ServerPlayer player, SignalPackets.Command packet) {
        Session session = sessions.get(player.getUUID());
        if (session == null || session.id != packet.session()) return;
        if (session.closing) return;
        if (packet.operation() == SignalPackets.Operation.CLOSE) {
            session.stopCamera();
            session.commands.finish();
            session.closing = true;
            if (session.commands.empty()) sessions.remove(player.getUUID());
            return;
        }
        if (!valid(player, session)) {
            notify(player, session, "terminal_closed", true, true);
            close(player.getUUID());
            return;
        }
        session.lastSeen = now;
        if (packet.operation() == SignalPackets.Operation.KEEPALIVE) return;
        if (!session.commands.offer(packet, now)) notify(player, session, "command_busy", false, packet.operation() == SignalPackets.Operation.WATCH);
    }

    private void execute(ServerPlayer player, Session session, SignalPackets.Command packet) {
        if (packet.operation() == SignalPackets.Operation.FLEET) {
            session.fleet = packet.value() != 0;
            session.lastFleet = null;
            if (session.fleet) sendFleet(player, session);
            return;
        }
        if (packet.operation() == SignalPackets.Operation.INSPECT && packet.target() == NO_POSITION) {
            session.inspect = NO_POSITION;
            session.lastReadout = null;
            return;
        }
        if (packet.operation() == SignalPackets.Operation.STOP_WATCH) {
            session.stopCamera();
            return;
        }
        Link link = link(player, session);
        if (link.route == NO_POSITION) {
            notify(player, session, "no_link", false, packet.operation() == SignalPackets.Operation.WATCH);
            return;
        }
        if (packet.operation() == SignalPackets.Operation.ROBOT) {
            notify(player, session, FleetPacket.apply(session.world, player, session.address, link.route, packet), false, false);
            if (session.fleet) sendFleet(player, session);
            return;
        }
        if (packet.operation() == SignalPackets.Operation.MESSAGE) {
            transmit(player, session, link.route, text(packet.text(), false));
            return;
        }

        long pos = packet.target();
        NetworkIndex.Part part = session.world.index.at(pos);
        boolean watch = packet.operation() == SignalPackets.Operation.WATCH;
        if (part == null || !part.kind().remote() || session.world.routeAt(pos) != link.route || !part.visibleTo(player)) {
            notify(player, session, "denied", false, watch);
            return;
        }
        if (packet.operation() == SignalPackets.Operation.PAIR) {
            if (part.identity() != null) {
                MailStore.of(server).pair(session.address, binding(session.world, part), packet.value() != 0);
                sendView(player, session);
            }
            return;
        }
        if (requiresPair(part.kind()) && !paired(session, part)) {
            notify(player, session, "pair_required", false, watch);
            return;
        }
        if (watch && part.video()) {
            watch(player, session, pos);
            return;
        }
        if (watch) { notify(player, session, "camera_missing", false, true); return; }
        MachineEntity target = session.world.machine(pos);
        if (target == null || !target.powered()) {
            notify(player, session, "device_offline", false, false);
            return;
        }
        switch (packet.operation()) {
            case INSPECT -> {
                session.inspect = pos;
                session.lastReadout = null;
                sendReadout(player, session);
            }
            case AUTOMATE -> {
                if (target.automation() != null) {
                    if (!target.automation().configure(player, session.address, packet.value(), packet.text())) notify(player, session, "io_invalid", false, false);
                    else if (target.kind() == DeviceKind.LOGIC_UNIT) notify(player, session, "io_saved", false, false);
                    if (session.inspect == pos) sendReadout(player, session);
                    sendView(player, session);
                }
            }
            case KILN_SWITCH, KILN_MODE, KILN_LIMIT, KILN_QUOTA, KILN_FILTER -> {
                if (target.furnace() != null) {
                    int op = packet.operation().ordinal() - SignalPackets.Operation.KILN_SWITCH.ordinal();
                    if (!target.furnace().configure(op, packet.value(), packet.text())) notify(player, session, "kiln_bad_filter", false, false);
                    if (session.inspect == pos) sendReadout(player, session);
                    sendView(player, session);
                }
            }
            case AIM_YAW, AIM_PITCH -> {
                if (target.kind().motorized() && !target.rig().automatic()) {
                    CameraRig rig = target.rig();
                    if (packet.operation() == SignalPackets.Operation.AIM_YAW) rig.aim(rig.yaw() + net.minecraft.util.Mth.clamp(packet.value(), -45, 45), rig.pitch());
                    else rig.aim(rig.yaw(), rig.pitch() + net.minecraft.util.Mth.clamp(packet.value(), -20, 20));
                    target.syncPanel();
                    sendView(player, session);
                }
            }
            case AUX_LIGHT -> {
                if (target.cameraAvailable()) {
                    target.rig().light(packet.value() != 0);
                    target.syncPanel();
                    sendView(player, session);
                }
            }
            case TURRET_MODE -> {
                if (target.kind().turret()) {
                    target.rig().automatic(packet.value() != 0);
                    target.syncPanel();
                    sendView(player, session);
                }
            }
            case TURRET_POWER -> {
                if (target.kind().turret()) {
                    int step = Integer.signum(packet.value()) * CameraRig.POWER_STEP;
                    target.rig().launchPower(target.rig().launchPower() + step);
                    target.syncPanel();
                    sendView(player, session);
                }
            }
            case TURRET_TARGETS -> {
                if (target.kind().turret()) {
                    var targets = TurretTargets.parse(packet.text());
                    if (targets == null) notify(player, session, "turret_targets_invalid", false, false);
                    else {
                        target.rig().targets(targets);
                        target.syncPanel();
                        sendView(player, session);
                        notify(player, session, "turret_targets_saved", false, false);
                    }
                }
            }
            case SPEAKER_CONTROL -> {
                if (target.kind().speaker()) {
                    String result = target.speaker().control(session.world.level, target.getBlockPos(), packet.value());
                    notify(player, session, result, false, false);
                    sendView(player, session);
                }
            }
            case TURRET_FIRE -> {
                if (target.kind().turret() && !target.rig().automatic() && !TurretControl.fire(session.world.level, target)) {
                    notify(player, session, "turret_unavailable", false, false);
                }
            }
            case REDSTONE -> {
                if (part.kind().controller()) {
                    target.setOutput(packet.value());
                    sendView(player, session);
                }
            }
            case DISPLAY_TEXT -> {
                if (part.kind().display()) {
                    DisplayWall.text(target, text(packet.text(), true));
                    notify(player, session, "display_sent", false, false);
                }
            }
            case DISPLAY_CLEAR -> {
                if (part.kind().display()) DisplayWall.clear(target);
            }
            case DISPLAY_POWER -> {
                if (part.kind().display()) DisplayWall.enable(target, packet.value() != 0);
            }
            case PRINT_NOTE, PRINT_BOOK -> {
                if (part.kind().printer()) {
                    String text = text(packet.text(), true);
                    String status = text.isBlank() ? "empty_text" : target.queuePrint(player, text, packet.operation() == SignalPackets.Operation.PRINT_BOOK);
                    notify(player, session, status, false, false);
                    sendView(player, session);
                }
            }
            default -> { }
        }
    }

    private void transmit(ServerPlayer player, Session session, long route, String text) {
        if (text.isBlank()) return;
        if (now - lastMessage.getOrDefault(player.getUUID(), -100) < 20) {
            notify(player, session, "message_wait", false, false);
            return;
        }
        lastMessage.put(player.getUUID(), now);
        SignalPackets.Message message = new SignalPackets.Message(player.getGameProfile().getName(), text);
        session.world.message(route, message, now);
        for (ServerPlayer recipient : session.world.level.players()) {
            Session listening = sessions.get(recipient.getUUID());
            if (listening != null && valid(recipient, listening) && link(recipient, listening).route == route) {
                sendView(recipient, listening);
            } else if (hasListeningHandset(recipient)) {
                var listener = listeners.computeIfAbsent(recipient.getUUID(), id -> new Listener(session.world,now));
                if (listener.world == session.world) listener.queue.add(new Incoming(route,message));
            }
        }
    }

    private record Incoming(long route, SignalPackets.Message message) { }
    private record Listener(WorldNetwork world, int created, WorldNetwork.RadioQuery radio, List<Incoming> queue) {
        Listener(WorldNetwork world, int now) { this(world, now, new WorldNetwork.RadioQuery(), new java.util.ArrayList<>()); }
    }

    private boolean deliver(UUID id, Listener listener) {
        var player = server.getPlayerList().getPlayer(id);
        if (player == null || player.serverLevel() != listener.world.level || !hasListeningHandset(player) || now-listener.created > 20) return true;
        var coverage = listener.world.sample(listener.radio, player.blockPosition());
        if (listener.radio.pending != null && coverage.route() == NO_POSITION) return false;
        for (var entry : listener.queue) if (coverage.route() == entry.route)
            player.sendSystemMessage(Component.translatable("signalworks.incoming",entry.message.author(),entry.message.text()));
        return true;
    }

    private static boolean hasListeningHandset(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator()) return false;
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (stack.is(Signalworks.HANDSET.get()) && (player.getAbilities().instabuild || HandsetItem.charge(stack) > 0)) return true;
        }
        return false;
    }

    private void watch(ServerPlayer player, Session session, long pos) {
        if (session.camera == pos) return;
        session.stopCamera();
        MachineEntity camera = session.world.machine(pos);
        if (camera != null && !camera.powered()) {
            notify(player, session, "device_offline", false, true);
            return;
        }
        if (!session.world.retainCamera(pos)) {
            notify(player, session, "camera_limit", false, true);
            return;
        }
        session.camera = pos;
        session.cameraDeadline = now + CAMERA_WARMUP;
    }

    private void tickCamera(ServerPlayer player, Session session) {
        Link link = link(player, session);
        NetworkIndex.Part part = session.world.index.at(session.camera);
        if (link.route == NO_POSITION || session.world.routeAt(session.camera) != link.route
                || part == null || !part.video() || !part.visibleTo(player) || !paired(session, part)) {
            session.stopCamera();
            notify(player, session, "camera_lost", false, true);
            return;
        }
        MachineEntity camera = session.world.machine(session.camera);
        if (camera != null && camera.powered()) {
            session.cameraDeadline = now + 40;

            var world = session.world;
            long from = link.tower != NO_POSITION ? link.tower : session.computer.getBlockPos().asLong();
            long to = session.camera;
            int signal = link.signal;
            if (world.graph().routeAt(to) == NO_POSITION) {
                var radio = world.signalAt(camera.getBlockPos());
                to = radio.tower();
                signal = Math.min(signal, radio.strength());
            }
            int strength = world.traffic.video(world.graph(), session.id, from, to, now, signal, world::capacity);
            NativeCameraFeed video = session.world.video(session.camera);
            video.sendWiring(player, world, session.id, session.camera, strength, session.viewer);
            video.sendChunks(player, session.id, session.camera, strength, session.sentChunks);
            if (now >= session.nextFrame) {
                PacketDistributor.sendToPlayer(player, video.scene(session.world.level, camera, session.id, strength, session.viewer));
                session.nextFrame = now + NativeCameraFeed.interval(strength);
            }
        } else if (now >= session.cameraDeadline) {
            session.stopCamera();
            notify(player, session, "camera_lost", false, true);
        }
    }

    private RobotEntity robot(ServerPlayer player, Session session, UUID id) {
        var bot = session.world.robots.get(id);
        if (bot == null || !bot.isAlive() || !bot.mayUse(player) || !bot.linked()
                || bot.route() != link(player, session).route || !MailStore.of(server).paired(session.address, FleetPacket.key(id))) return null;
        return bot;
    }

    private void sendScript(ServerPlayer player, Session session, boolean includeSource) {
        var bot = robot(player, session, session.scripting);
        if (bot == null) {
            session.scripting = null;
            notify(player, session, "bot_unreachable", false, false);
            return;
        }
        var runtime = bot.program;
        var packet = new ScriptPackets.Status(session.id, bot.getUUID(), runtime.running(), runtime.paused(), runtime.line(),
                runtime.log(), session.compileError.isEmpty() ? runtime.failure() : session.compileError,
                includeSource ? runtime.source() : null);
        if (!packet.equals(session.lastProgram)) {
            PacketDistributor.sendToPlayer(player, packet);
            session.lastProgram = packet;
        }
    }

    void script(ServerPlayer player, ScriptPackets.Request request) {
        var session = sessions.get(player.getUUID());
        if (session == null || session.id != request.session() || !valid(player, session)) return;
        session.lastSeen = now;
        if (request.verb() == ScriptPackets.Verb.CLOSE) {
            session.scripting = null;
            return;
        }
        var bot = robot(player, session, request.robot());
        if (bot == null) { notify(player, session, "bot_unreachable", false, false); return; }
        session.scripting = bot.getUUID();
        session.compileError = "";
        switch (request.verb()) {
            case OPEN -> session.lastProgram = null;
            case SAVE, RUN -> {
                if (now - session.lastScript < 4) { notify(player, session, "command_busy", false, false); return; }
                session.lastScript = now;
                boolean run = request.verb() == ScriptPackets.Verb.RUN;
                session.compileError = bot.program.launch(request.source(), session.address, run);
                if (session.compileError.isEmpty()) bot.claim(player);
                notify(player, session, !session.compileError.isEmpty() ? "py_problem" : run ? "py_started" : "py_saved", false, false);
            }
            case PAUSE, RESUME -> bot.program.pause(request.verb() == ScriptPackets.Verb.PAUSE);
            case STOP -> bot.job.stop("idle");
            default -> { }
        }
        sendScript(player, session, request.verb() == ScriptPackets.Verb.OPEN);
    }

    void archive(ServerPlayer player, ArchivePacket request) {
        var session = sessions.get(player.getUUID());
        if (session == null || session.id != request.session() || !valid(player, session)) return;
        session.lastSeen = now;
        var machine = session.world.machine(request.position());
        var part = session.world.index.at(request.position());
        long route = link(player, session).route;
        if (machine == null || machine.rack() == null || !machine.powered() || part == null || !part.visibleTo(player)
                || route == NO_POSITION || session.world.routeAt(request.position()) != route || !paired(session, part)) {
            notify(player, session, "denied", false, false);
            return;
        }
        if (request.action() != ArchivePacket.Action.SELECT) {
            if (now - session.lastFetch < 4) { notify(player, session, "command_busy", false, false); return; }
            session.lastFetch = now;
        }
        String result = machine.rack().access(player, session.address, request);
        if (!result.isBlank()) notify(player, session, result, false, false);
        if (result.equals("rack_mail")) sendInbox(player, session, true);
        if (session.inspect == request.position()) sendReadout(player, session);
    }

    void mail(ServerPlayer player, MailPackets.Request request) {
        Session session = sessions.get(player.getUUID());
        if (session == null || session.id != request.session() || !valid(player, session)) return;
        session.lastSeen = now;
        MailStore store = MailStore.of(server);
        if (request.action() == MailPackets.Action.SYNC) {
            sendInbox(player, session, true);
            return;
        }
        if (request.action() == MailPackets.Action.FETCH) {
            if (now - session.lastFetch < 4) return;
            session.lastFetch = now;
            var media = store.media(session.id, session.address, request.id());
            if (media != null) PacketDistributor.sendToPlayer(player, media);
            return;
        }
        if (link(player, session).route == NO_POSITION) {
            notify(player, session, "no_link", false, false);
            return;
        }
        if (now - session.lastMail < 16) {
            notify(player, session, "message_wait", false, false);
            return;
        }
        session.lastMail = now;
        if (request.action() == MailPackets.Action.CREATE_GROUP) {
            String[] input = request.text().split("\\n", 2);
            String name = text(input[0], false);
            java.util.Set<UUID> recipients = new java.util.HashSet<>();
            if (input.length > 1) for (String token : input[1].split("[,;\\s]+")) {
                try { recipients.add(UUID.fromString(token)); } catch (IllegalArgumentException ignored) { }
            }
            boolean created = !name.isBlank() && store.createGroup(session.address, name, recipients) != null;
            notify(player, session, created ? "mail_group_created" : "mail_bad_address", false, false);
            sendInbox(player, session, true);
            return;
        }
        if (request.action() == MailPackets.Action.SPEAKER_VOICE) {
            long pos = request.id();
            NetworkIndex.Part part = session.world.index.at(pos);
            MachineEntity speaker = session.world.machine(pos);
            if (part == null || !part.kind().speaker() || speaker == null || !speaker.powered() || !part.visibleTo(player)
                    || session.world.routeAt(pos) != link(player, session).route || !paired(session, part)) {
                notify(player, session, "denied", false, false);
            } else if (request.kind() == MailPackets.Kind.VOICE && SpeakerState.validVoice(request.bytes())) {
                speaker.speaker().recording(request.bytes());
                speaker.setChanged();
                notify(player, session, speaker.speaker().control(session.world.level, speaker.getBlockPos(), SpeakerState.VOICE), false, false);
                sendView(player, session);
            } else {
                notify(player, session, "mail_bad_media", false, false);
            }
            return;
        }
        if (request.action() == MailPackets.Action.CAST_IMAGE) {
            long pos = request.id();
            NetworkIndex.Part part = session.world.index.at(pos);
            MachineEntity display = session.world.machine(pos);
            if (part == null || !part.kind().display() || display == null || !display.powered() || !part.visibleTo(player)
                    || session.world.routeAt(pos) != link(player, session).route || !paired(session, part)) {
                notify(player, session, "denied", false, false);
            } else if (MediaValidation.jpeg(request.bytes())) {
                DisplayWall.image(display, request.bytes());
                notify(player, session, "display_sent", false, false);
            } else {
                notify(player, session, "mail_bad_media", false, false);
            }
            return;
        }

        String body = text(request.text(), true);
        byte[] bytes = new byte[0];
        switch (request.kind()) {
            case TEXT -> { if (body.isBlank()) return; }
            case IMAGE -> { if (MediaValidation.jpeg(request.bytes())) bytes = request.bytes(); }
            case VOICE -> { if (request.bytes().length >= 400 && request.bytes().length <= MailPackets.MAX_MEDIA) bytes = request.bytes(); }
            case LOCATION -> body = player.serverLevel().dimension().location() + "  " + player.blockPosition().toShortString();
        }
        if ((request.kind() == MailPackets.Kind.IMAGE || request.kind() == MailPackets.Kind.VOICE) && bytes.length == 0) {
            notify(player, session, "mail_bad_media", false, false);
            return;
        }
        boolean delivered = store.send(session.address, request.target(), request.kind(), body, bytes);
        notify(player, session, delivered ? "mail_sent" : "mail_bad_address", false, false);
        if (delivered) {
            for (var entry : sessions.entrySet()) {
                ServerPlayer target = server.getPlayerList().getPlayer(entry.getKey());
                if (target != null) sendInbox(target, entry.getValue(), false);
            }
        }
    }

    private void sendInbox(ServerPlayer player, Session session, boolean full) {
        MailStore store = MailStore.of(server);
        if (!full && (!session.mailOpen || session.mailRevision == store.revision())) return;
        session.mailOpen = true;
        session.mailRevision = store.revision();
        var inbox = store.inbox(session.id, session.address);
        if (!inbox.equals(session.lastInbox)) {
            session.lastInbox = inbox;
            PacketDistributor.sendToPlayer(player, inbox);
        }
    }

    static boolean requiresPair(DeviceKind kind) { return kind.remote() && !kind.printer(); }

    static String binding(WorldNetwork world, NetworkIndex.Part part) {
        return world.level.dimension().location() + "/" + part.identity();
    }

    private boolean paired(Session session, NetworkIndex.Part part) {
        return part.identity() != null && MailStore.of(server).paired(session.address, binding(session.world, part));
    }

    private static void notify(ServerPlayer player, Session session, String key, boolean close, boolean stopCamera) {
        PacketDistributor.sendToPlayer(player, new SignalPackets.Notice(session.id, key, close, stopCamera));
    }

    private static String text(String raw, boolean paragraphs) {
        StringBuilder clean = new StringBuilder(raw.length());
        raw.codePoints().filter(cp -> cp != 167 && (!Character.isISOControl(cp) || cp == '\n'))
                .forEach(cp -> clean.appendCodePoint(cp == '\n' && !paragraphs ? ' ' : cp));
        return MachineEntity.limit(clean.toString().strip(), SignalPackets.MAX_TEXT);
    }

    private record Link(int status, long route, long tower, int signal) { }
    private record Inspector(WorldNetwork world, long revision, long power, long chunk) { }
    private record WireView(WorldNetwork world, long revision, long chunk) { }

    private static final class Session {
        final long id;
        final WorldNetwork world;
        final MachineEntity computer;
        final InteractionHand hand;
        final ItemStack handset;
        final UUID address;
        final WorldNetwork.RadioQuery radio = new WorldNetwork.RadioQuery();
        int lastSeen;
        int lastDrain;
        int refreshDirectory = Integer.MAX_VALUE;
        final ControlQueue commands = new ControlQueue();
        boolean closing;
        long inspect = NO_POSITION;
        net.minecraft.nbt.CompoundTag lastReadout;
        long camera = NO_POSITION;
        int cameraDeadline;
        int nextFrame;
        NativeCameraFeed.Viewer viewer = new NativeCameraFeed.Viewer();
        final Map<Long, Long> sentChunks = new HashMap<>();
        final DirectoryDelta.Sender directory = new DirectoryDelta.Sender();
        MailPackets.Inbox lastInbox;
        boolean mailOpen;
        boolean fleet;
        FleetPacket lastFleet;
        UUID scripting;
        int lastScript = -20;
        String compileError = "";
        ScriptPackets.Status lastProgram;
        long mailRevision = -1;
        int lastMail = -50;
        int lastFetch = -50;

        Session(long id, WorldNetwork world, int now, MachineEntity computer, InteractionHand hand, ItemStack handset, UUID address) {
            this.id = id;
            this.world = world;
            this.computer = computer;
            this.hand = hand;
            this.handset = handset;
            this.address = address;
            lastSeen = now;
            lastDrain = now;
        }

        boolean mobile() { return handset != null; }

        void stopCamera() {
            if (camera == NO_POSITION) return;
            world.traffic.close(id);
            world.releaseCamera(camera);
            camera = NO_POSITION;
            nextFrame = 0;
            sentChunks.clear();
            viewer = new NativeCameraFeed.Viewer();
        }
    }
}
