package com.mcdev.signalworks;

import com.george_vi.electroenergetics.content.railway_electrification.catenary.CatenaryConnection;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNodeConnection;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.george_vi.electroenergetics.simulation.infrastructure.WireData;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.createmod.catnip.data.Pair;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.level.ChunkPos;

record MonitorWiring(long session, long camera, int delay, Snapshot data) implements CustomPacketPayload {
    static final Type<MonitorWiring> TYPE = new Type<>(Signalworks.id("monitor_wiring"));
    static final StreamCodec<RegistryFriendlyByteBuf, MonitorWiring> CODEC = StreamCodec.of((buf, p) -> {
        buf.writeLong(p.session).writeLong(p.camera).writeByte(p.delay);
        buf.writeCollection(p.data.fibers, (b, line) -> line.write(buf));
        buf.writeCollection(p.data.electric, (b, line) -> {
            InWorldNodeConnection.STREAM_CODEC.encode(b, line.getFirst());
            WireData.STREAM_CODEC.encode(b, line.getSecond());
        });
        buf.writeCollection(p.data.catenary, CatenaryConnection.STREAM_CODEC::encode);
    }, buf -> new MonitorWiring(buf.readLong(), buf.readLong(), buf.readUnsignedByte(), new Snapshot(
            buf.readCollection(ArrayList::new, b -> FiberLink.read(buf)),
            buf.readCollection(ArrayList::new, b -> Pair.of(InWorldNodeConnection.STREAM_CODEC.decode(b), WireData.STREAM_CODEC.decode(b))),
            buf.readCollection(ArrayList::new, CatenaryConnection.STREAM_CODEC::decode))));

    @Override public Type<MonitorWiring> type() { return TYPE; }

    record Snapshot(List<FiberLink> fibers, List<Pair<InWorldNodeConnection, WireData>> electric,
                    List<CatenaryConnection> catenary) {
        static final Snapshot EMPTY = new Snapshot(List.of(), List.of(), List.of());

        static Snapshot collect(WorldNetwork world, BlockPos lens, List<ChunkPos> area) {
            var grid = InfrastructureSavedData.load(world.level);
            Set<Long> region = new HashSet<>();
            Set<InWorldNodeConnection> wires = new HashSet<>();
            for (var chunk : area) {
                region.add(chunk.toLong());
                grid.getNodesInChunk(chunk.toLong(), node -> wires.addAll(grid.getConnections(node)));
            }
            List<Pair<InWorldNodeConnection, WireData>> lines = new ArrayList<>();
            for (var connection : wires) {
                if (!region.contains(ChunkPos.asLong(connection.node1().sourcePos()))
                        || !region.contains(ChunkPos.asLong(connection.node2().sourcePos()))) continue;
                var wire = grid.getConnectionData(connection);
                if (wire == null) continue;
                // Send only visual properties. Heating within the solver must not trigger scene updates.
                lines.add(Pair.of(connection, new WireData(wire.wireType(), 0, List.copyOf(wire.attachments()), wire.length)));
                if (lines.size() == 4096) break;
            }
            var overhead = grid.getAllCatenaryConnections().stream().filter(c ->
                    region.contains(ChunkPos.asLong(c.pos1())) && region.contains(ChunkPos.asLong(c.pos2()))).limit(2048).toList();
            return new Snapshot(world.visibleFibers(lens), lines, overhead);
        }
    }
}
