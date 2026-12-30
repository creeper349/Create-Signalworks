package com.mcdev.signalworks;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import static com.mcdev.signalworks.RobotActions.Outcome;

final class RobotJob {
    enum Mode {
        IDLE, MOVE, MINE, BUILD, GUARD, PATROL, FOLLOW, HAUL, FARM, LOG, RETURN, PROGRAM;
        String id() { return name().toLowerCase(Locale.ROOT); }
        boolean area() { return this == MINE || this == BUILD || this == FARM || this == LOG; }
        static Mode read(String id) {
            for (var m : values()) if (m.id().equals(id)) return m;
            return IDLE;
        }
    }

    private final RobotEntity bot;
    BlockPos home = BlockPos.ZERO;
    private Mode mode = Mode.IDLE;
    private Mode previous = Mode.IDLE;
    private BlockPos a = BlockPos.ZERO, b = BlockPos.ZERO;
    private BlockPos startPosition;
    private String filter = "";
    private Item item;
    private TurretTargets targets = TurretTargets.HOSTILES;
    private List<SurveyScanner.Piece> plan = List.of();
    private int index, missed, cooldown, searchAt;
    private boolean alternate;
    private LivingEntity enemy;
    private Item plant;
    private ItemStack shipment = ItemStack.EMPTY;

    RobotJob(RobotEntity bot) { this.bot = bot; }
    Mode mode() { return mode; }
    boolean busy() { return mode != Mode.IDLE && !(mode == Mode.PROGRAM && bot.program.paused()); }
    boolean returning() { return mode == Mode.RETURN; }
    boolean hasProgram() { return mode == Mode.PROGRAM || returning() && previous == Mode.PROGRAM; }
    BlockPos start() { return a; }
    BlockPos end() { return b; }
    String filter() { return filter; }
    int progress() { return index; }
    int missed() { return missed; }

    int total() {
        if (!plan.isEmpty()) return plan.size();
        return mode.area() ? (Math.abs(a.getX() - b.getX()) + 1) * (Math.abs(a.getY() - b.getY()) + 1)
                * (Math.abs(a.getZ() - b.getZ()) + 1) : 0;
    }

    static Item parseItem(String id) {
        var key = ResourceLocation.tryParse(id);
        return key == null ? null : BuiltInRegistries.ITEM.getOptional(key).orElse(null);
    }

    private boolean configure(Mode next, BlockPos from, BlockPos to, String input) {
        if (next.area() && !SurveyScanner.validBox(from, to)) return false;
        if (next != Mode.IDLE && next != Mode.FOLLOW && next != Mode.RETURN) {
            if (bot.blockPosition().distSqr(from) > 2048 * 2048 || from.distSqr(to) > 2048 * 2048
                    || !bot.level().getWorldBorder().isWithinBounds(from) || !bot.level().getWorldBorder().isWithinBounds(to)
                    || bot.level().isOutsideBuildHeight(from) || bot.level().isOutsideBuildHeight(to)) return false;
        }
        var target = next == Mode.GUARD || next == Mode.PATROL ? TurretTargets.parse(input) : TurretTargets.HOSTILES;
        if (target == null) return false;
        Item chosen = null;
        if (next == Mode.BUILD || next == Mode.HAUL || next == Mode.MINE) {
            if (!input.isBlank() && (chosen = parseItem(input)) == null) return false;
            if (next == Mode.BUILD && chosen != null && !(chosen instanceof BlockItem)) return false;
        }
        mode = next;
        targets = target;
        item = chosen;
        a = from.immutable();
        b = to.immutable();
        filter = input;
        return true;
    }

    boolean start(Mode next, BlockPos from, BlockPos to, String input) {
        if (!configure(next, from, to, input.strip())) return false;
        index = missed = cooldown = 0;
        startPosition = bot.blockPosition().immutable();
        previous = Mode.IDLE;
        alternate = false;
        enemy = null;
        plant = null;
        shipment = ItemStack.EMPTY;
        plan = List.of();
        bot.actions.reset();
        bot.status(next.id());
        if (bot.level() instanceof ServerLevel level) SignalNetwork.level(level).keepRobot(bot, busy());
        return true;
    }

    void stop(String status) {
        mode = previous = Mode.IDLE;
        enemy = null;
        bot.actions.reset();
        bot.status(status);
        if (bot.level() instanceof ServerLevel level) SignalNetwork.level(level).keepRobot(bot, false);
    }

    void recall() {
        if (returning()) return;
        previous = mode;
        mode = Mode.RETURN;
        bot.actions.reset();
    }

    void resume() {
        mode = previous;
        previous = Mode.IDLE;
        bot.status(mode.id());
        if (!busy() && bot.level() instanceof ServerLevel level) SignalNetwork.level(level).keepRobot(bot,false);
    }

    void tick(ServerLevel level) {
        if (cooldown > 0) { cooldown--; return; }
        switch (mode) {
            case PROGRAM -> bot.program.tick();
            case IDLE -> {
                if ("no_signal".equals(bot.status()) || "empty".equals(bot.status())) bot.status("idle");
            }
            case MOVE -> { if (bot.actions.approach(a, .85)) stop("done"); }
            case RETURN -> {
                var goal = bot.dock() == null ? home : bot.dock();
                if (bot.actions.approach(goal, 1.65)) {
                    if (bot.dock() != null && !(level.getBlockEntity(goal) instanceof MachineEntity machine && machine.kind() == DeviceKind.ROBOT_DOCK))
                        bot.bindDock(null);
                    if (bot.dock() == null || bot.percent() >= 100) stop("done");
                    else bot.status("waiting");
                }
            }
            case FOLLOW -> {
                var owner = bot.owner() == null ? null : level.getPlayerByUUID(bot.owner());
                if (owner == null || owner.distanceToSqr(bot) > 2048 * 2048) { bot.getNavigation().stop(); bot.status("waiting"); }
                else if (bot.actions.approach(owner.blockPosition(), 2.8)) bot.status("follow");
            }
            case GUARD, PATROL -> {
                if (!fight(level, mode == Mode.GUARD ? a : bot.blockPosition(), 12) && bot.actions.approach(alternate ? b : a, 1.25)) {
                    alternate = mode == Mode.PATROL && !alternate;
                    bot.status(mode.id());
                    cooldown = 4;
                }
            }
            case HAUL -> {
                boolean deliver = !shipment.isEmpty();
                if (!bot.actions.approach(deliver ? b : a, 2.8)) return;
                int moved;
                if (deliver) {
                    int available = 0;
                    for (int i=0; i<bot.cargo.getSlots(); i++) {
                        var stack = bot.cargo.getStackInSlot(i);
                        if (ItemStack.isSameItemSameComponents(stack,shipment)) available += stack.getCount();
                    }
                    shipment.limitSize(available);
                    moved = bot.actions.transfer(level, b, true, item, shipment.getCount(), shipment);
                    index += moved;
                    shipment.shrink(moved);
                } else {
                    shipment = bot.actions.fetch(level,a,item);
                    moved = shipment.getCount();
                }
                if (moved > 0) {
                    bot.swing(InteractionHand.MAIN_HAND);
                    bot.work(50, 8);
                    bot.status("haul");
                } else bot.status(deliver ? "full" : "waiting");
                cooldown = 10;
            }
            case MINE, LOG, FARM, BUILD -> region(level);
        }
    }

    boolean fight(ServerLevel level, BlockPos point, int range) {
        if (enemy == null || !enemy.isAlive() || enemy.distanceToSqr(point.getCenter()) > range * range || !bot.canAttack(enemy)) {
            enemy = null;
            if (bot.tickCount < searchAt) return false;
            searchAt = bot.tickCount + 5;
            enemy = level.getEntitiesOfClass(LivingEntity.class, new AABB(point).inflate(range),
                    living -> living.isAlive() && bot.canAttack(living) && targets.matches(living) && living.distanceToSqr(point.getCenter()) <= range * range)
                    .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(bot))).orElse(null);
        }
        if (enemy == null) return false;
        if (bot.actions.approach(enemy.blockPosition(), 1.9) && bot.hasLineOfSight(enemy)) {
            bot.getLookControl().setLookAt(enemy, 80, 60);
            bot.swing(InteractionHand.MAIN_HAND);
            if (bot.doHurtTarget(enemy)) {
                if (bot.getMainHandItem().isDamageableItem()) bot.getMainHandItem().hurtAndBreak(1, bot, EquipmentSlot.MAINHAND);
                bot.actions.collect(level, enemy.blockPosition());
            }
            bot.status("fighting");
            cooldown = 13;
            bot.work(150, 6);
        }
        return true;
    }

    private BlockPos point() {
        int dx = Math.abs(a.getX() - b.getX()) + 1, dz = Math.abs(a.getZ() - b.getZ()) + 1;
        int layer = index / (dx * dz);
        int sx = startPosition == null ? 0 : startPosition.getX()*2 - a.getX() - b.getX();
        int sz = startPosition == null ? 0 : startPosition.getZ()*2 - a.getZ() - b.getZ();
        boolean acrossZ = Math.abs(sx) > Math.abs(sz);
        int width = acrossZ ? dz : dx;
        int row = index / width % (acrossZ ? dx : dz);
        int col = row % 2 == 0 ? index % width : width - 1 - index % width;
        int x = acrossZ ? row : col, z = acrossZ ? col : row;
        // Work from the exposed face when digging and from the far side when building.
        boolean build = mode == Mode.BUILD;
        if (startPosition != null && (sx > 0) != build) x = dx - 1 - x;
        if (startPosition != null && (sz > 0) != build) z = dz - 1 - z;
        int y = build ? Math.min(a.getY(), b.getY()) + layer : Math.max(a.getY(), b.getY()) - layer;
        return new BlockPos(Math.min(a.getX(), b.getX()) + x, y, Math.min(a.getZ(), b.getZ()) + z);
    }

    private void region(ServerLevel level) {
        if (mode == Mode.BUILD && item == null && plan.isEmpty()) {
            int slot = bot.actions.slotFor(Signalworks.BLUEPRINT.get());
            if (slot >= 0) plan = SurveyScanner.read(level, bot.cargo.getStackInSlot(slot));
            if (plan.isEmpty()) { bot.status("blueprint"); cooldown = 10; return; }
            if (startPosition != null) plan = plan.stream().sorted(Comparator
                    .comparingInt((SurveyScanner.Piece piece) -> piece.offset().getY())
                    .thenComparingDouble(piece -> -a.offset(piece.offset()).distSqr(startPosition))).toList();
        }
        int count = total();
        for (int scan = 0; scan < 16 && index < count; scan++) {
            BlockPos pos = plan.isEmpty() ? point() : a.offset(plan.get(index).offset());
            if (level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos)) { missed++; index++; continue; }
            if (!level.hasChunkAt(pos)) { bot.actions.approach(pos, 3.6); return; }
            var state = level.getBlockState(pos);
            Outcome result;
            if (mode == Mode.BUILD) {
                var wanted = plan.isEmpty() ? ((BlockItem) item).getBlock().defaultBlockState() : plan.get(index).state();
                result = bot.actions.place(level, pos, wanted);
            } else if (plant instanceof BlockItem seed) {
                result = bot.actions.place(level, pos, seed.getBlock().defaultBlockState());
                plant = null;
                if (result == Outcome.WAIT) result = Outcome.FAILED;
            } else {
                if (state.isAir() || state.liquid() || item != null && state.getBlock().asItem() != item
                        || mode == Mode.LOG && !state.is(BlockTags.LOGS)
                        || mode == Mode.FARM && (!(state.getBlock() instanceof CropBlock crop) || !crop.isMaxAge(state))) {
                    index++;
                    continue;
                }
                result = bot.actions.mine(level, pos);
                if (result == Outcome.DONE && mode == Mode.FARM && bot.actions.slotFor(state.getBlock().asItem()) >= 0) {
                    plant = state.getBlock().asItem();
                    cooldown = 3;
                    return;
                }
            }
            if (result == Outcome.WAIT) return;
            if (result == Outcome.FAILED) missed++;
            index++;
            cooldown = mode == Mode.BUILD ? 4 : 2;
            return;
        }
        if (index >= count) {
            if (mode == Mode.FARM) { index = 0; cooldown = 100; bot.status("farm"); }
            else stop(missed > 0 ? "partial" : "done");
        }
    }

    void save(CompoundTag root) {
        CompoundTag tag = new CompoundTag();
        tag.putString("Mode", mode.id());
        tag.putString("Paused", previous.id());
        tag.putLong("Home", home.asLong());
        if (startPosition != null) tag.putLong("StartPosition", startPosition.asLong());
        tag.putLong("A", a.asLong());
        tag.putLong("B", b.asLong());
        tag.putInt("Index", index);
        tag.putInt("Missed", missed);
        tag.putBoolean("Alternate", alternate);
        tag.putString("Filter", filter);
        if (!shipment.isEmpty()) tag.put("Shipment", shipment.save(bot.registryAccess()));
        if (plant != null) tag.putString("Seed", BuiltInRegistries.ITEM.getKey(plant).toString());
        root.put("Job", tag);
    }

    void load(CompoundTag root) {
        if (!root.contains("Job")) return;
        var tag = root.getCompound("Job");
        home = BlockPos.of(tag.getLong("Home"));
        var active = Mode.read(tag.getString("Mode"));
        previous = Mode.read(tag.getString("Paused"));
        if (!configure(active == Mode.RETURN ? previous : active, BlockPos.of(tag.getLong("A")), BlockPos.of(tag.getLong("B")), tag.getString("Filter"))) return;
        mode = active;
        startPosition = tag.contains("StartPosition") ? BlockPos.of(tag.getLong("StartPosition")) : null;
        plan = List.of();
        index = tag.getInt("Index");
        missed = tag.getInt("Missed");
        alternate = tag.getBoolean("Alternate");
        shipment = ItemStack.parseOptional(bot.registryAccess(),tag.getCompound("Shipment"));
        plant = tag.contains("Seed") ? parseItem(tag.getString("Seed")) : null;
    }
}
