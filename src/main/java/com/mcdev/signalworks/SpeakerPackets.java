package com.mcdev.signalworks;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

final class SpeakerPackets {
    static void register(PayloadRegistrar registrar) {
        registrar.playToClient(Playback.TYPE, Playback.CODEC, (packet, context) -> SpeakerAudio.accept(packet));
    }

    record Playback(ResourceLocation dimension, long pos, int mode, int tick, byte[] voice) implements CustomPacketPayload {
        static final Type<Playback> TYPE = new Type<>(Signalworks.id("speaker_playback"));
        static final StreamCodec<RegistryFriendlyByteBuf, Playback> CODEC = StreamCodec.of((buf, value) -> {
            buf.writeResourceLocation(value.dimension).writeLong(value.pos).writeByte(value.mode)
                    .writeVarInt(value.tick).writeByteArray(value.voice);
        }, buf -> new Playback(buf.readResourceLocation(), buf.readLong(), buf.readUnsignedByte(), buf.readVarInt(), buf.readByteArray(MailPackets.MAX_MEDIA)));

        @Override public Type<Playback> type() { return TYPE; }
    }
}
