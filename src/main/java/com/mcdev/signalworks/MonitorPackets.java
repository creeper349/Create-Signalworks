package com.mcdev.signalworks;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

final class MonitorPackets {
    static void register(PayloadRegistrar registrar) {
        registrar.playToClient(MonitorWiring.TYPE, MonitorWiring.CODEC, (packet, context) -> SignalClient.monitorWiring(packet));
        registrar.playToClient(Chunk.TYPE, Chunk.CODEC, (packet, context) -> SignalClient.monitorChunk(packet));
        registrar.playToClient(Patch.TYPE, Patch.CODEC, (packet, context) -> SignalClient.monitorPatch(packet));
        registrar.playToClient(Scene.TYPE, Scene.CODEC, (packet, context) -> SignalClient.monitorScene(packet));
    }

    record Chunk(long session, long camera, int delay, long version, ClientboundLevelChunkWithLightPacket data) implements CustomPacketPayload {
        static final Type<Chunk> TYPE = new Type<>(Signalworks.id("monitor_chunk"));
        static final StreamCodec<RegistryFriendlyByteBuf, Chunk> CODEC = StreamCodec.of((buf, p) -> {
            buf.writeLong(p.session).writeLong(p.camera).writeByte(p.delay).writeLong(p.version);
            ClientboundLevelChunkWithLightPacket.STREAM_CODEC.encode(buf, p.data);
        }, buf -> new Chunk(buf.readLong(), buf.readLong(), buf.readUnsignedByte(), buf.readLong(), ClientboundLevelChunkWithLightPacket.STREAM_CODEC.decode(buf)));
        @Override public Type<Chunk> type() { return TYPE; }
    }

    record Change(BlockPos pos, BlockState state, ClientboundBlockEntityDataPacket data) {
        void write(RegistryFriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
            buf.writeVarInt(Block.getId(state));
            RegistryFriendlyByteBuf.writeNullable(buf, data, ClientboundBlockEntityDataPacket.STREAM_CODEC);
        }

        static Change read(RegistryFriendlyByteBuf buf) {
            return new Change(buf.readBlockPos(), Block.stateById(buf.readVarInt()), RegistryFriendlyByteBuf.readNullable(buf, ClientboundBlockEntityDataPacket.STREAM_CODEC));
        }
    }

    record Patch(long session, long camera, int delay, long key, long version, List<Change> changes,
                 ClientboundLightUpdatePacket light) implements CustomPacketPayload {
        static final Type<Patch> TYPE = new Type<>(Signalworks.id("monitor_patch"));
        static final StreamCodec<RegistryFriendlyByteBuf, Patch> CODEC = StreamCodec.of((buf, p) -> {
            buf.writeLong(p.session).writeLong(p.camera).writeByte(p.delay).writeLong(p.key).writeLong(p.version);
            buf.writeCollection(p.changes, (b, change) -> change.write(buf));
            RegistryFriendlyByteBuf.writeNullable(buf, p.light, ClientboundLightUpdatePacket.STREAM_CODEC);
        }, buf -> new Patch(buf.readLong(), buf.readLong(), buf.readUnsignedByte(), buf.readLong(), buf.readLong(),
                buf.readCollection(ArrayList::new, b -> Change.read(buf)), RegistryFriendlyByteBuf.readNullable(buf, ClientboundLightUpdatePacket.STREAM_CODEC)));
        @Override public Type<Patch> type() { return TYPE; }
    }

    record Motion(Vec3 pos, Vec3 velocity, float yaw, float pitch, float head, boolean grounded, int vehicle) {
        void write(RegistryFriendlyByteBuf buf) {
            buf.writeVec3(pos);
            buf.writeFloat((float) velocity.x).writeFloat((float) velocity.y).writeFloat((float) velocity.z);
            buf.writeFloat(yaw).writeFloat(pitch).writeFloat(head).writeBoolean(grounded);
            buf.writeVarInt(vehicle);
        }

        static Motion read(RegistryFriendlyByteBuf buf) {
            return new Motion(buf.readVec3(), new Vec3(buf.readFloat(), buf.readFloat(), buf.readFloat()),
                    buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readBoolean(), buf.readVarInt());
        }
    }

    record Actor(int id, String playerName, ClientboundAddEntityPacket spawn, byte[] extra, Motion motion,
                 ClientboundSetEntityDataPacket metadata, ClientboundSetEquipmentPacket equipment) {
        void write(RegistryFriendlyByteBuf buf) {
            buf.writeVarInt(id);
            RegistryFriendlyByteBuf.writeNullable(buf, spawn, ClientboundAddEntityPacket.STREAM_CODEC);
            if (spawn != null) {
                buf.writeUtf(playerName, 16);
                buf.writeBoolean(extra != null);
                if (extra != null) buf.writeByteArray(extra);
            }
            RegistryFriendlyByteBuf.writeNullable(buf, motion, (b, m) -> m.write(b));
            RegistryFriendlyByteBuf.writeNullable(buf, metadata, ClientboundSetEntityDataPacket.STREAM_CODEC);
            RegistryFriendlyByteBuf.writeNullable(buf, equipment, ClientboundSetEquipmentPacket.STREAM_CODEC);
        }

        static Actor read(RegistryFriendlyByteBuf buf) {
            int id = buf.readVarInt();
            var spawn = RegistryFriendlyByteBuf.readNullable(buf, ClientboundAddEntityPacket.STREAM_CODEC);
            return new Actor(id, spawn == null ? "" : buf.readUtf(16), spawn, spawn != null && buf.readBoolean() ? buf.readByteArray() : null,
                    RegistryFriendlyByteBuf.readNullable(buf, b -> Motion.read(b)),
                    RegistryFriendlyByteBuf.readNullable(buf, ClientboundSetEntityDataPacket.STREAM_CODEC),
                    RegistryFriendlyByteBuf.readNullable(buf, ClientboundSetEquipmentPacket.STREAM_CODEC));
        }
    }

    record Scene(long session, long camera, int radius, int delay, int interval, int signal, long time, long daytime, long biomeSeed,
                 float rain, float thunder, boolean flat, Vec3 eye, float yaw, float pitch, int flags, int power,
                 List<Actor> actors, int[] removed) implements CustomPacketPayload {
        static final Type<Scene> TYPE = new Type<>(Signalworks.id("monitor_scene"));
        static final StreamCodec<RegistryFriendlyByteBuf, Scene> CODEC = StreamCodec.of((buf, p) -> {
            buf.writeLong(p.session).writeLong(p.camera).writeByte(p.radius).writeByte(p.delay).writeByte(p.interval).writeByte(p.signal)
                    .writeLong(p.time).writeLong(p.daytime).writeLong(p.biomeSeed);
            buf.writeFloat(p.rain).writeFloat(p.thunder).writeBoolean(p.flat);
            buf.writeVec3(p.eye);
            buf.writeFloat(p.yaw).writeFloat(p.pitch).writeByte(p.flags).writeByte(p.power);
            buf.writeCollection(p.actors, (b, actor) -> actor.write(buf));
            buf.writeVarIntArray(p.removed);
        }, buf -> new Scene(buf.readLong(), buf.readLong(), buf.readUnsignedByte(), buf.readUnsignedByte(), buf.readUnsignedByte(), buf.readUnsignedByte(),
                buf.readLong(), buf.readLong(), buf.readLong(), buf.readFloat(), buf.readFloat(), buf.readBoolean(), buf.readVec3(), buf.readFloat(), buf.readFloat(),
                buf.readUnsignedByte(), buf.readUnsignedByte(), buf.readCollection(ArrayList::new, b -> Actor.read(buf)), buf.readVarIntArray()));
        @Override public Type<Scene> type() { return TYPE; }
    }
}
