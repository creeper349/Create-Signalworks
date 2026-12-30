package com.mcdev.signalworks;

import com.mcdev.signalworks.mixin.MonitorEntityData;
import com.mojang.datafixers.util.Pair;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.network.PacketDistributor;

final class NativeCameraFeed {
    private final List<ChunkPos> area;
    private final int radius;
    private final ChunkPos center;
    private final Map<Long, Terrain> chunks = new HashMap<>();
    private MonitorWiring.Snapshot wiring;
    private long nextWiring;
    private final ActorSamples samples;
    private final Map<Map<Integer,State>, Changes> deltas = new IdentityHashMap<>();
    private final Map<Map<Integer,State>, Changes> keyframes = new IdentityHashMap<>();
    private long actorTick = Long.MIN_VALUE;
    private Map<Integer, State> actors = Map.of();

    NativeCameraFeed(ChunkPos center) { this(center, 2, new ActorSamples()); }

    NativeCameraFeed(ChunkPos center, int radius, ActorSamples samples) {
        this.samples = samples;
        this.radius = radius;
        this.center = center;
        area = ChunkPos.rangeClosed(center, radius).toList().stream()
                .sorted(Comparator.comparingInt(center::getChessboardDistance))
                .toList();
    }

    List<ChunkPos> area() { return area; }

    static int interval(int signal) {
        if (signal >= 65) return 1;
        if (signal >= 35) return 2;
        if (signal >= 15) return 4;
        return signal >= 8 ? 6 : 10;
    }

    static int fps(int signal) {
        return signal >= 99 ? 60 : signal >= 80 ? 30 : signal >= 65 ? 20 : 20 / interval(signal);
    }

    static int delay(int signal) { return (100 - signal + 9) / 10; }

    void dirty(BlockPos pos) {
        Terrain terrain = chunks.get(ChunkPos.asLong(pos));
        if (terrain != null && terrain.blocks.size() <= 256) terrain.blocks.add(pos.immutable());
    }

    void light(LightLayer layer, SectionPos pos, int minSection) {
        Terrain terrain = chunks.get(ChunkPos.asLong(pos.x(), pos.z()));
        if (terrain != null && pos.y() >= minSection) {
            (layer == LightLayer.SKY ? terrain.sky : terrain.block).set(pos.y() - minSection);
        }
    }

    void sendWiring(ServerPlayer player, WorldNetwork world, long session, long camera, int strength, Viewer viewer) {
        long time = world.level.getGameTime();
        if (wiring == null || time >= nextWiring) {
            var snapshot = MonitorWiring.Snapshot.collect(world, BlockPos.of(camera), area);
            if (!snapshot.equals(wiring)) wiring = snapshot;
            nextWiring = time + 20;
        }
        if (wiring != viewer.wiring) {
            PacketDistributor.sendToPlayer(player, new MonitorWiring(session, camera, delay(strength), wiring));
            viewer.wiring = wiring;
        }
    }

    void sendChunks(ServerPlayer viewer, long session, long camera, int strength, Map<Long, Long> sent) {
        ServerLevel level = viewer.serverLevel();
        long time = level.getGameTime();
        int budget = strength >= 65 ? 5 : strength >= 20 ? 3 : 1;
        for (ChunkPos pos : area) {
            long key = pos.toLong();
            Terrain terrain = chunks.get(key);
            if (terrain == null) {
                if (budget <= 0 || level.getChunkSource().getChunkNow(pos.x, pos.z) == null) continue;
                terrain = new Terrain();
                chunks.put(key, terrain);
            }
            if (terrain.changed() && time - terrain.lastFlush >= 2) terrain.flush(level, pos, time);
            long previous = sent.getOrDefault(key, -1L);
            if (previous == terrain.version) continue;
            if (previous >= 0 && previous == terrain.version - 1 && terrain.changes != null) {
                PacketDistributor.sendToPlayer(viewer, new MonitorPackets.Patch(session, camera, delay(strength), key,
                        terrain.version, terrain.changes, terrain.light));
            } else {
                if (budget <= 0) continue;
                if (terrain.baseline == null) {
                    var chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
                    if (chunk == null) continue;
                    terrain.baseline = new ClientboundLevelChunkWithLightPacket(chunk, level.getChunkSource().getLightEngine(), null, null);
                }
                PacketDistributor.sendToPlayer(viewer, new MonitorPackets.Chunk(session, camera, delay(strength), terrain.version, terrain.baseline));
                budget--;
            }
            sent.put(key, terrain.version);
        }
    }

    MonitorPackets.Scene scene(ServerLevel level, MachineEntity machine, long session, int strength) {
        return scene(level, machine, session, strength, new Viewer());
    }

    MonitorPackets.Scene scene(ServerLevel level, MachineEntity machine, long session, int strength, Viewer viewer) {
        long time = level.getGameTime();
        if (actorTick != time) {
            actors = captureActors(level);
            actorTick = time;
            deltas.clear();
            keyframes.clear();
        }
        boolean refresh = time - viewer.lastKeyframe >= 200;
        var frames = refresh ? keyframes : deltas;
        var changes = frames.computeIfAbsent(viewer.previous, last -> compare(last, refresh));
        viewer.previous = actors;
        if (refresh) viewer.lastKeyframe = time;
        CameraRig rig = machine.rig();
        return new MonitorPackets.Scene(session, machine.getBlockPos().asLong(), radius, delay(strength), interval(strength), strength,
                time, level.getDayTime(), BiomeManager.obfuscateSeed(level.getSeed()), level.getRainLevel(1), level.getThunderLevel(1),
                level.getChunkSource().getGenerator() instanceof net.minecraft.world.level.levelgen.FlatLevelSource,
                rig.eye(machine.getBlockPos(), machine.kind(), machine.baseYaw()), machine.baseYaw() + rig.yaw(), rig.pitch(),
                rigFlags(machine), rig.launchPower(), changes.updates, changes.removed);
    }

    private record Changes(List<MonitorPackets.Actor> updates, int[] removed) { }

    private Changes compare(Map<Integer, State> previous, boolean refresh) {
        List<MonitorPackets.Actor> updates = new ArrayList<>();
        actors.forEach((id, state) -> {
            var old = refresh ? null : previous.get(id);
            if (state == old) return;
            var delta = state.delta(old == null || !state.uuid.equals(old.uuid) ? null : old);
            if (delta != null) updates.add(delta);
        });
        int[] removed = previous.keySet().stream().filter(id -> !actors.containsKey(id)).mapToInt(Integer::intValue).toArray();
        return new Changes(updates, removed);
    }

    static int rigFlags(MachineEntity machine) {
        CameraRig rig = machine.rig();
        return (rig.light() ? CameraRig.LIGHT : 0) | (machine.kind().motorized() ? CameraRig.MOTORIZED : 0)
                | (machine.kind().turret() ? CameraRig.TURRET : 0) | (rig.automatic() ? CameraRig.AUTOMATIC : 0)
                | (machine.cameraAvailable() ? CameraRig.VIDEO : 0) | (machine.radioInstalled() ? CameraRig.RADIO : 0);
    }

    private Map<Integer, State> captureActors(ServerLevel level) {
        var box = new AABB(center.getMinBlockX(), level.getMinBuildHeight(), center.getMinBlockZ(),
                center.getMaxBlockX() + 1, level.getMaxBuildHeight(), center.getMaxBlockZ() + 1).inflate(radius * 16, 0, radius * 16);
        Map<Integer, State> next = new HashMap<>(Math.max(16, actors.size()*2));
        samples.begin(level.getGameTime());
        for (var entity : level.getEntities((Entity) null, box, e -> !e.isSpectator() && !e.isRemoved() && !(e instanceof net.neoforged.neoforge.entity.PartEntity<?>))) {
            var state = samples.frame.computeIfAbsent(entity.getId(), id -> capture(level, entity, actors.get(id)));
            next.put(entity.getId(), state);
        }
        return next;
    }

    static final class ActorSamples {
        private long tick = Long.MIN_VALUE;
        final Map<Integer, State> frame = new HashMap<>();

        void begin(long now) {
            if (tick != now) { tick = now; frame.clear(); }
        }
        void clear() { frame.clear(); }
    }

    private static final EquipmentSlot[] SLOTS = EquipmentSlot.values();

    private static State capture(ServerLevel level, Entity entity, State previous) {
        if (previous != null && !previous.uuid.equals(entity.getUUID())) previous = null;
        var spawn = previous == null ? spawn(level, entity) : previous.spawn;
        var motion = new MonitorPackets.Motion(entity.position(), entity.getDeltaMovement(), entity.getYRot(), entity.getXRot(),
                entity.getYHeadRot(), entity.onGround(), entity.isPassenger() ? entity.getVehicle().getId() : -1);
        var data = ((MonitorEntityData)entity.getEntityData()).signalworks$items();
        List<SynchedEntityData.DataValue<?>> values = previous != null ? previous.values : new ArrayList<>(data.length);
        for (int i=0; i<data.length; i++) {
            if (previous == null) values.add(data[i].value());
            else if (!State.sameValue(data[i].getValue(), previous.values.get(i).value())) {
                if (values == previous.values) values = new ArrayList<>(values);
                values.set(i, data[i].value());
            }
        }
        List<Pair<EquipmentSlot, ItemStack>> slots = previous != null ? previous.equipment : List.of();
        if (entity instanceof LivingEntity living) {
            if (previous == null) slots = new ArrayList<>(SLOTS.length);
            for (int i=0; i<SLOTS.length; i++) {
                var item = living.getItemBySlot(SLOTS[i]);
                if (previous == null) slots.add(Pair.of(SLOTS[i],item.copy()));
                else if (!ItemStack.matches(item, slots.get(i).getSecond())) {
                    if (slots == previous.equipment) slots = new ArrayList<>(slots);
                    slots.set(i, Pair.of(SLOTS[i], item.copy()));
                }
            }
        }
        if (previous != null && values == previous.values && slots == previous.equipment && motion.equals(previous.motion)) return previous;
        String name = entity instanceof Player player ? player.getGameProfile().getName() : "";
        byte[] extra = previous == null ? null : previous.extra;
        if (previous == null && entity instanceof net.neoforged.neoforge.entity.IEntityWithComplexSpawn custom) {
            extra = net.neoforged.neoforge.common.util.FriendlyByteBufUtil.writeCustomData(custom::writeSpawnData, entity.registryAccess());
        }
        return new State(entity.getUUID(), name, spawn, extra, motion, values, slots);
    }

    private static ClientboundAddEntityPacket spawn(ServerLevel level, Entity entity) {
        var tracker = new ServerEntity(level, entity, 1, true, ignored -> {});
        if (entity.getAddEntityPacket(tracker) instanceof ClientboundAddEntityPacket packet) return packet;
        return new ClientboundAddEntityPacket(entity, tracker);
    }

    static final class Viewer {
        private Map<Integer, State> previous = Map.of();
        private long lastKeyframe = -200;
        private MonitorWiring.Snapshot wiring;
    }

    private record State(UUID uuid, String name, ClientboundAddEntityPacket spawn, byte[] extra, MonitorPackets.Motion motion,
                         List<SynchedEntityData.DataValue<?>> values, List<Pair<EquipmentSlot, ItemStack>> equipment) {
        MonitorPackets.Actor delta(State previous) {
            List<SynchedEntityData.DataValue<?>> changed = new ArrayList<>();
            for (var value : values) {
                if (previous == null || !sameValue(value.value(), previous.values.get(value.id()).value())) changed.add(value);
            }
            List<Pair<EquipmentSlot, ItemStack>> slots = new ArrayList<>();
            for (int i = 0; i < equipment.size(); i++) {
                var slot = equipment.get(i);
                if (previous == null || !ItemStack.matches(slot.getSecond(), previous.equipment.get(i).getSecond())) slots.add(slot);
            }
            var move = previous == null || !motion.equals(previous.motion) ? motion : null;
            if (move == null && changed.isEmpty() && slots.isEmpty()) return null;
            int id = spawn.getId();
            return new MonitorPackets.Actor(id, name, previous == null ? spawn : null, previous == null ? extra : null, move,
                    changed.isEmpty() ? null : new ClientboundSetEntityDataPacket(id, changed),
                    slots.isEmpty() ? null : new ClientboundSetEquipmentPacket(id, slots));
        }

        private static boolean sameValue(Object a, Object b) {
            return a instanceof ItemStack first && b instanceof ItemStack second ? ItemStack.matches(first, second) : java.util.Objects.equals(a, b);
        }
    }

    private static final class Terrain {
        long version, lastFlush;
        ClientboundLevelChunkWithLightPacket baseline;
        final Set<BlockPos> blocks = new HashSet<>();
        final BitSet sky = new BitSet(), block = new BitSet();
        List<MonitorPackets.Change> changes;
        ClientboundLightUpdatePacket light;

        boolean changed() { return !blocks.isEmpty() || !sky.isEmpty() || !block.isEmpty(); }

        void flush(ServerLevel level, ChunkPos pos, long time) {
            version++;
            lastFlush = time;
            baseline = null;
            changes = blocks.size() > 256 ? null : blocks.stream().map(p -> {
                var be = level.getBlockEntity(p);
                var packet = be == null ? null : be.getUpdatePacket();
                return new MonitorPackets.Change(p, level.getBlockState(p), packet instanceof ClientboundBlockEntityDataPacket data ? data : null);
            }).toList();
            light = sky.isEmpty() && block.isEmpty() ? null : new ClientboundLightUpdatePacket(pos, level.getChunkSource().getLightEngine(), sky, block);
            blocks.clear();
            sky.clear();
            block.clear();
        }
    }
}
