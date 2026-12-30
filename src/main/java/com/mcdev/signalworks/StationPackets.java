package com.mcdev.signalworks;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

final class StationPackets {
    static final int LIMIT = 192;

    static void register(PayloadRegistrar registrar) {
        registrar.playToClient(Snapshot.TYPE, Snapshot.CODEC, (packet, context) -> SignalClient.stations(packet));
    }

    record Station(long pos, DeviceKind type, String label, boolean uplink) {
        void write(FriendlyByteBuf buf) {
            buf.writeLong(pos).writeEnum(type).writeUtf(label, 96).writeBoolean(uplink);
        }

        static Station read(FriendlyByteBuf buf) {
            return new Station(buf.readLong(), buf.readEnum(DeviceKind.class), buf.readUtf(96), buf.readBoolean());
        }
    }

    record Snapshot(ResourceLocation dimension, List<Station> stations) implements CustomPacketPayload {
        static final Type<Snapshot> TYPE = new Type<>(Signalworks.id("stations"));
        static final StreamCodec<RegistryFriendlyByteBuf, Snapshot> CODEC = StreamCodec.of((buf, value) -> {
            buf.writeResourceLocation(value.dimension);
            buf.writeCollection(value.stations, (out, station) -> station.write(out));
        }, buf -> new Snapshot(buf.readResourceLocation(), buf.readCollection(size -> {
            if (size > LIMIT) throw new io.netty.handler.codec.DecoderException("Too many Signalworks map stations");
            return new ArrayList<>(size);
        }, in -> Station.read(buf))));

        @Override public Type<Snapshot> type() { return TYPE; }
    }
}
