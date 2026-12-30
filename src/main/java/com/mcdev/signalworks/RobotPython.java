package com.mcdev.signalworks;

import static com.mcdev.signalworks.PythonValues.*;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;

final class RobotPython implements PythonVm.Host {
    static final Set<String> ACTIONS = Set.of("robot.go_to", "robot.goto", "robot.move", "robot.forward", "robot.back", "robot.turn_left",
            "robot.turn_right", "robot.mine", "robot.dig", "robot.place", "robot.attack", "robot.take", "robot.deposit", "robot.return_home",
            "robot.equip", "robot.unequip", "robot.wait", "robot.sleep", "robot.send_message", "network.send", "network.redstone", "network.furnace", "robot.collect");
    static final Set<String> API;
    static {
        var methods = new HashSet<>(ACTIONS);
        methods.addAll(List.of("robot.position", "robot.battery", "robot.health", "robot.signal", "robot.inspect", "robot.count",
                "robot.direction", "robot.home", "robot.inventory", "robot.equipment", "robot.energy", "network.status", "network.connected"));
        API = Set.copyOf(methods);
    }

    private final RobotEntity bot;
    private final ArrayDeque<String> console = new ArrayDeque<>();
    private String source = "", executing = "", failure = "";
    private UUID terminal;
    private PythonVm vm;
    private boolean paused;
    private Direction facing = Direction.NORTH;
    private int sleep, actionTicks, nextMessage;
    private BlockPos target;

    RobotPython(RobotEntity bot) { this.bot = bot; }
    String source() { return source; }
    String failure() { return failure; }
    boolean paused() { return paused; }
    int line() { return vm == null ? 0 : vm.line(); }
    String log() { return String.join("\n", console); }
    boolean running() { return vm != null && !vm.finished() && bot.job.mode() == RobotJob.Mode.PROGRAM; }

    @Override public void log(String text) {
        while (console.size() >= 8) console.removeFirst();
        console.addLast(MachineEntity.limit(text.replace('\n', ' ').replace('\r', ' '), 100));
    }

    String launch(String program, UUID address, boolean run) {
        try {
            var code = PythonCode.compile(program);
            source = program;
            failure = "";
            if (!run) return "";
            bot.job.stop("idle");
            executing = program;
            terminal = address;
            vm = new PythonVm(code);
            paused = false;
            target = null;
            sleep = actionTicks = 0;
            facing = bot.getDirection();
            console.clear();
            bot.job.start(RobotJob.Mode.PROGRAM, bot.blockPosition(), bot.blockPosition(), "");
            return "";
        } catch (IllegalArgumentException ex) {
            return MachineEntity.limit(ex.getMessage(), 150);
        }
    }

    void pause(boolean value) {
        if (!running()) return;
        paused = value;
        bot.actions.reset();
        bot.status(value ? "paused" : "program");
        if (bot.level() instanceof ServerLevel level) SignalNetwork.level(level).keepRobot(bot, !value);
    }

    void tick() {
        if (vm == null) { bot.job.stop("error"); return; }
        if (paused) { bot.status("paused"); return; }
        if (sleep > 0) { sleep--; return; }
        bot.status("program");
        vm.tick(this);
        if (vm.finished()) {
            failure = vm.failure();
            bot.job.stop(failure.isEmpty() ? "done" : "error");
        }
    }

    private static List<Long> coordinates(BlockPos p) {
        return List.of((long)p.getX(), (long)p.getY(), (long)p.getZ());
    }

    private BlockPos absolute(List<Object> args) {
        count(args, 3, 3);
        return new BlockPos(integer(args.get(0)), integer(args.get(1)), integer(args.get(2)));
    }

    private BlockPos point(List<Object> args) {
        var origin = bot.blockPosition();
        if (args.isEmpty()) return origin.relative(facing);
        if (args.size() == 3) return absolute(args);
        count(args, 1, 1);
        String side = string(args.getFirst());
        if (side.equals("front_up")) return origin.relative(facing).above();
        if (side.equals("front_down")) return origin.relative(facing).below();
        return origin.relative(switch (side) {
            case "front" -> facing;
            case "back" -> facing.getOpposite();
            case "left" -> facing.getCounterClockWise();
            case "right" -> facing.getClockWise();
            case "up" -> Direction.UP;
            case "down" -> Direction.DOWN;
            case "north", "south", "west", "east" -> Direction.byName(side);
            default -> throw problem("unknown_direction");
        });
    }

    private static Item item(Object id) {
        var found = RobotJob.parseItem(string(id));
        if (found == null) throw problem("unknown_item " + display(id));
        return found;
    }

    private Object query(String name, List<Object> args, ServerLevel level) {
        if (name.equals("robot.inspect")) {
            var p = point(args);
            if (p.distSqr(bot.blockPosition()) > 16 * 16 || !level.hasChunkAt(p)) return NONE;
            return BuiltInRegistries.BLOCK.getKey(level.getBlockState(p).getBlock()).toString();
        }
        if (name.equals("robot.count")) {
            count(args, 1, 1);
            var wanted = item(args.getFirst());
            long total = 0;
            for (int i = 0; i < bot.cargo.getSlots(); i++) {
                var stack = bot.cargo.getStackInSlot(i);
                if (stack.is(wanted)) total += stack.getCount();
            }
            return total;
        }
        if (name.equals("network.status")) return network(name, args, level);
        count(args, 0, 0);
        return switch (name) {
            case "robot.position" -> coordinates(bot.blockPosition());
            case "robot.home" -> coordinates(bot.dock() == null ? bot.job.home : bot.dock());
            case "robot.battery" -> (long)bot.percent();
            case "robot.energy" -> (long)bot.energy();
            case "robot.direction" -> facing.getName();
            case "robot.health" -> numeric(bot.getHealth());
            case "robot.signal" -> (long)bot.signal();
            case "network.connected" -> bot.linked();
            case "robot.equipment" -> {
                var equipment = new java.util.LinkedHashMap<String, String>();
                for (var slot : RobotEntity.EQUIPMENT) {
                    var held = bot.getItemBySlot(slot);
                    if (!held.isEmpty()) equipment.put(slot.getName(), BuiltInRegistries.ITEM.getKey(held.getItem()).toString());
                }
                yield equipment;
            }
            case "robot.inventory" -> {
                Map<String, Long> inventory = new java.util.LinkedHashMap<>();
                for (int i = 0; i < bot.cargo.getSlots(); i++) {
                    var stack = bot.cargo.getStackInSlot(i);
                    if (!stack.isEmpty()) inventory.merge(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), (long)stack.getCount(), Long::sum);
                }
                yield inventory;
            }
            default -> throw problem("unknown_query");
        };
    }

    @Override public Object call(String name, List<Object> args) {
        var level = (ServerLevel)bot.level();
        if (!ACTIONS.contains(name)) return query(name, args, level);
        if (name.startsWith("network.") || name.equals("robot.send_message")) return network(name, args, level);
        switch (name) {
            case "robot.wait", "robot.sleep" -> {
                count(args, 1, 1);
                sleep = Math.clamp((int)Math.round(number(args.getFirst()) * 20), 0, 72_000);
                return NONE;
            }
            case "robot.turn_left", "robot.turn_right" -> {
                count(args, 0, 0);
                facing = name.equals("robot.turn_left") ? facing.getCounterClockWise() : facing.getClockWise();
                bot.setYRot(facing.toYRot());
                bot.setYHeadRot(facing.toYRot());
                return NONE;
            }
            case "robot.equip", "robot.unequip" -> {
                boolean takeOff = name.equals("robot.unequip");
                int key = takeOff ? 0 : 1;
                count(args, key, key + 1);
                String id = args.size() > key ? string(args.get(key)) : EquipmentSlot.MAINHAND.getName();
                for (var slot : RobotEntity.EQUIPMENT)
                    if (slot.getName().equals(id)) return bot.actions.equip(slot, takeOff ? null : item(args.getFirst()));
                throw problem("unknown_equipment_slot");
            }
            case "robot.collect" -> {
                count(args, 0, 0);
                bot.actions.collect(level, bot.blockPosition());
                return NONE;
            }
            case "robot.attack" -> {
                count(args, 0, 1);
                boolean found = bot.job.fight(level, bot.blockPosition(), args.isEmpty() ? 8 : Math.clamp(integer(args.getFirst()), 1, 16));
                if (found) sleep = 12;
                return found;
            }
        }
        boolean place = name.equals("robot.place");
        boolean storage = name.equals("robot.take") || name.equals("robot.deposit");
        if (place) count(args, 1, 4);
        if (storage) count(args, 3, 5);
        if (target == null) {
            var origin = bot.blockPosition();
            target = switch (name) {
                case "robot.return_home" -> bot.dock() == null ? bot.job.home : bot.dock();
                case "robot.forward", "robot.back" -> {
                    count(args, 0, 1);
                    int n = args.isEmpty() ? 1 : integer(args.getFirst());
                    yield origin.relative(name.equals("robot.back") ? facing.getOpposite() : facing, n);
                }
                case "robot.move" -> origin.offset(absolute(args));
                case "robot.take", "robot.deposit" -> absolute(args.subList(0, 3));
                case "robot.place" -> point(args.subList(1, args.size()));
                case "robot.mine", "robot.dig" -> point(args);
                default -> absolute(args);
            };
            if (target.distSqr(origin) > 2048 * 2048 || level.isOutsideBuildHeight(target)
                    || !level.getWorldBorder().isWithinBounds(target)) throw problem("point_outside_working_area");
        }
        if (++actionTicks > 12000) {
            bot.actions.reset();
            return complete(false);
        }
        if (storage) {
            if (!bot.actions.approach(target, 2.8)) return PythonVm.WAIT;
            Item filter = args.size() < 4 || args.get(3) == NONE ? null : item(args.get(3));
            int amount = args.size() == 5 ? Math.clamp(integer(args.get(4)), 1, 64) : 64;
            return complete((long)bot.actions.transfer(level, target, name.equals("robot.deposit"), filter, amount));
        }
        if (name.equals("robot.dig") || name.equals("robot.mine") || place) {
            RobotActions.Outcome result;
            if (place) {
                if (!(item(args.getFirst()) instanceof BlockItem block)) throw problem("place_requires_a_block_item");
                result = bot.actions.place(level, target, block.getBlock().defaultBlockState());
            } else result = bot.actions.mine(level, target);
            if (result == RobotActions.Outcome.WAIT && !"material".equals(bot.status()) && !"tool".equals(bot.status())) return PythonVm.WAIT;
            sleep = 2;
            return complete(result == RobotActions.Outcome.DONE);
        }
        double reach = name.equals("robot.return_home") ? 1.65 : .55;
        return bot.actions.approach(target, reach) ? complete(true) : PythonVm.WAIT;
    }

    private Object complete(Object value) {
        target = null;
        actionTicks = 0;
        return value;
    }

    private Object network(String name, List<Object> args, ServerLevel level) {
        var world = SignalNetwork.level(level);
        if (name.equals("network.send") || name.equals("robot.send_message")) {
            count(args, 1, 1);
            if (bot.tickCount < nextMessage) return false;
            nextMessage = bot.tickCount + 40;
            world.message(bot.route(), new SignalPackets.Message(MachineEntity.limit(bot.label(), 16),
                    MachineEntity.limit(display(args.getFirst()).replace('§', ' '), 256)), level.getServer().getTickCount());
            return true;
        }
        int expected = name.equals("network.status") ? 3 : 4;
        count(args, expected, expected);
        long pos = absolute(args.subList(0, 3)).asLong();
        var machine = world.machine(pos);
        var part = world.index.at(pos);
        if (machine == null || part == null || !machine.powered() || world.routeAt(pos) != bot.route()
                || terminal == null || !MailStore.of(level.getServer()).paired(terminal, SignalNetwork.binding(world, part))
                || machine.owner() != null && !machine.owner().equals(bot.owner())) return NONE;
        if (name.equals("network.redstone") && machine.kind().controller()) {
            machine.setOutput(Math.clamp(integer(args.get(3)), 0, 15));
            return true;
        }
        if (name.equals("network.furnace") && machine.kind().furnace()) return machine.furnace().configure(0, truth(args.get(3)) ? 1 : 0, "");
        if (!name.equals("network.status")) return false;
        var furnace = machine.furnace();
        return Map.of("type", machine.kind().id, "voltage", numeric(machine.supply().voltage()), "watts", numeric(machine.supply().watts()),
                "output", (long)machine.output(), "progress", furnace == null ? 0L : (long)furnace.progress(),
                "products", furnace == null ? 0L : (long)furnace.count(true));
    }

    void save(CompoundTag root) {
        if (source.isEmpty()) return;
        var tag = new CompoundTag();
        tag.putString("Code", source);
        if (terminal != null) tag.putUUID("Terminal", terminal);
        tag.putString("Direction", facing.getName());
        tag.putString("Log", log());
        if (!failure.isEmpty()) tag.putString("Diagnostic", failure);
        tag.putBoolean("Paused", paused);
        tag.putInt("Sleep", sleep);
        tag.putInt("ActionTicks", actionTicks);
        if (target != null) tag.putLong("Target", target.asLong());
        if (vm != null && !vm.finished() && bot.job.hasProgram()) {
            tag.put("VM", vm.checkpoint());
            if (!source.equals(executing)) tag.putString("Executing", executing);
        }
        root.put("Python", tag);
    }

    void load(CompoundTag root) {
        if (!root.contains("Python")) return;
        var tag = root.getCompound("Python");
        source = tag.getString("Code");
        failure = tag.getString("Diagnostic");
        if (tag.hasUUID("Terminal")) terminal = tag.getUUID("Terminal");
        facing = Direction.byName(tag.getString("Direction"));
        if (facing == null) facing = Direction.NORTH;
        if (!tag.getString("Log").isEmpty()) for (String line : tag.getString("Log").split("\n")) log(line);
        paused = tag.getBoolean("Paused");
        sleep = tag.getInt("Sleep");
        actionTicks = tag.getInt("ActionTicks");
        if (tag.contains("Target")) target = BlockPos.of(tag.getLong("Target"));
        if (tag.contains("VM")) {
            try {
                executing = tag.contains("Executing") ? tag.getString("Executing") : source;
                vm = new PythonVm(PythonCode.compile(executing));
                vm.restore(tag.getCompound("VM"));
            } catch (IllegalArgumentException ex) {
                vm = null;
                failure = MachineEntity.limit(ex.getMessage(), 150);
            }
        }
    }
}
