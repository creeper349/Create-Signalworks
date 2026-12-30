package com.mcdev.signalworks;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.phys.Vec3;

record FiberLink(Socket a, Socket b, Vec3 first, Vec3 second, List<BlockPos> bends) {
    FiberLink(Socket a, Socket b, Vec3 first, Vec3 second) { this(a,b,first,second,null); }
    boolean concealed() { return bends != null; }
    CablePath path() { return new CablePath(first,second,bends == null ? List.of() : bends); }
    static final int MAX_LENGTH = 128;

    boolean touches(Socket socket) { return a.equals(socket) || b.equals(socket); }
    boolean touches(long position) { return a.position == position || b.position == position; }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        if (concealed()) CablePath.save(tag,bends);
        tag.put("A", a.save());
        tag.put("B", b.save());
        tag.putDouble("Ax", first.x);
        tag.putDouble("Ay", first.y);
        tag.putDouble("Az", first.z);
        tag.putDouble("Bx", second.x);
        tag.putDouble("By", second.y);
        tag.putDouble("Bz", second.z);
        return tag;
    }

    static FiberLink load(CompoundTag tag) {
        return new FiberLink(Socket.load(tag.getCompound("A")), Socket.load(tag.getCompound("B")),
                new Vec3(tag.getDouble("Ax"), tag.getDouble("Ay"), tag.getDouble("Az")),
                new Vec3(tag.getDouble("Bx"), tag.getDouble("By"), tag.getDouble("Bz")), tag.contains("Bends") ? CablePath.bends(tag) : null);
    }

    void write(RegistryFriendlyByteBuf buf) {
        a.write(buf);
        b.write(buf);
        buf.writeDouble(first.x).writeDouble(first.y).writeDouble(first.z);
        buf.writeDouble(second.x).writeDouble(second.y).writeDouble(second.z);
    }

    static FiberLink read(RegistryFriendlyByteBuf buf) {
        return new FiberLink(Socket.read(buf), Socket.read(buf),
                new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()),
                new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()));
    }

    record Socket(long position, int port) {
        Socket(BlockPos position, int port) { this(position.asLong(), port); }

        CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putLong("Pos", position);
            tag.putInt("Port", port);
            return tag;
        }

        static Socket load(CompoundTag tag) { return new Socket(tag.getLong("Pos"), tag.getInt("Port")); }
        void write(RegistryFriendlyByteBuf buf) { buf.writeLong(position).writeByte(port); }
        static Socket read(RegistryFriendlyByteBuf buf) { return new Socket(buf.readLong(), buf.readUnsignedByte()); }
    }
}
