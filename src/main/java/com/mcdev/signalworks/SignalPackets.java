package com.mcdev.signalworks;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

final class SignalPackets {
    static final int MAX_TEXT = 512;
    static final int CHAT_HISTORY = 18;

    static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("9");
        registrar.playToServer(Command.TYPE, Command.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) SignalNetwork.get(player.server).command(player, packet);
        });
        registrar.playToClient(FleetPacket.TYPE, FleetPacket.CODEC, (packet, context) -> SignalClient.fleet(packet));
        registrar.playToClient(MachineReadout.TYPE, MachineReadout.CODEC, (packet, context) -> SignalClient.readout(packet));
        registrar.playToClient(Receipt.TYPE, Receipt.CODEC, (packet, context) -> SignalClient.receipt(packet));
        registrar.playToClient(Open.TYPE, Open.CODEC, (packet, context) -> SignalClient.openTerminal(packet));
        registrar.playToClient(DirectoryDelta.TYPE, DirectoryDelta.CODEC, (packet, context) -> SignalClient.updateTerminal(packet));
        registrar.playToClient(Notice.TYPE, Notice.CODEC, (packet, context) -> SignalClient.showNotice(packet));
        MailPackets.register(registrar);
        MonitorPackets.register(registrar);
        SpeakerPackets.register(registrar);
        StationPackets.register(registrar);
        ScriptPackets.register(registrar);
        ArchivePacket.register(registrar);
        registrar.playToClient(ConduitView.TYPE, ConduitView.CODEC, (packet, context) -> ConduitRenderer.accept(packet));
        registrar.playToClient(Fibers.TYPE, Fibers.CODEC, (packet, context) -> ClientFiberRenderer.accept(packet));
    }

    record Fibers(String dimension, List<FiberLink> links) implements CustomPacketPayload {
        static final Type<Fibers> TYPE = new Type<>(Signalworks.id("fibers"));
        static final StreamCodec<RegistryFriendlyByteBuf, Fibers> CODEC = StreamCodec.of((buf, packet) -> {
            buf.writeUtf(packet.dimension, 256);
            buf.writeCollection(packet.links, (buffer, link) -> link.write(buf));
        }, buf -> new Fibers(buf.readUtf(256), buf.readCollection(ArrayList::new, buffer -> FiberLink.read(buf))));

        @Override
        public Type<Fibers> type() { return TYPE; }
    }

    enum Operation {
        KEEPALIVE, CLOSE, MESSAGE, REDSTONE, WATCH, STOP_WATCH, PRINT_NOTE, PRINT_BOOK, PAIR, DISPLAY_TEXT, DISPLAY_CLEAR, DISPLAY_POWER, AIM_YAW, AIM_PITCH, AUX_LIGHT, TURRET_MODE, TURRET_FIRE, TURRET_POWER, TURRET_TARGETS, SPEAKER_CONTROL, INSPECT, KILN_SWITCH, KILN_MODE, KILN_LIMIT, KILN_QUOTA, KILN_FILTER, FLEET, ROBOT, AUTOMATE
    }

    record Receipt(long session, int serial) implements CustomPacketPayload {
        static final Type<Receipt> TYPE = new Type<>(Signalworks.id("receipt"));
        static final StreamCodec<RegistryFriendlyByteBuf, Receipt> CODEC = StreamCodec.of((buf, p) -> {
            buf.writeLong(p.session);
            buf.writeVarInt(p.serial);
        }, buf -> new Receipt(buf.readLong(), buf.readVarInt()));
        @Override public Type<Receipt> type() { return TYPE; }
    }

    record Command(long session, int serial, Operation operation, long target, int value, String text) implements CustomPacketPayload {
        static final Type<Command> TYPE = new Type<>(Signalworks.id("command"));
        static final StreamCodec<RegistryFriendlyByteBuf, Command> CODEC = StreamCodec.of((buf, packet) -> {
            buf.writeLong(packet.session);
            buf.writeVarInt(packet.serial);
            buf.writeEnum(packet.operation);
            buf.writeLong(packet.target);
            buf.writeVarInt(packet.value);
            buf.writeUtf(packet.text, MAX_TEXT * 2);
        }, buf -> new Command(buf.readLong(), buf.readVarInt(), buf.readEnum(Operation.class), buf.readLong(), buf.readVarInt(), buf.readUtf(MAX_TEXT * 2)));

        @Override
        public Type<Command> type() { return TYPE; }
    }

    record Open(long session, boolean handset) implements CustomPacketPayload {
        static final Type<Open> TYPE = new Type<>(Signalworks.id("open"));
        static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.of((buf, packet) -> {
            buf.writeLong(packet.session);
            buf.writeBoolean(packet.handset);
        }, buf -> new Open(buf.readLong(), buf.readBoolean()));

        @Override
        public Type<Open> type() { return TYPE; }
    }

    record Device(long position, DeviceKind kind, String label, int status, int value, boolean paired, int flags, int yaw, int pitch, int power, String targets) {
        static final int OFFLINE = 0;
        static final int ONLINE = 1;
        static final int SLEEPING = 2;
        static final int BUSY = 3;

        void write(RegistryFriendlyByteBuf buf) {
            buf.writeLong(position);
            buf.writeEnum(kind);
            buf.writeUtf(label, 96);
            buf.writeByte(status);
            buf.writeByte(value);
            buf.writeBoolean(paired);
            buf.writeByte(flags).writeShort(yaw).writeByte(pitch).writeByte(power).writeUtf(targets, TurretTargets.MAX_TEXT);
        }

        static Device read(RegistryFriendlyByteBuf buf) {
            return new Device(buf.readLong(), buf.readEnum(DeviceKind.class), buf.readUtf(96), buf.readUnsignedByte(), buf.readUnsignedByte(), buf.readBoolean(), buf.readUnsignedByte(), buf.readShort(), buf.readByte(), buf.readUnsignedByte(), buf.readUtf(TurretTargets.MAX_TEXT));
        }
    }

    record Message(String author, String text) {
        void write(RegistryFriendlyByteBuf buf) {
            buf.writeUtf(author, 32);
            buf.writeUtf(text, MAX_TEXT * 2);
        }

        static Message read(RegistryFriendlyByteBuf buf) { return new Message(buf.readUtf(32), buf.readUtf(MAX_TEXT * 2)); }
    }

    record View(long session, int link, int battery, int signal, long tower, List<Device> devices, List<Message> messages) {
        static final int OFFLINE = 0;
        static final int CONNECTED = 1;
        static final int UPDATING = 2;
        static final int NO_POWER = 3;
    }

    record Notice(long session, String key, boolean close, boolean stopCamera) implements CustomPacketPayload {
        static final Type<Notice> TYPE = new Type<>(Signalworks.id("notice"));
        static final StreamCodec<RegistryFriendlyByteBuf, Notice> CODEC = StreamCodec.of((buf, packet) -> {
            buf.writeLong(packet.session);
            buf.writeUtf(packet.key, 48);
            buf.writeBoolean(packet.close);
            buf.writeBoolean(packet.stopCamera);
        }, buf -> new Notice(buf.readLong(), buf.readUtf(48), buf.readBoolean(), buf.readBoolean()));

        @Override
        public Type<Notice> type() { return TYPE; }
    }
}
