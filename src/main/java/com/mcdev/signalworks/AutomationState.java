package com.mcdev.signalworks;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.ItemHandlerHelper;

final class AutomationState {
    static final int CHANNELS = 4;
    static final int PRESENCE = 0, HOSTILE = 1, LIGHT = 2, STOCK = 3, RAIN = 4, TIME = 5, INPUT = 6;
    private static final long NONE = FiberGraph.DISCONNECTED;
    private final MachineEntity machine;
    private final Rule[] rules = new Rule[CHANNELS];
    private int type, radius = 6;
    private long pulseEnd;
    private int generation;
    private String lastEntry = "";

    AutomationState(MachineEntity machine) { this.machine = machine; }

    private static final class Rule {
        long from, to;
        UUID terminal;
        int threshold;
        boolean reverse, online;
        int last = -1;
        int reading;

        void save(CompoundTag t) {
            t.putLong("From", from);
            t.putLong("To", to);
            t.putUUID("Terminal", terminal);
            t.putInt("Limit", threshold);
            t.putBoolean("Reverse", reverse);
        }

        static Rule load(CompoundTag t) {
            var rule = new Rule();
            rule.from = t.getLong("From");
            rule.to = t.getLong("To");
            rule.terminal = t.getUUID("Terminal");
            rule.threshold = t.getInt("Limit");
            rule.reverse = t.getBoolean("Reverse");
            return rule;
        }
    }

    void card(ServerPlayer player, ItemStack stack) {
        if (!machine.powered()) { MachineEntity.tell(player, "no_power"); return; }
        String id = machine.identity().toString();
        if (player.isShiftKeyDown() && machine.ownerAccess(player)) {
            var data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
            if (!data.contains(id) && data.size() >= 16) { MachineEntity.tell(player, "card_full"); return; }
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt(id, generation));
            MachineEntity.tell(player, "card_issued");
            return;
        }
        var keys = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (keys.contains(id) && keys.getInt(id) == generation) grant(player);
        else MachineEntity.tell(player, "card_denied");
    }

    private void grant(ServerPlayer player) {
        lastEntry = player.getGameProfile().getName();
        pulseEnd = player.serverLevel().getGameTime() + 60;
        machine.setOutput(15);
        machine.setChanged();
        MachineEntity.tell(player, "card_granted");
    }

    void tick(ServerLevel level) {
        var pos = machine.getBlockPos();
        long now = level.getGameTime();
        if (machine.kind() == DeviceKind.CARD_READER) {
            if (machine.setpoint() > 0 && (now >= pulseEnd || !machine.powered())) machine.setOutput(0);
            return;
        }
        if ((now + pos.asLong()) % 10 != 0) return;
        if (machine.kind() == DeviceKind.SENSOR) {
            int value = machine.powered() ? read(level, pos) : 0;
            if (machine.setpoint() != value) machine.setOutput(value);
        } else if (machine.kind() == DeviceKind.LOGIC_UNIT) {
            var world = SignalNetwork.level(level);
            long route = machine.powered() ? world.routeAt(pos.asLong()) : NONE;
            int output = 0;
            for (Rule rule : rules) {
                if (rule == null) continue;
                var source = resolve(world, rule.from, rule.terminal, route);
                var target = resolve(world, rule.to, rule.terminal, route);
                rule.online = source != null && target != null;
                if (!rule.online) { rule.last = -1; continue; }
                rule.reading = source.kind().furnace() ? Math.min(15, source.furnace().count(true)) : source.output();
                int value = ((rule.reading >= rule.threshold) != rule.reverse) ? 15 : 0;
                if (value != rule.last) actuate(level, target, value);
                rule.last = value;
                output = Math.max(output, value);
            }
            if (machine.setpoint() != output) machine.setOutput(output);
        }
    }

    private int read(ServerLevel level, BlockPos pos) {
        return switch (type) {
            case PRESENCE -> level.getNearestPlayer(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5, radius,
                    entity -> entity.isAlive() && !entity.isSpectator()) == null ? 0 : 15;
            case HOSTILE -> level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(radius),
                    e -> e.isAlive() && e instanceof Enemy && e.distanceToSqr(pos.getCenter()) <= radius * radius).isEmpty() ? 0 : 15;
            case LIGHT -> level.getMaxLocalRawBrightness(pos.above());
            case STOCK -> {
                var store = level.getCapability(Capabilities.ItemHandler.BLOCK, pos.below(), Direction.UP);
                yield store == null ? 0 : ItemHandlerHelper.calcRedstoneFromInventory(store);
            }
            case RAIN -> level.isRaining() ? 15 : 0;
            case TIME -> (int)((level.getDayTime() % 24000 + 24000) % 24000 / 1500);
            case INPUT -> {
                Direction back = machine.getBlockState().getValue(MachineBlock.FACING).getOpposite();
                yield level.getSignal(pos.relative(back), back);
            }
            default -> 0;
        };
    }

    private static MachineEntity resolve(WorldNetwork world, long at, UUID terminal, long route) {
        if (route == NONE) return null;
        var unit = world.machine(at);
        var part = world.index.at(at);
        if (unit == null || !unit.powered() || part == null || world.routeAt(at) != route
                || !MailStore.of(world.level.getServer()).paired(terminal, SignalNetwork.binding(world, part))) return null;
        return unit;
    }

    static boolean source(DeviceKind kind) {
        return kind == DeviceKind.SENSOR || kind == DeviceKind.CARD_READER || kind.controller() || kind.furnace();
    }

    static boolean destination(DeviceKind kind) {
        return kind == DeviceKind.SMART_LIGHT || kind.controller() || kind.furnace() || kind.display() || kind.speaker() || kind.camera();
    }

    private static void actuate(ServerLevel level, MachineEntity device, int value) {
        if (device.kind().controller() || device.kind() == DeviceKind.SMART_LIGHT) device.setOutput(value);
        else if (device.kind().display()) DisplayWall.enable(device, value > 0);
        else if (device.kind().speaker()) device.speaker().control(level, device.getBlockPos(), value > 0 ? SpeakerState.ALARM : SpeakerState.STOP);
        else if (device.kind().furnace()) device.furnace().configure(0, value, "");
        else if (device.kind().camera()) {
            device.rig().light(value > 0);
            device.syncPanel();
        }
    }

    boolean configure(ServerPlayer player, UUID terminal, int action, String text) {
        switch (machine.kind()) {
            case SENSOR -> {
                if (action < 0) radius = Math.clamp(-action, 2, 16);
                else type = Math.clamp(action, PRESENCE, INPUT);
            }
            case SMART_LIGHT -> machine.setOutput(action > 0 ? 15 : 0);
            case CARD_READER -> {
                if (action == 1) grant(player);
                else if (machine.ownerAccess(player)) { generation++; MachineEntity.tell(player, "card_revoked"); }
                else return false;
            }
            case LOGIC_UNIT -> {
                if (action < 0 || action >= CHANNELS || !machine.ownerAccess(player)) return false;
                if (text.isEmpty()) rules[action] = null;
                else {
                    String[] fields = text.split(",");
                    if (fields.length != 4) return false;
                    Rule r = new Rule();
                    try {
                        r.from = Long.parseLong(fields[0]);
                        r.to = Long.parseLong(fields[1]);
                        r.threshold = Math.clamp(Integer.parseInt(fields[2]), 1, 15);
                        r.reverse = fields[3].equals("1");
                    } catch (NumberFormatException ex) { return false; }
                    r.terminal = terminal;
                    var world = SignalNetwork.level(player.serverLevel());
                    long route = world.routeAt(machine.getBlockPos().asLong());
                    var input = resolve(world, r.from, terminal, route);
                    var output = resolve(world, r.to, terminal, route);
                    if (input == null || output == null || r.from == r.to || !source(input.kind()) || !destination(output.kind())
                            || !input.mayUse(player) || !output.mayUse(player)) return false;
                    rules[action] = r;
                }
            }
            default -> { return false; }
        }
        machine.setChanged();
        return true;
    }

    void measure(CompoundTag t) {
        t.putInt("Output", machine.output());
        t.putInt("Sensor", type);
        t.putInt("Radius", radius);
        t.putString("Entry", lastEntry);
        for (int i = 0; i < CHANNELS; i++) {
            var rule = rules[i];
            if (rule == null) continue;
            var channel = new CompoundTag();
            rule.save(channel);
            channel.remove("Terminal");
            channel.putInt("Value", rule.reading);
            channel.putBoolean("Online", rule.online);
            channel.putBoolean("High", rule.last == 15);
            t.put("Channel" + i, channel);
        }
    }

    void save(CompoundTag root) {
        CompoundTag t = new CompoundTag();
        t.putInt("Sensor", type);
        t.putInt("Radius", radius);
        t.putInt("Generation", generation);
        t.putLong("Pulse", pulseEnd);
        t.putString("Entry", lastEntry);
        for (int i = 0; i < CHANNELS; i++) if (rules[i] != null) {
            var channel = new CompoundTag();
            rules[i].save(channel);
            t.put("Channel" + i, channel);
        }
        root.put("Automation", t);
    }

    void load(CompoundTag root) {
        if (!root.contains("Automation")) return;
        var t = root.getCompound("Automation");
        type = t.getInt("Sensor");
        radius = t.getInt("Radius");
        generation = t.getInt("Generation");
        pulseEnd = t.getLong("Pulse");
        lastEntry = t.getString("Entry");
        for (int i = 0; i < CHANNELS; i++) if (t.contains("Channel" + i)) rules[i] = Rule.load(t.getCompound("Channel" + i));
    }
}
