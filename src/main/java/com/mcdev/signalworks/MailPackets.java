package com.mcdev.signalworks;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

final class MailPackets {
    static final int MAX_MEDIA = 24_000;
    static final int HISTORY = 32;
    static final UUID EVERYONE = new UUID(0, 0);
    private MailPackets() { }

    static void register(PayloadRegistrar registrar) {
        registrar.playToServer(Request.TYPE, Request.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) SignalNetwork.get(player.server).mail(player, packet);
        });
        registrar.playToClient(Inbox.TYPE, Inbox.CODEC, (packet, context) -> SignalClient.inbox(packet));
        registrar.playToClient(Media.TYPE, Media.CODEC, (packet, context) -> SignalClient.media(packet));
    }

    enum Action { SYNC, SEND, CREATE_GROUP, FETCH, CAST_IMAGE, SPEAKER_VOICE }
    enum Kind { TEXT, IMAGE, VOICE, LOCATION }

    record Request(long session, Action action, UUID target, long id, Kind kind, String text, byte[] bytes) implements CustomPacketPayload {
        static final Type<Request> TYPE = new Type<>(Signalworks.id("mail_request"));
        static final StreamCodec<RegistryFriendlyByteBuf, Request> CODEC = StreamCodec.of((buf, value) -> {
            buf.writeLong(value.session).writeEnum(value.action).writeUUID(value.target).writeLong(value.id)
                    .writeEnum(value.kind).writeUtf(value.text, 1024).writeByteArray(value.bytes);
        }, buf -> new Request(buf.readLong(), buf.readEnum(Action.class), buf.readUUID(), buf.readLong(), buf.readEnum(Kind.class),
                buf.readUtf(1024), buf.readByteArray(MAX_MEDIA)));
        @Override public Type<Request> type() { return TYPE; }
    }

    record Address(UUID id, String name, boolean group) {
        void write(RegistryFriendlyByteBuf buf) { buf.writeUUID(id).writeUtf(name, 96).writeBoolean(group); }
        static Address read(RegistryFriendlyByteBuf buf) { return new Address(buf.readUUID(), buf.readUtf(96), buf.readBoolean()); }
    }

    record Header(long id, UUID sender, String name, UUID target, String channel, Kind kind, String text, long time) {
        void write(RegistryFriendlyByteBuf buf) {
            buf.writeLong(id).writeUUID(sender).writeUtf(name, 96).writeUUID(target).writeUtf(channel, 96)
                    .writeEnum(kind).writeUtf(text, 1024).writeLong(time);
        }

        static Header read(RegistryFriendlyByteBuf buf) {
            return new Header(buf.readLong(), buf.readUUID(), buf.readUtf(96), buf.readUUID(), buf.readUtf(96),
                    buf.readEnum(Kind.class), buf.readUtf(1024), buf.readLong());
        }
    }

    record Inbox(long session, UUID address, List<Address> contacts, List<Header> messages) implements CustomPacketPayload {
        static final Type<Inbox> TYPE = new Type<>(Signalworks.id("mail_inbox"));
        static final StreamCodec<RegistryFriendlyByteBuf, Inbox> CODEC = StreamCodec.of((buf, value) -> {
            buf.writeLong(value.session).writeUUID(value.address);
            buf.writeCollection(value.contacts, (buffer, contact) -> contact.write(buf));
            buf.writeCollection(value.messages, (buffer, message) -> message.write(buf));
        }, buf -> new Inbox(buf.readLong(), buf.readUUID(), buf.readCollection(ArrayList::new, buffer -> Address.read(buf)),
                buf.readCollection(ArrayList::new, buffer -> Header.read(buf))));
        @Override public Type<Inbox> type() { return TYPE; }
    }

    record Media(long session, long id, Kind kind, byte[] bytes) implements CustomPacketPayload {
        static final Type<Media> TYPE = new Type<>(Signalworks.id("mail_media"));
        static final StreamCodec<RegistryFriendlyByteBuf, Media> CODEC = StreamCodec.of((buf, value) -> {
            buf.writeLong(value.session).writeLong(value.id).writeEnum(value.kind).writeByteArray(value.bytes);
        }, buf -> new Media(buf.readLong(), buf.readLong(), buf.readEnum(Kind.class), buf.readByteArray(MAX_MEDIA)));
        @Override public Type<Media> type() { return TYPE; }
    }
}
