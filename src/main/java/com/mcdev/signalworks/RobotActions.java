package com.mcdev.signalworks;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

final class RobotActions {
    enum Outcome { WAIT, DONE, FAILED }

    private final RobotEntity bot;
    private FakePlayer worker;
    private BlockPos digging;
    private float damage;
    private int nextPath;
    private BlockPos destination;
    private int failedPaths, lastAdvance;
    private double bestDistance;

    RobotActions(RobotEntity bot) { this.bot = bot; }

    private FakePlayer worker(ServerLevel level) {
        if (worker == null || worker.level() != level) worker = new FakePlayer(level, new GameProfile(bot.getUUID(), "[SW-Robot]"));
        worker.moveTo(bot.getX(), bot.getY(), bot.getZ(), bot.getYRot(), bot.getXRot());
        worker.setOnGround(true);
        worker.setShiftKeyDown(true);
        return worker;
    }

    void reset() {
        bot.getNavigation().stop();
        if (digging != null && bot.level() instanceof ServerLevel level) level.destroyBlockProgress(bot.getId(), digging, -1);
        digging = null;
        damage = 0;
        failedPaths = 0;
        destination = null;
    }

    boolean approach(BlockPos pos, double radius) {
        var target = Vec3.atBottomCenterOf(pos);
        bot.getLookControl().setLookAt(target.x, target.y + .5, target.z, 45, 50);
        if (bot.distanceToSqr(target) <= radius * radius && (radius >= 1 || bot.blockPosition().equals(pos))) {
            bot.getNavigation().stop();
            failedPaths = 0;
            return true;
        }
        if (!pos.equals(destination)) {
            destination = pos.immutable();
            bestDistance = Double.MAX_VALUE;
            nextPath = 0;
            failedPaths = 0;
        }
        double distance = bot.distanceToSqr(target);
        if (distance + .25 < bestDistance) {
            bestDistance = distance;
            lastAdvance = bot.tickCount;
        }
        if (radius < 1 && distance < 1.5 && bot.getBlockY() == pos.getY()) {
            bot.getNavigation().stop();
            bot.getMoveControl().setWantedPosition(target.x, target.y, target.z, 1);
            bot.status("moving");
            return false;
        }
        if (bot.tickCount >= nextPath) {
            nextPath = bot.tickCount + 12;
            Vec3 delta = target.subtract(bot.position());
            Vec3 waypoint = delta.length() > 18 ? bot.position().add(delta.normalize().scale(16)) : target;
            if (bot.level().hasChunkAt(BlockPos.containing(waypoint)) && bot.getNavigation().moveTo(waypoint.x, waypoint.y, waypoint.z, radius < 1 ? 0 : 1, 1.0)) failedPaths = 0;
            else failedPaths++;
        }
        bot.status(failedPaths > 2 ? "path" : "moving");
        return false;
    }

    private Outcome reach(BlockPos pos) {
        if (bot.getEyePosition().distanceToSqr(pos.getCenter()) <= 4.5*4.5) {
            bot.getNavigation().stop();
            bot.getLookControl().setLookAt(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5);
            return Outcome.DONE;
        }
        if (approach(pos, 3.6)) return Outcome.DONE;
        if (bot.tickCount - lastAdvance < 120) return Outcome.WAIT;
        reset();
        return Outcome.FAILED;
    }

    private boolean clear(ServerLevel level, BlockPos pos) {
        if (!level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos)) return false;
        var center = pos.getCenter();
        var eye = bot.getEyePosition();
        if (visible(level, eye, center, pos)) return true;
        for (var side : Direction.values()) {
            var normal = Vec3.atLowerCornerOf(side.getNormal());
            if (eye.subtract(center).dot(normal) > .5 && visible(level, eye, center.add(normal.scale(.49)), pos)) return true;
        }
        return false;
    }

    private boolean visible(ServerLevel level, Vec3 eye, Vec3 target, BlockPos pos) {
        var hit = level.clip(new ClipContext(eye, target, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, bot));
        return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(pos);
    }

    Outcome mine(ServerLevel level, BlockPos pos) {
        Outcome reachable = reach(pos);
        if (reachable != Outcome.DONE) return reachable;
        var state = level.getBlockState(pos);
        if (state.isAir()) return Outcome.DONE;
        if (state.hasBlockEntity() || state.getDestroySpeed(level, pos) < 0 || !clear(level, pos)) return Outcome.FAILED;
        if (!pos.equals(digging)) {
            reset();
            digging = pos.immutable();
        }
        var player = worker(level);
        player.setItemInHand(InteractionHand.MAIN_HAND, bot.getMainHandItem());
        if (!level.mayInteract(player, pos) || !state.canHarvestBlock(level, pos, player)) {
            bot.status("tool");
            return Outcome.WAIT;
        }
        float increment = state.getDestroyProgress(player, level, pos);
        if (increment <= 0) return Outcome.FAILED;
        damage += increment;
        bot.status("mining");
        bot.work(120, 2);
        if (bot.tickCount % 6 == 0) bot.swing(InteractionHand.MAIN_HAND);
        if (damage < 1) {
            level.destroyBlockProgress(bot.getId(), pos, Math.min(9, (int) (damage * 10)));
            return Outcome.WAIT;
        }
        boolean broken = player.gameMode.destroyBlock(pos);
        bot.setItemSlot(EquipmentSlot.MAINHAND, player.getMainHandItem());
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        reset();
        if (!broken) return Outcome.FAILED;
        collect(level, pos);
        return Outcome.DONE;
    }

    void collect(ServerLevel level, BlockPos pos) {
        for (var item : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(.7))) {
            if (item.getOwner() != null && !item.getOwner().getUUID().equals(bot.owner())) continue;
            var rest = ItemHandlerHelper.insertItemStacked(bot.cargo, item.getItem().copy(), false);
            if (rest.isEmpty()) item.discard();
            else item.setItem(rest);
        }
    }

    int slotFor(net.minecraft.world.item.Item item) {
        for (int i = 0; i < bot.cargo.getSlots(); i++) if (bot.cargo.getStackInSlot(i).is(item)) return i;
        return -1;
    }

    private static <T extends Comparable<T>> BlockState match(BlockState actual, BlockState plan, Property<T> property) {
        return actual.hasProperty(property) && plan.hasProperty(property) ? actual.setValue(property, plan.getValue(property)) : actual;
    }

    Outcome place(ServerLevel level, BlockPos pos, BlockState wanted) {
        Outcome reachable = reach(pos);
        if (reachable != Outcome.DONE) return reachable;
        var existing = level.getBlockState(pos);
        if (existing.is(wanted.getBlock())) return Outcome.DONE;
        if (!existing.canBeReplaced() || !clear(level, pos) || wanted.hasBlockEntity()) return Outcome.FAILED;
        int slot = slotFor(wanted.getBlock().asItem());
        if (slot < 0) {
            bot.status("material");
            return Outcome.WAIT;
        }
        var player = worker(level);
        if (!level.mayInteract(player, pos)) return Outcome.FAILED;
        var held = bot.cargo.extractItem(slot, 1, false);
        if (!(held.getItem() instanceof BlockItem)) {
            bot.cargo.insertItem(slot, held, false);
            return Outcome.FAILED;
        }
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        if (wanted.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) player.setYRot(wanted.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite().toYRot());
        Direction face = Direction.UP;
        if (wanted.hasProperty(BlockStateProperties.AXIS)) face = Direction.fromAxisAndDirection(wanted.getValue(BlockStateProperties.AXIS), Direction.AxisDirection.POSITIVE);
        var hit = new BlockHitResult(pos.getCenter(), face, pos, false);
        player.gameMode.useItemOn(player, level, held, InteractionHand.MAIN_HAND, hit);
        var returned = player.getMainHandItem();
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        if (!returned.isEmpty()) bot.cargo.insertItem(slot, returned, false);
        var actual = level.getBlockState(pos);
        if (!actual.is(wanted.getBlock())) return Outcome.FAILED;
        var aligned = match(actual, wanted, BlockStateProperties.HORIZONTAL_FACING);
        aligned = match(aligned, wanted, BlockStateProperties.FACING);
        aligned = match(aligned, wanted, BlockStateProperties.HALF);
        aligned = match(aligned, wanted, BlockStateProperties.AXIS);
        if (aligned != actual && aligned.canSurvive(level, pos)) level.setBlockAndUpdate(pos, aligned);
        bot.swing(InteractionHand.MAIN_HAND);
        bot.work(80, 5);
        bot.status("building");
        return Outcome.DONE;
    }

    IItemHandler container(ServerLevel level, BlockPos pos) {
        if (!level.hasChunkAt(pos) || !level.mayInteract(worker(level), pos)) return null;
        if (level.getBlockEntity(pos) instanceof MachineEntity machine && machine.owner() != null && !machine.owner().equals(bot.owner())) return null;
        return level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
    }

    boolean equip(EquipmentSlot slot, Item item) {
        var old = bot.getItemBySlot(slot);
        if (item != null && old.is(item)) return true;
        int source = item == null ? -1 : slotFor(item);
        if (source < 0 && item != null) return false;
        var stack = source < 0 ? ItemStack.EMPTY : bot.cargo.getStackInSlot(source);
        if (slot.isArmor() && !stack.isEmpty() && !stack.canEquip(slot, bot)) return false;
        if (!old.isEmpty() && stack.getCount() != 1 && !ItemHandlerHelper.insertItemStacked(bot.cargo, old.copy(), true).isEmpty()) return false;
        var held = source < 0 ? ItemStack.EMPTY : bot.cargo.extractItem(source, 1, false);
        bot.setItemSlot(slot, held);
        if (!old.isEmpty()) ItemHandlerHelper.insertItemStacked(bot.cargo, old, false);
        return true;
    }

    ItemStack fetch(ServerLevel level, BlockPos pos, Item filter) {
        var source = container(level, pos);
        if (source == null) return ItemStack.EMPTY;
        for (int i = 0; i < source.getSlots(); i++) {
            var sample = source.extractItem(i, 64, true);
            if (sample.isEmpty() || filter != null && !sample.is(filter) || sample.is(Signalworks.BLUEPRINT.get())) continue;
            int moved = moveSlot(source, bot.cargo, i, sample);
            if (moved > 0) return sample.copyWithCount(moved);
        }
        return ItemStack.EMPTY;
    }

    int transfer(ServerLevel level, BlockPos pos, boolean deposit, Item filter, int amount) {
        return transfer(level,pos,deposit,filter,amount,ItemStack.EMPTY);
    }

    int transfer(ServerLevel level, BlockPos pos, boolean deposit, Item filter, int amount, ItemStack shipment) {
        var external = container(level, pos);
        if (external == null || bot.distanceToSqr(pos.getCenter()) > 25) return 0;
        var source = deposit ? bot.cargo : external;
        var dest = deposit ? external : bot.cargo;
        int moved = 0;
        for (int i = 0; i < source.getSlots() && moved < amount; i++) {
            var sample = source.extractItem(i, Math.min(64, amount - moved), true);
            if (sample.isEmpty() || filter != null && !sample.is(filter) || sample.is(Signalworks.BLUEPRINT.get())) continue;
            if (!shipment.isEmpty() && !ItemStack.isSameItemSameComponents(sample,shipment)) continue;
            moved += moveSlot(source, dest, i, sample);
        }
        return moved;
    }

    private int moveSlot(IItemHandler source, IItemHandler dest, int slot, ItemStack sample) {
        var rest = ItemHandlerHelper.insertItemStacked(dest, sample.copy(), true);
        int accepted = sample.getCount() - rest.getCount();
        if (accepted <= 0) return 0;
        var taken = source.extractItem(slot, accepted, false);
        int count = taken.getCount();
        rest = ItemHandlerHelper.insertItemStacked(dest, taken, false);
        int moved = count - rest.getCount();
        if (!rest.isEmpty()) {
            var leftover = source.insertItem(slot, rest, false);
            if (!leftover.isEmpty()) bot.spawnAtLocation(leftover);
        }
        return moved;
    }
}
