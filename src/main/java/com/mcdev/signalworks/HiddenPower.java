package com.mcdev.signalworks;

import com.george_vi.electroenergetics.CEEWireTypes;
import com.george_vi.electroenergetics.events.AddToElectricGraphEvent;
import com.george_vi.electroenergetics.events.FinishElectricSimulationEvent;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNodeConnection;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;

final class HiddenPower {
    private static final double LIMIT = 16;
    private final NetworkIndex index;
    private final Map<InWorldNodeConnection, Wire> cables = new LinkedHashMap<>();
    private long revision;

    HiddenPower(NetworkIndex index) { this.index = index; }

    static final class Wire {
        final InWorldNode a, b;
        final List<BlockPos> bends;
        final UUID owner;
        final InWorldNodeConnection pair;
        double length;
        ElectricalProperties resistor;
        double heat;
        boolean tripped, bypassed, conducting;

        Wire(InWorldNode a, InWorldNode b, List<BlockPos> bends, double length, UUID owner) {
            this.a = a;
            this.b = b;
            this.bends = List.copyOf(bends);
            this.owner = owner;
            this.length = length;
            pair = new InWorldNodeConnection(a,b);
        }

        CablePath path(InfrastructureSavedData grid) {
            return new CablePath(grid.getNodePositionOrCenter(a),grid.getNodePositionOrCenter(b),bends);
        }

        boolean mayEdit(ServerPlayer player) { return owner == null || player.getUUID().equals(owner) || player.hasPermissions(2); }
        boolean touches(InWorldNode node) { return a.equals(node) || b.equals(node); }

        CompoundTag save() {
            var tag = new CompoundTag();
            tag.putLong("Start",a.sourcePos().asLong());
            tag.putLong("End",b.sourcePos().asLong());
            tag.putInt("PinA",a.id());
            tag.putInt("PinB",b.id());
            CablePath.save(tag,bends);
            tag.putDouble("Length",length);
            tag.putBoolean("Tripped",tripped);
            if (owner != null) tag.putUUID("Owner",owner);
            return tag;
        }
    }

    void load(CompoundTag root) {
        for (var entry : root.getList("Conduits",Tag.TAG_COMPOUND)) {
            var tag = (CompoundTag)entry;
            var a = new InWorldNode(tag.getInt("PinA"),BlockPos.of(tag.getLong("Start")));
            var b = new InWorldNode(tag.getInt("PinB"),BlockPos.of(tag.getLong("End")));
            var wire = new Wire(a,b,CablePath.bends(tag),tag.getDouble("Length"),tag.hasUUID("Owner") ? tag.getUUID("Owner") : null);
            wire.tripped = tag.getBoolean("Tripped");
            cables.put(wire.pair,wire);
        }
    }

    void save(CompoundTag root) {
        var list = new ListTag();
        for (var wire : cables.values()) list.add(wire.save());
        root.put("Conduits",list);
    }

    long revision() { return revision; }
    java.util.Collection<Wire> all() { return cables.values(); }

    void changed() {
        revision++;
        index.setDirty();
    }

    String install(InfrastructureSavedData grid, List<Wire> bundle) {
        for (var wire : bundle) {
            if (wire.a.sourcePos().equals(wire.b.sourcePos()) || !grid.hasNode(wire.a) || !grid.hasNode(wire.b)) return "conduit_bad";
            if (cables.containsKey(wire.pair) || grid.isConnected(wire.a,wire.b)) return "conduit_duplicate";
            if (wire.length > CablePath.MAX_LENGTH) return "conduit_long";
        }
        for (var wire : bundle) cables.put(wire.pair,wire);
        changed();
        return "conduit_ok";
    }

    boolean remove(InWorldNode node, ServerPlayer player, boolean twin) {
        Wire target = null;
        for (var wire : cables.values()) if (wire.touches(node) && wire.mayEdit(player)) target = wire;
        if (target == null) return false;
        cables.remove(target.pair);
        if (twin && target.a.id() == target.b.id() && target.a.id() < 2) {
            int id = 1-target.a.id();
            var other = cables.get(new InWorldNodeConnection(new InWorldNode(id,target.a.sourcePos()),new InWorldNode(id,target.b.sourcePos())));
            if (other != null && other.mayEdit(player) && other.bends.equals(target.bends)) cables.remove(other.pair);
        }
        changed();
        return true;
    }

    void refresh(BlockPos pos, InfrastructureSavedData grid) {
        for (var wire : cables.values()) if (wire.a.sourcePos().equals(pos) || wire.b.sourcePos().equals(pos)) {
            wire.length = wire.path(grid).length();
            changed();
        }
    }

    void purge(InfrastructureSavedData grid) {
        if (cables.values().removeIf(wire -> !grid.hasNode(wire.a) || !grid.hasNode(wire.b))) changed();
    }

    static void join(AddToElectricGraphEvent event) {
        var world = SignalNetwork.existing(event.level);
        if (world == null || world.index.hidden.cables.isEmpty()) return;
        var power = world.index.hidden;
        double perBlock = CEEWireTypes.STANDARD.get().getResistance();
        var iterator = power.cables.values().iterator();
        while (iterator.hasNext()) {
            Wire wire = iterator.next();
            if (!event.sd.hasNode(wire.a) || !event.sd.hasNode(wire.b)) {
                iterator.remove();
                power.changed();
                continue;
            }
            wire.conducting = false;
            if (wire.tripped) continue;
            var existing = event.builder.getConnectionProperties(wire.a,wire.b);
            wire.bypassed = event.sd.getConnectionData(wire.pair) != null || existing != null && existing != ElectricalProperties.ZERO_CONDUCTANCE;
            if (wire.bypassed) continue;
            double resistance = Math.max(.00001, perBlock * wire.length);
            if (wire.resistor == null || resistance != wire.resistor.resistance())
                wire.resistor = ElectricalProperties.resistor(resistance);
            event.builder.connect(wire.a,wire.b,wire.resistor);
            wire.conducting = true;
        }
    }

    static void finish(FinishElectricSimulationEvent event) {
        var world = SignalNetwork.existing(event.level);
        if (world == null || world.index.hidden.cables.isEmpty()) return;
        var power = world.index.hidden;
        for (var wire : power.cables.values()) {
            if (!wire.conducting) continue;
            double amps = event.results.getVoltageAt(wire.a,wire.b) / wire.resistor.resistance();
            wire.heat += (amps*amps - wire.heat) / 20;
            if (wire.heat > LIMIT * LIMIT) {
                wire.tripped = true;
                power.changed();
            }
        }
    }
}
