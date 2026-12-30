package com.mcdev.signalworks;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

record ArchivePacket(long session, long position, int slot, Action action, String title, String body, byte[] bytes) implements CustomPacketPayload {
    enum Action { SELECT, WRITE, GET, DELETE, PICTURE, RECORDING }
    static final Type<ArchivePacket> TYPE = new Type<>(Signalworks.id("archive"));
    static final StreamCodec<RegistryFriendlyByteBuf, ArchivePacket> CODEC = StreamCodec.of((buf, r) -> {
        buf.writeLong(r.session);
        buf.writeLong(r.position);
        buf.writeByte(r.slot);
        buf.writeEnum(r.action);
        buf.writeUtf(r.title, 64);
        if (r.action == Action.WRITE || r.action == Action.GET) buf.writeUtf(r.body, PythonCode.MAX_SOURCE);
        else buf.writeByteArray(r.bytes);
    }, buf -> {
        long session = buf.readLong(), pos = buf.readLong();
        int slot = buf.readUnsignedByte();
        var action = buf.readEnum(Action.class);
        var title = buf.readUtf(64);
        boolean text = action == Action.WRITE || action == Action.GET;
        return new ArchivePacket(session, pos, slot, action, title, text ? buf.readUtf(PythonCode.MAX_SOURCE) : "",
                text ? new byte[0] : buf.readByteArray(MailPackets.MAX_MEDIA));
    });

    static void register(PayloadRegistrar registrar) {
        registrar.playBidirectional(TYPE, CODEC, (r, ctx) -> {
            if (ctx.player() instanceof ServerPlayer player) SignalNetwork.get(player.server).archive(player, r);
            else SignalClient.archive(r);
        });
    }

    @Override public Type<ArchivePacket> type() { return TYPE; }
}
