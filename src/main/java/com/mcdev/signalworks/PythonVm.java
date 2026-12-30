package com.mcdev.signalworks;

import static com.mcdev.signalworks.PythonValues.*;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

final class PythonVm {
    interface Host {
        Object call(String name, List<Object> args);
        void log(String message);
    }
    static final Object WAIT = new Object();
    static final int TICK_LIMIT = 96;
    private static final int MAX_FRAME = 20;
    private static final int MEMORY = 16384;
    private final PythonCode script;
    private final List<Frame> frames = new ArrayList<>();
    private final List<Object> stack = new ArrayList<>();
    private int pc, instructions, memory;
    private String failure = "";

    private static final class Frame {
        int resume, bottom;
        Map<String, Object> locals = new LinkedHashMap<>();
    }

    PythonVm(PythonCode script) {
        this.script = script;
        frames.add(new Frame());
    }

    boolean finished() { return !failure.isEmpty() || pc >= script.code.size(); }
    int line() { return pc < script.code.size() ? script.code.get(pc).line() : 0; }
    String failure() { return failure; }

    private Object pop() {
        Object o = stack.removeLast();
        memory -= size(o);
        return o;
    }

    private void push(Object o) {
        memory += size(o);
        if (memory > MEMORY || stack.size() >= 256) throw problem("memory_limit");
        stack.add(o);
    }

    private List<Object> take(int n) {
        var items = new ArrayList<>(stack.subList(stack.size() - n, stack.size()));
        for (int i = 0; i < n; i++) pop();
        return items;
    }

    private void set(String name, Object value) {
        var vars = frames.getLast().locals;
        Object old = vars.put(name, value);
        memory += size(value) - (old == null ? 0 : size(old));
        if (vars.size() > 128 || memory > MEMORY) throw problem("memory_limit");
    }

    private void unpackNames(List<?> names, Object sequence) {
        if (names.size() != length(sequence)) throw problem("wrong_unpack_size");
        if (sequence instanceof Map<?, ?> map) sequence = List.copyOf(map.keySet());
        for (int i = 0; i < names.size(); i++) set((String)names.get(i), index(sequence, i));
    }

    int tick(Host host) {
        int executed = 0, current = 0;
        try {
            while (!finished() && executed < TICK_LIMIT) {
                current = line();
                var ins = script.code.get(pc++);
                executed++;
                if (++instructions > 100_000) throw problem("no_action_limit");
                var param = ins.parameter();
                switch (ins.op()) {
                    case CONST -> push(param);
                    case GET -> {
                        var value = frames.getLast().locals.getOrDefault((String)param, frames.getFirst().locals.get(param));
                        if (value == null) throw problem("undefined_name " + param);
                        push(value);
                    }
                    case SET -> set((String)param, pop());
                    case UNPACK -> unpackNames((List<?>)param, pop());
                    case METHOD -> {
                        var call = (PythonCode.Call)param;
                        var args = take(call.count());
                        push(method(pop(), call.name(), args));
                    }
                    case POP -> pop();
                    case NEG -> {
                        Object value = pop();
                        if ("not".equals(param)) push(!truth(value));
                        else push(numeric(("-".equals(param) ? -1 : 1) * number(value)));
                    }
                    case BINARY -> {
                        var right = pop();
                        push(binary((String)param, pop(), right));
                    }
                    case INDEX -> { var key = pop(); push(index(pop(), key)); }
                    case LIST -> push(take((int)param));
                    case DICT -> {
                        var values = take((int)param * 2);
                        var map = new LinkedHashMap<Object, Object>();
                        for (int i = 0; i < values.size(); i += 2) {
                            Object key = values.get(i);
                            if (!(key instanceof String || key instanceof Number)) throw problem("use_string_or_number_keys");
                            map.put(key, values.get(i + 1));
                        }
                        push(map);
                    }
                    case JUMP -> pc = (int)param;
                    case FALSE -> { if (!truth(pop())) pc = (int)param; }
                    case AND, OR -> {
                        if (truth(stack.getLast()) == (ins.op() == PythonCode.Op.OR)) pc = (int)param;
                        else pop();
                    }
                    case CALL -> {
                        var call = (PythonCode.Call)param;
                        var name = call.name();
                        var args = take(call.count());
                        if (script.functions.containsKey(name)) {
                            var func = script.functions.get(name);
                            count(args, func.args().size(), func.args().size());
                            if (frames.size() >= MAX_FRAME) throw problem("call_depth_limit");
                            var frame = new Frame();
                            frame.resume = pc;
                            frame.bottom = stack.size();
                            frames.add(frame);
                            for (int i = 0; i < args.size(); i++) set(func.args().get(i), args.get(i));
                            pc = func.entry();
                        } else if (name.equals("print")) {
                            String text = args.stream().map(PythonValues::display).collect(java.util.stream.Collectors.joining(" "));
                            host.log(text);
                            push(NONE);
                            return executed;
                        } else if (PythonCode.BUILTINS.contains(name)) push(builtin(name, args));
                        else {
                            Object value = host.call(name, args);
                            if (value == WAIT) {
                                args.forEach(this::push);
                                pc--;
                                instructions = 0;
                                return executed;
                            }
                            push(value);
                            if (RobotPython.ACTIONS.contains(name)) {
                                instructions = 0;
                                return executed;
                            }
                        }
                    }
                    case RET -> {
                        var result = pop();
                        var frame = frames.removeLast();
                        frame.locals.values().forEach(value -> memory -= size(value));
                        while (stack.size() > frame.bottom) pop();
                        pc = frame.resume;
                        push(result);
                    }
                    case ITER -> {
                        var iterable = pop();
                        if (iterable instanceof Map<?, ?> map) iterable = List.copyOf(map.keySet());
                        length(iterable);
                        push(new Cursor(iterable, 0));
                    }
                    case NEXT -> {
                        var step = (PythonCode.Next)param;
                        var cursor = (Cursor)stack.getLast();
                        if (cursor.index() >= length(cursor.source())) pc = step.exit();
                        else {
                            var item = index(cursor.source(), cursor.index());
                            if (step.names().size() == 1) set(step.names().getFirst(), item);
                            else unpackNames(step.names(), item);
                            stack.set(stack.size() - 1, new Cursor(cursor.source(), cursor.index() + 1));
                        }
                    }
                }
            }
        } catch (RuntimeException ex) {
            failure = "L" + current + " · " + MachineEntity.limit(String.valueOf(ex.getMessage()), 150);
        }
        return executed;
    }

    CompoundTag checkpoint() {
        var tag = new CompoundTag();
        tag.putInt("PC", pc);
        tag.putInt("Instructions", instructions);
        tag.put("Stack", pack(stack));
        var data = new ListTag();
        for (var frame : frames) {
            var value = new CompoundTag();
            value.putInt("Resume", frame.resume);
            value.putInt("Bottom", frame.bottom);
            value.put("Vars", pack(frame.locals));
            data.add(value);
        }
        tag.put("Frames", data);
        return tag;
    }

    void restore(CompoundTag tag) {
        pc = tag.getInt("PC");
        instructions = tag.getInt("Instructions");
        frames.clear();
        stack.clear();
        memory = 0;
        for (var raw : tag.getList("Frames", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag)raw;
            var frame = new Frame();
            frame.resume = entry.getInt("Resume");
            frame.bottom = entry.getInt("Bottom");
            frames.add(frame);
            ((Map<?, ?>)unpack(entry.getCompound("Vars"))).forEach((key, value) -> set((String)key, value));
        }
        for (var value : (List<?>)unpack(tag.getCompound("Stack"))) push(value);
    }
}
