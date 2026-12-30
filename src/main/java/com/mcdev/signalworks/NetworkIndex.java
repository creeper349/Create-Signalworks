package com.mcdev.signalworks;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

final class NetworkIndex extends SavedData {
    private static final Factory<NetworkIndex> FACTORY = new Factory<>(NetworkIndex::new, NetworkIndex::load);
    private final Map<Long, Part> parts = new HashMap<>();
    private final Set<Long> towers = new HashSet<>();
    private final Set<Long> wireless = new HashSet<>();
    final HiddenPower hidden = new HiddenPower(this);
    private final Set<FiberLink> links = new java.util.LinkedHashSet<>();

    final Set<FiberLink> concealed = new java.util.LinkedHashSet<>();
    private final Map<Long, Set<FiberLink>> incident = new HashMap<>();
    private final Map<Long, Set<FiberLink>> sectors = new HashMap<>();
    private final Set<Long> dirty = new HashSet<>();

    static NetworkIndex of(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, "signalworks_network");
    }

    static NetworkIndex load(CompoundTag tag, HolderLookup.Provider registries) {
        NetworkIndex index = new NetworkIndex();
        for (Tag entry : tag.getList("Parts", Tag.TAG_COMPOUND)) {
            CompoundTag saved = (CompoundTag) entry;
            DeviceKind kind = DeviceKind.byId(saved.getString("Kind"));
            if (kind != null) {
                long pos = saved.getLong("Pos");
                index.parts.put(pos, new Part(kind, saved.hasUUID("Owner") ? saved.getUUID("Owner") : null,
                        saved.getString("Label"), saved.getBoolean("Shared"), saved.hasUUID("Identity") ? saved.getUUID("Identity") : null,
                        saved.contains("Radio") ? saved.getBoolean("Radio") : kind.wireless(), kind.camera() || saved.getBoolean("Video"), kind == DeviceKind.FIBER_JACK && !saved.contains("Sockets") ? 255 : saved.getInt("Sockets")));
                index.dirty.add(pos);
                if (kind.infrastructure()) index.towers.add(pos);
                if (index.parts.get(pos).radio()) index.wireless.add(pos);
            }
        }
        for (Tag entry : tag.getList("Fibers", Tag.TAG_COMPOUND)) index.indexLink(FiberLink.load((CompoundTag) entry));
        index.hidden.load(tag);
        return index;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        parts.forEach((pos, part) -> {
            CompoundTag saved = new CompoundTag();
            saved.putLong("Pos", pos);
            saved.putString("Kind", part.kind.id);
            if (part.owner != null) saved.putUUID("Owner", part.owner);
            if (!part.label.isEmpty()) saved.putString("Label", part.label);
            if (part.shared) saved.putBoolean("Shared", true);
            saved.putBoolean("Radio", part.radio);
            saved.putBoolean("Video", part.video);
            if (part.kind == DeviceKind.FIBER_JACK) saved.putInt("Sockets", part.sockets);
            if (part.identity != null) saved.putUUID("Identity", part.identity);
            list.add(saved);
        });
        tag.put("Parts", list);
        ListTag fibers = new ListTag();
        links.forEach(link -> fibers.add(link.save()));
        tag.put("Fibers", fibers);
        hidden.save(tag);
        return tag;
    }

    boolean put(BlockPos pos, Part part) {
        long key = pos.asLong();
        Part previous = parts.put(key, part);
        if (part.kind.infrastructure()) towers.add(key);
        else towers.remove(key);
        if (part.radio()) wireless.add(key);
        else wireless.remove(key);
        if (!part.equals(previous)) setDirty();
        boolean changed = previous == null || previous.kind != part.kind || previous.sockets != part.sockets;
        if (changed) touch(key);
        return changed;
    }

    boolean remove(BlockPos pos) {
        if (parts.remove(pos.asLong()) == null) return false;
        towers.remove(pos.asLong());
        wireless.remove(pos.asLong());
        touch(pos.asLong());
        for (var link : Set.copyOf(atPosition(pos.asLong()))) dropLink(link);
        setDirty();
        return true;
    }

    Part at(long pos) { return parts.get(pos); }

    Set<Long> towerPositions() { return towers; }
    Set<Long> wirelessPositions() { return wireless; }
    Set<FiberLink> links() { return links; }

    Set<FiberLink> atPosition(long pos) { return incident.getOrDefault(pos, Set.of()); }

    void touch(long position) { dirty.add(position); }

    java.util.List<RoutingPlanner.Node> takeChanges(Set<Long> powered) {
        var updates = new java.util.ArrayList<RoutingPlanner.Node>(dirty.size());
        for (long pos : dirty) {
            var part = parts.get(pos);
            updates.add(new RoutingPlanner.Node(pos, part == null ? null : part.kind, powered.contains(pos), Set.copyOf(atPosition(pos))));
        }
        dirty.clear();
        return updates;
    }

    Set<FiberLink> nearbyCables(BlockPos pos) {
        var result = new java.util.LinkedHashSet<FiberLink>();
        for (int x = (pos.getX() - 144) >> 7; x <= (pos.getX() + 144) >> 7; x++)
            for (int z = (pos.getZ() - 144) >> 7; z <= (pos.getZ() + 144) >> 7; z++)
                result.addAll(sectors.getOrDefault(net.minecraft.world.level.ChunkPos.asLong(x, z), Set.of()));
        return result;
    }

    private static void sectors(FiberLink link, java.util.function.LongConsumer action) {
        var first = BlockPos.of(link.a().position());
        var second = BlockPos.of(link.b().position());
        for (int x = Math.min(first.getX(), second.getX()) >> 7; x <= Math.max(first.getX(), second.getX()) >> 7; x++)
            for (int z = Math.min(first.getZ(), second.getZ()) >> 7; z <= Math.max(first.getZ(), second.getZ()) >> 7; z++)
                action.accept(net.minecraft.world.level.ChunkPos.asLong(x, z));
    }

    private boolean indexLink(FiberLink link) {
        if (!links.add(link)) return false;
        if (link.concealed()) concealed.add(link);
        for (long pos : new long[]{link.a().position(), link.b().position()}) {
            incident.computeIfAbsent(pos, ignored -> new HashSet<>()).add(link);
            touch(pos);
        }
        if (!link.concealed()) sectors(link, id -> sectors.computeIfAbsent(id, ignored -> new java.util.LinkedHashSet<>()).add(link));
        return true;
    }

    boolean addLink(FiberLink link) {
        if (!indexLink(link)) return false;
        setDirty();
        return true;
    }

    void dropLink(FiberLink link) {
        if (!links.remove(link)) return;
        if (link.concealed()) concealed.remove(link);
        for (long pos : new long[]{link.a().position(), link.b().position()}) {
            var edges = incident.get(pos);
            if (edges != null && edges.remove(link) && edges.isEmpty()) incident.remove(pos);
            touch(pos);
        }
        if (!link.concealed()) sectors(link, id -> {
            var edges = sectors.get(id);
            if (edges.remove(link) && edges.isEmpty()) sectors.remove(id);
        });
    }

    boolean removeLinks(FiberLink.Socket socket) { return removeLinks(socket,true); }

    boolean removeLinks(FiberLink.Socket socket,boolean includeConcealed) {
        var found = atPosition(socket.position()).stream().filter(link -> link.touches(socket) && (includeConcealed || !link.concealed())).toList();
        if (found.isEmpty()) return false;
        found.forEach(this::dropLink);
        setDirty();
        return true;
    }

    Map<Long, DeviceKind> topology() {
        Map<Long, DeviceKind> topology = new HashMap<>(parts.size());
        parts.forEach((pos, part) -> topology.put(pos, part.kind));
        return topology;
    }

    record Part(DeviceKind kind, UUID owner, String label, boolean shared, UUID identity, boolean radio, boolean video, int sockets) {
        static final Part FIBER = new Part(DeviceKind.FIBER, null, "", false, null, false, false, 0);

        boolean visibleTo(ServerPlayer player) {
            return shared || owner == null || Objects.equals(owner, player.getUUID()) || player.hasPermissions(2);
        }
    }
}
