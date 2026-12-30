package com.mcdev.signalworks;

import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

final class ScriptPackets {
    enum Verb { OPEN, SAVE, RUN, PAUSE, RESUME, STOP, CLOSE }

    static void register(PayloadRegistrar registrar) {
        registrar.playToServer(Request.TYPE, Request.CODEC, (value, ctx) -> {
            if (ctx.player() instanceof ServerPlayer player) SignalNetwork.get(player.server).script(player, value);
        });
        registrar.playToClient(Status.TYPE, Status.CODEC, (value, ctx) -> SignalClient.script(value));
    }

    record Request(long session, UUID robot, Verb verb, String source) implements CustomPacketPayload {
        static final Type<Request> TYPE = new Type<>(Signalworks.id("script_request"));
        static final StreamCodec<RegistryFriendlyByteBuf, Request> CODEC = StreamCodec.of((buf, r) -> {
            buf.writeLong(r.session);
            buf.writeUUID(r.robot);
            buf.writeEnum(r.verb);
            buf.writeUtf(r.source, PythonCode.MAX_SOURCE);
        }, buf -> new Request(buf.readLong(), buf.readUUID(), buf.readEnum(Verb.class), buf.readUtf(PythonCode.MAX_SOURCE)));

        @Override public Type<Request> type() { return TYPE; }
    }

    record Status(long session, UUID robot, boolean running, boolean paused, int line, String console,
                  String error, String source) implements CustomPacketPayload {
        static final Type<Status> TYPE = new Type<>(Signalworks.id("script_status"));
        static final StreamCodec<RegistryFriendlyByteBuf, Status> CODEC = StreamCodec.of((buf, s) -> {
            buf.writeLong(s.session);
            buf.writeUUID(s.robot);
            buf.writeBoolean(s.running);
            buf.writeBoolean(s.paused);
            buf.writeVarInt(s.line);
            buf.writeUtf(s.console, 2048);
            buf.writeUtf(s.error, 384);
            buf.writeNullable(s.source, (out, text) -> out.writeUtf(text, PythonCode.MAX_SOURCE));
        }, buf -> new Status(buf.readLong(), buf.readUUID(), buf.readBoolean(), buf.readBoolean(), buf.readVarInt(), buf.readUtf(2048),
                buf.readUtf(384), buf.readNullable(in -> in.readUtf(PythonCode.MAX_SOURCE))));

        @Override public Type<Status> type() { return TYPE; }
    }
}
