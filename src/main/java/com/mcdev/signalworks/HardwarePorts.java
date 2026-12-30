package com.mcdev.signalworks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

final class HardwarePorts {
    static final int SLOTS = 8;

    private HardwarePorts() { }

    static Vec3 point(Direction front, BlockPos pos, double x, double y, double z) {
        Direction right = front.getClockWise();
        double side = (x - 8) / 16;
        double away = (8 - z) / 16;
        return new Vec3(pos.getX() + .5 + right.getStepX() * side + front.getStepX() * away,
                pos.getY() + y / 16, pos.getZ() + .5 + right.getStepZ() * side + front.getStepZ() * away);
    }

    static Vec3 electric(DeviceKind kind, Direction front, int port) {
        return point(front, BlockPos.ZERO, kind.display() ? (port == 0 ? 2.5 : 13.5) : (port == 0 ? 4.5 : 11.5),
                kind.display() ? 2 : 5, kind.display() ? 13.3 : 16.15);
    }

    static double slotX(int port) { return 3.5 + (port % 4) * 3; }
    static double slotY(int port) { return port < 4 ? 10.6 : 5.9; }

    static Vec3 optical(DeviceKind kind, Direction front, BlockPos pos, int port) {
        if (kind == DeviceKind.FIBER_JACK) return point(front, pos, slotX(port), slotY(port), 10.55);
        if (kind == DeviceKind.CORE_SWITCH) return point(front, pos, 3 + port % 6 * 2, 11 - port / 6 * 2.5, 1.65);
        if (kind.switchUnit()) return point(front, pos, slotX(port), slotY(port), 1.65);
        if (kind.display()) return point(front, pos, 5.3, 2, 13.3);
        return point(front, pos, 3.0, 7.1, 16.15);
    }
}
