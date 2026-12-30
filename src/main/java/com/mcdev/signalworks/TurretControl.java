package com.mcdev.signalworks;

import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileItem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class TurretControl {
    static final TagKey<Item> AMMUNITION = TagKey.create(Registries.ITEM, Signalworks.id("turret_ammunition"));
    static final double RANGE = 24;
    private static final int INTERVAL = 14;
    private static final float MAX_LAUNCH_SPEED = 2.6F;

    static void autoTick(ServerLevel level, MachineEntity machine) {
        if (!machine.rig().automatic() || machine.ammunition().getStackInSlot(0).isEmpty()
                || (level.getGameTime() + machine.getBlockPos().asLong()) % 5 != 0) return;
        if (SignalNetwork.level(level).routeAt(machine.getBlockPos().asLong()) == FiberGraph.DISCONNECTED) return;
        Vec3 pivot = Vec3.atLowerCornerOf(machine.getBlockPos()).add(.5, .69, .5);
        Vec3 aim = null;
        double nearest = RANGE * RANGE;
        var rig = machine.rig();
        for (var entity : level.getEntitiesOfClass(LivingEntity.class, new AABB(pivot, pivot).inflate(RANGE), rig.targets()::matches)) {
            double distance = entity.getBoundingBox().distanceToSqr(pivot);
            if (distance > nearest || !entity.isAlive() || entity.isSpectator() || entity.isInvisible()) continue;
            var point = entity.position().add(0, entity.getBbHeight() * .65, 0);
            Vec3 delta = point.subtract(pivot);
            if (delta.y * delta.y > delta.horizontalDistanceSqr()) continue;
            var sight = new ClipContext(pivot.add(0, .33, 0), point, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity);
            if (level.clip(sight).getType() != HitResult.Type.MISS) continue;
            aim = delta;
            nearest = distance;
        }
        if (aim == null) return;
        float yaw = (float) Math.toDegrees(Math.atan2(-aim.x, aim.z)) - machine.baseYaw();
        float oldYaw = rig.yaw(), oldPitch = rig.pitch();
        rig.aim(yaw, autoPitch(machine, aim));
        if (oldYaw != rig.yaw() || oldPitch != rig.pitch()) machine.syncPanel();
        fire(level, machine);
    }

    private static float speed(CameraRig rig) {
        return MAX_LAUNCH_SPEED * rig.launchPower() / CameraRig.MAX_POWER;
    }

    private static float autoPitch(MachineEntity machine, Vec3 delta) {
        var item = machine.ammunition().getStackInSlot(0).getItem();
        double gravity = item instanceof ArrowItem ? .05 : .03;
        double span = CameraRig.MUZZLE, step = speed(machine.rig()), drop = 0, fall = 0;
        double horizontal = delta.horizontalDistance();
        // Vanilla arrows and snowballs move, apply drag, then add gravity once per game tick.
        for (int tick = 0; tick < 40; tick++) {
            double y = delta.y + drop;
            if (y >= horizontal) return -45;
            double remaining = Math.sqrt(horizontal * horizontal + y * y) - span;
            if (remaining <= step) {
                y += fall * Math.max(0, remaining / step);
                return (float)-Math.toDegrees(Math.atan2(y, horizontal));
            }
            span += step;
            drop += fall;
            step *= .99;
            fall = fall * .99 + gravity;
        }
        return -45;
    }

    static boolean fire(ServerLevel level, MachineEntity machine) {
        if (!machine.powered() || level.getGameTime() < machine.nextTurretShot
                || SignalNetwork.level(level).routeAt(machine.getBlockPos().asLong()) == FiberGraph.DISCONNECTED) return false;
        ItemStack stack = machine.ammunition().getStackInSlot(0);
        if (stack.isEmpty() || !stack.is(AMMUNITION)) return false;
        Vec3 muzzle = machine.rig().muzzle(machine.getBlockPos(), machine.baseYaw());
        Vec3 direction = machine.rig().direction(machine.baseYaw());
        ItemStack one = stack.copyWithCount(1);
        Projectile projectile;
        if (one.getItem() instanceof ProjectileItem ammo) {
            projectile = ammo.asProjectile(level, muzzle, one, Direction.getNearest(direction.x, direction.y, direction.z));
        } else {
            Snowball thrown = new Snowball(level, muzzle.x, muzzle.y, muzzle.z);
            thrown.setItem(one);
            projectile = thrown;
        }
        if (projectile instanceof AbstractArrow arrow) arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
        projectile.shoot(direction.x, direction.y, direction.z, speed(machine.rig()), 0.25F);
        if (!level.addFreshEntity(projectile)) return false;
        machine.ammunition().extractItem(0, 1, false);
        machine.nextTurretShot = level.getGameTime() + INTERVAL;
        return true;
    }
}
