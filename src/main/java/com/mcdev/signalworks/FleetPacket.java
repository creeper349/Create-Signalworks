package com.mcdev.signalworks;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

record FleetPacket(long session, List<Unit> units) implements CustomPacketPayload {
    static final Type<FleetPacket> TYPE = new Type<>(Signalworks.id("fleet"));
    static final int PAIR = -1, UNPAIR = -2;
    static final StreamCodec<RegistryFriendlyByteBuf, FleetPacket> CODEC = StreamCodec.of((buf, value) -> {
        buf.writeLong(value.session);
        buf.writeVarInt(value.units.size());
        for (var unit : value.units) unit.write(buf);
    }, buf -> {
        long id = buf.readLong();
        int n = buf.readVarInt();
        var units = new ArrayList<Unit>();
        for (int i = 0; i < n; i++) units.add(Unit.read(buf));
        return new FleetPacket(id, units);
    });

    @Override public Type<FleetPacket> type() { return TYPE; }

    record Unit(UUID id, String label, boolean paired, BlockPos position, int health, int battery, int signal,
                int watts, RobotJob.Mode mode, String status, int progress, int total, int missed, BlockPos dock) {
        void write(RegistryFriendlyByteBuf buf) {
            buf.writeUUID(id);
            buf.writeUtf(label, 96);
            buf.writeBoolean(paired);
            buf.writeBlockPos(position);
            buf.writeVarInt(health);
            buf.writeVarInt(battery);
            buf.writeVarInt(signal);
            buf.writeVarInt(watts);
            buf.writeEnum(mode);
            buf.writeUtf(status, 48);
            buf.writeVarInt(progress);
            buf.writeVarInt(total);
            buf.writeVarInt(missed);
            buf.writeNullable(dock, (out, pos) -> out.writeBlockPos(pos));
        }

        static Unit read(RegistryFriendlyByteBuf in) {
            return new Unit(in.readUUID(), in.readUtf(96), in.readBoolean(), in.readBlockPos(), in.readVarInt(), in.readVarInt(),
                    in.readVarInt(), in.readVarInt(), in.readEnum(RobotJob.Mode.class), in.readUtf(48), in.readVarInt(), in.readVarInt(),
                    in.readVarInt(), in.readNullable(buf -> buf.readBlockPos()));
        }
    }

    static String key(UUID id) { return "robot/" + id; }

    static FleetPacket collect(long session, WorldNetwork world, ServerPlayer player, UUID terminal, long route) {
        if (route == FiberGraph.DISCONNECTED) return new FleetPacket(session, List.of());
        var mail = MailStore.of(player.server);
        var units = world.robots.values().stream().filter(r -> r.isAlive() && r.mayUse(player) && r.linked() && r.route() == route)
                .sorted(Comparator.comparing(RobotEntity::label).thenComparing(RobotEntity::getUUID))
                .limit(128).map(r -> new Unit(r.getUUID(), MachineEntity.limit(r.label(), 48), mail.paired(terminal, key(r.getUUID())),
                        r.blockPosition(), (int) Math.ceil(r.getHealth()), r.percent(), r.signal(), r.watts(), r.job.mode(),
                        r.status(), r.job.progress(), r.job.total(), r.job.missed(), r.dock())).toList();
        return new FleetPacket(session, units);
    }

    static String apply(WorldNetwork world, ServerPlayer player, UUID terminal, long route, SignalPackets.Command packet) {
        try {
            var args = packet.text().split("\\n", 3);
            UUID id = UUID.fromString(args[0]);
            var robot = world.robots.get(id);
            if (robot == null || !robot.isAlive() || !robot.mayUse(player) || !robot.linked() || robot.route() != route) return "bot_unreachable";
            var mail = MailStore.of(player.server);
            int action = packet.value();
            if (action == PAIR || action == UNPAIR) {
                if (action == PAIR) robot.claim(player);
                mail.pair(terminal, key(id), action == PAIR);
                return action == PAIR ? "bot_bound" : "bot_released";
            }
            if (!mail.paired(terminal, key(id))) return "denied";
            if (args.length != 3 || action < 0 || action >= RobotJob.Mode.values().length) return "bot_invalid";
            var mode = RobotJob.Mode.values()[action];
            if (mode == RobotJob.Mode.PROGRAM) return "bot_invalid";
            if (!robot.job.start(mode, BlockPos.of(packet.target()), BlockPos.of(Long.parseLong(args[1])), args[2])) return "bot_invalid";
            robot.claim(player);
            return "bot_sent";
        } catch (IllegalArgumentException ex) {
            return "bot_invalid";
        }
    }
}
