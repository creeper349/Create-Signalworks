package com.mcdev.signalworks;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;

record CablePath(Vec3 from, Vec3 to, List<BlockPos> bends) {
    static final int MAX_LENGTH = 64, MAX_BENDS = 8, VIEW_RADIUS = 32;

    double length() {
        double length = 0;
        var last = from;
        for (var corner : bends) {
            var next = corner.getCenter();
            length += last.distanceTo(next);
            last = next;
        }
        return length + last.distanceTo(to);
    }

    boolean nearby(Vec3 eye) {
        double check = VIEW_RADIUS + MAX_LENGTH/2.;
        return from.distanceToSqr(eye) <= check*check || to.distanceToSqr(eye) <= check*check;
    }

    List<Vec3> points() {
        var points = new ArrayList<Vec3>();
        points.add(from);
        for (var bend : bends) points.add(bend.getCenter());
        points.add(to);
        return points;
    }

    static List<BlockPos> bends(CompoundTag tag) {
        return Arrays.stream(tag.getLongArray("Bends")).mapToObj(BlockPos::of).toList();
    }

    static void save(CompoundTag tag, List<BlockPos> corners) {
        tag.putLongArray("Bends",corners.stream().mapToLong(BlockPos::asLong).toArray());
    }

    void write(FriendlyByteBuf buf) {
        buf.writeVec3(from);
        buf.writeVec3(to);
        buf.writeCollection(bends,(b,p) -> b.writeBlockPos(p));
    }

    static CablePath read(FriendlyByteBuf buf) {
        return new CablePath(buf.readVec3(),buf.readVec3(),buf.readList(b -> b.readBlockPos()));
    }
}
