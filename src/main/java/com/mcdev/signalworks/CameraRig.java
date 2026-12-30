package com.mcdev.signalworks;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

final class CameraRig {
    static final double MUZZLE = .66;
    static final int LIGHT = 1;
    static final int MOTORIZED = 2;
    static final int TURRET = 4;
    static final int AUTOMATIC = 8;
    static final int VIDEO = 16;
    static final int RADIO = 32;
    static final int WIRED = 64;
    static final int MIN_POWER = 25;
    static final int MAX_POWER = 100;
    static final int POWER_STEP = 5;
    private float yaw;
    private float pitch;
    private boolean light;
    private boolean automatic;
    private boolean installed;
    private int launchPower = MAX_POWER;
    private TurretTargets targets = TurretTargets.HOSTILES;

    void aim(float yaw, float pitch) {
        this.yaw = Mth.positiveModulo(yaw, 360F);
        this.pitch = Mth.clamp(pitch, -45F, 45F);
    }

    float yaw() { return yaw; }
    float pitch() { return pitch; }
    boolean light() { return light; }
    void light(boolean value) { light = value; }
    boolean automatic() { return automatic; }
    void automatic(boolean value) { automatic = value; }
    int launchPower() { return launchPower; }
    void launchPower(int value) { launchPower = Mth.clamp(value, MIN_POWER, MAX_POWER); }
    TurretTargets targets() { return targets; }
    void targets(TurretTargets value) { targets = value; }
    boolean installed() { return installed; }
    void installed(boolean value) { installed = value; }

    Vec3 direction(float baseYaw) { return Vec3.directionFromRotation(pitch, baseYaw + yaw); }

    Vec3 eye(BlockPos pos, DeviceKind kind, float baseYaw) {
        if (kind.turret()) {
            Vec3 up = Vec3.directionFromRotation(pitch - 90, baseYaw + yaw);
            return pivot(pos, .69).add(up.scale(.195)).add(direction(baseYaw).scale(.21));
        }
        if (kind == DeviceKind.PTZ_CAMERA) return pivot(pos, .53).add(direction(baseYaw).scale(.37));
        return pivot(pos, .469).add(direction(baseYaw).scale(.46));
    }

    Vec3 muzzle(BlockPos pos, float baseYaw) {
        return pivot(pos, .69).add(direction(baseYaw).scale(MUZZLE));
    }

    private static Vec3 pivot(BlockPos pos, double height) {
        return Vec3.atLowerCornerOf(pos).add(.5, height, .5);
    }

    void save(CompoundTag tag) {
        tag.putFloat("Yaw", yaw);
        tag.putFloat("Pitch", pitch);
        tag.putBoolean("AuxLight", light);
        tag.putBoolean("Automatic", automatic);
        tag.putBoolean("CameraInstalled", installed);
        if (launchPower != MAX_POWER) tag.putInt("LaunchPower", launchPower);
        if (!targets.text().isEmpty()) tag.putString("TurretTargets", targets.text());
    }

    void read(CompoundTag tag) {
        aim(tag.getFloat("Yaw"), tag.getFloat("Pitch"));
        light = tag.getBoolean("AuxLight");
        automatic = tag.getBoolean("Automatic");
        installed = tag.getBoolean("CameraInstalled");
        launchPower(tag.contains("LaunchPower") ? tag.getInt("LaunchPower") : MAX_POWER);
        var configured = TurretTargets.parse(tag.getString("TurretTargets"));
        targets = configured == null ? TurretTargets.HOSTILES : configured;
    }
}
