package com.mcdev.signalworks;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

final class PythonValues {
    static final int MAX_ITEMS = 256;
    static final int MAX_STRING = 1024;
    static final int MAX_SIZE = 4096;
    static final Object NONE = PythonCode.Nothing.NONE;

    record Range(int start, int step, int count) { }
    record Cursor(Object source, int index) { }

    static int size(Object value) { return size(value, 0); }

    private static int size(Object value, int depth) {
        if (depth > 8) throw problem("object_nesting_limit");
        if (value instanceof String text) {
            if (text.length() > MAX_STRING) throw problem("string_limit");
            return text.length() + 1;
        }
        if (value instanceof Cursor cursor) return 1 + size(cursor.source, depth + 1);
        int cost = 1;
        if (value instanceof List<?> list) {
            if (list.size() > MAX_ITEMS) throw problem("list_limit");
            for (var item : list) {
                cost += size(item, depth + 1);
                if (cost > MAX_SIZE) throw problem("object_too_large");
            }
        }
        if (value instanceof Map<?, ?> map) {
            if (map.size() > MAX_ITEMS) throw problem("dictionary_limit");
            for (var entry : map.entrySet()) {
                cost += size(entry.getKey(), depth + 1) + size(entry.getValue(), depth + 1);
                if (cost > MAX_SIZE) throw problem("object_too_large");
            }
        }
        return cost;
    }

    static IllegalArgumentException problem(String text) { return new IllegalArgumentException(text); }

    static Number numeric(double n) {
        if (!Double.isFinite(n) || Math.abs(n) > 9_007_199_254_740_991L) throw problem("number_out_of_range");
        if ((long)n == n) return (long)n;
        return n;
    }

    static int integer(Object value) {
        double n = number(value);
        if ((int)n != n) throw problem("integer_required");
        return (int)n;
    }

    static double number(Object value) {
        if (value instanceof Number n) return n.doubleValue();
        if (value instanceof Boolean b) return b ? 1 : 0;
        throw problem("number_required");
    }

    static String string(Object o) {
        if (o instanceof String s) return s;
        throw problem("string_required");
    }

    static boolean truth(Object o) {
        if (o instanceof Boolean b) return b;
        if (o instanceof Number n) return n.doubleValue() != 0;
        return o != NONE && length(o) != 0;
    }

    static int length(Object o) {
        if (o instanceof List<?> a) return a.size();
        if (o instanceof String s) return s.length();
        if (o instanceof Map<?, ?> m) return m.size();
        if (o instanceof Range r) return r.count;
        throw problem("sequence_required");
    }

    static Object index(Object a, Object key) {
        if (a instanceof Map<?, ?> m) {
            if (!m.containsKey(key)) throw problem("missing_key " + display(key));
            return m.get(key);
        }
        int i = integer(key), n = length(a);
        if (i < 0) i += n;
        if (i < 0 || i >= n) throw problem("index_out_of_range");
        if (a instanceof List<?> list) return list.get(i);
        if (a instanceof Range r) return r.start + (long) i * r.step;
        if (a instanceof String s) return s.substring(i, i + 1);
        throw problem("not_indexable");
    }

    static String display(Object o) {
        if (o == NONE) return "None";
        if (o instanceof Boolean b) return b ? "True" : "False";
        if (o instanceof List<?> list) return list.stream().map(PythonValues::display).collect(Collectors.joining(", ", "[", "]"));
        if (o instanceof Map<?, ?> map) return map.entrySet().stream().map(e -> display(e.getKey()) + ": " + display(e.getValue())).collect(Collectors.joining(", ", "{", "}"));
        return String.valueOf(o);
    }

    static Object binary(String op, Object a, Object b) {
        if (op.equals("==") || op.equals("!=")) {
            boolean same = a instanceof Number x && b instanceof Number y ? x.doubleValue() == y.doubleValue() : Objects.equals(a, b);
            return op.equals("==") == same;
        }
        if (op.equals("in") || op.equals("not in")) {
            boolean has;
            if (b instanceof String s) has = s.contains(string(a));
            else if (b instanceof List<?> list) has = list.contains(a);
            else if (b instanceof Map<?, ?> map) has = map.containsKey(a);
            else if (b instanceof Range r) {
                long diff = (long)integer(a) - r.start;
                has = diff % r.step == 0 && diff / r.step >= 0 && diff / r.step < r.count;
            } else throw problem("sequence_required");
            return op.equals("in") == has;
        }
        if (op.equals("+") && a instanceof String s) return s + string(b);
        if (op.equals("+") && a instanceof List<?> list && b instanceof List<?> right) {
            var out = new ArrayList<Object>(list);
            out.addAll(right);
            return out;
        }
        if (op.equals("*") && a instanceof String s) {
            int times = Math.max(0, integer(b));
            if ((long)times * s.length() > MAX_STRING) throw problem("string_limit");
            return s.repeat(times);
        }
        if (a instanceof String left && b instanceof String right) return compare(op, left.compareTo(right));
        double x = number(a), y = number(b);
        if (y == 0 && (op.equals("/") || op.equals("//") || op.equals("%"))) throw problem("division_by_zero");
        return switch (op) {
            case "+" -> numeric(x + y);
            case "-" -> numeric(x - y);
            case "*" -> numeric(x * y);
            case "/" -> numeric(x / y);
            case "//" -> numeric(Math.floor(x / y));
            case "%" -> numeric(x - Math.floor(x / y) * y);
            case "**" -> numeric(Math.pow(x, y));
            default -> compare(op, Double.compare(x, y));
        };
    }

    private static boolean compare(String op, int order) {
        return switch (op) {
            case ">" -> order > 0;
            case ">=" -> order >= 0;
            case "<" -> order < 0;
            case "<=" -> order <= 0;
            default -> throw problem("unsupported_operator " + op);
        };
    }

    static void count(List<?> args, int min, int max) {
        if (args.size() < min || args.size() > max) throw problem("argument_count " + (min == max ? min : min + "–" + max));
    }

    static Object method(Object target, String name, List<Object> args) {
        if (target instanceof Map<?, ?> map) {
            if (name.equals("get")) {
                count(args, 1, 2);
                var value = map.get(args.getFirst());
                return value != null ? value : args.size() == 2 ? args.get(1) : NONE;
            }
            count(args, 0, 0);
            return switch (name) {
                case "items" -> map.entrySet().stream().map(e -> List.of(e.getKey(), e.getValue())).toList();
                case "keys" -> List.copyOf(map.keySet());
                case "values" -> List.copyOf(map.values());
                default -> throw problem("unknown_dictionary_method " + name);
            };
        }
        String text = string(target);
        int n = name.equals("startswith") || name.equals("endswith") ? 1 : 0;
        count(args, n, n);
        return switch (name) {
            case "startswith" -> text.startsWith(string(args.getFirst()));
            case "endswith" -> text.endsWith(string(args.getFirst()));
            case "strip" -> text.strip();
            case "upper" -> text.toUpperCase(java.util.Locale.ROOT);
            case "lower" -> text.toLowerCase(java.util.Locale.ROOT);
            default -> throw problem("unknown_string_method " + name);
        };
    }

    private static List<?> sequence(Object value) {
        if (value instanceof List<?> list) return list;
        if (value instanceof Map<?, ?> map) return List.copyOf(map.keySet());
        int n = length(value);
        if (n > MAX_ITEMS) throw problem("sequence_limit");
        var result = new ArrayList<Object>(n);
        for (int i = 0; i < n; i++) result.add(index(value, i));
        return result;
    }

    static Object builtin(String name, List<Object> args) {
        if (name.equals("range")) {
            count(args, 1, 3);
            int start = args.size() == 1 ? 0 : integer(args.getFirst());
            int stop = integer(args.get(args.size() == 1 ? 0 : 1));
            int step = args.size() == 3 ? integer(args.get(2)) : 1;
            if (step == 0) throw problem("zero_range_step");
            int count = (int)Math.max(0, Math.ceil(((double)stop - start) / step));
            if (count > 1_000_000) throw problem("range_limit");
            return new Range(start, step, count);
        }
        if (name.equals("min") || name.equals("max") || name.equals("sum")) {
            if (args.size() == 1) {
                if (args.getFirst() instanceof Range r && r.count > 0) {
                    double first = r.start, last = first + (r.count - 1.) * r.step;
                    return numeric(switch (name) {
                        case "sum" -> (first + last) * .5 * r.count;
                        case "min" -> Math.min(first, last);
                        default -> Math.max(first, last);
                    });
                }
                return aggregate(name, sequence(args.getFirst()));
            }
            return aggregate(name, args);
        }
        if (name.equals("zip")) {
            if (args.isEmpty()) return List.of();
            var columns = args.stream().map(PythonValues::sequence).toList();
            int rows = columns.stream().mapToInt(List::size).min().orElse(0);
            var zipped = new ArrayList<Object>(rows);
            for (int i = 0; i < rows; i++) {
                int row = i;
                zipped.add(columns.stream().map(col -> col.get(row)).toList());
            }
            return zipped;
        }
        if (name.equals("enumerate")) {
            count(args, 1, 2);
            var values = sequence(args.getFirst());
            long start = args.size() == 2 ? integer(args.get(1)) : 0;
            var items = new ArrayList<Object>(values.size());
            for (int i = 0; i < values.size(); i++) items.add(List.of(start + i, values.get(i)));
            return items;
        }
        count(args, 1, 1);
        var value = args.getFirst();
        return switch (name) {
            case "len" -> (long)length(value);
            case "str" -> display(value);
            case "bool" -> truth(value);
            case "int" -> value instanceof String s ? numeric(Long.parseLong(s.strip())) : numeric((long)number(value));
            case "float" -> numeric(value instanceof String s ? Double.parseDouble(s.strip()) : number(value));
            case "abs" -> numeric(Math.abs(number(value)));
            case "round" -> numeric(Math.rint(number(value)));
            case "all" -> sequence(value).stream().allMatch(PythonValues::truth);
            case "any" -> sequence(value).stream().anyMatch(PythonValues::truth);
            default -> throw problem("unknown_function " + name);
        };
    }

    private static Number aggregate(String name, List<?> values) {
        var stream = values.stream().mapToDouble(PythonValues::number);
        if (name.equals("sum")) return numeric(stream.sum());
        var result = name.equals("min") ? stream.min() : stream.max();
        if (result.isEmpty()) throw problem("empty_sequence");
        return numeric(result.getAsDouble());
    }

    static CompoundTag pack(Object value) {
        var tag = new CompoundTag();
        if (value instanceof String text) tag.putString("S", text);
        else if (value instanceof Number n) tag.putDouble("N", n.doubleValue());
        else if (value instanceof Boolean flag) tag.putBoolean("B", flag);
        else if (value instanceof Cursor cursor) {
            tag.put("C", pack(cursor.source));
            tag.putInt("I", cursor.index);
        } else if (value instanceof Range r) tag.putIntArray("R", new int[]{r.start, r.step, r.count});
        else if (value instanceof Collection<?> list) {
            var data = new ListTag();
            list.forEach(item -> data.add(pack(item)));
            tag.put("L", data);
        } else if (value instanceof Map<?, ?> map) {
            var data = new ListTag();
            map.forEach((key, item) -> { data.add(pack(key)); data.add(pack(item)); });
            tag.put("M", data);
        }
        return tag;
    }

    static Object unpack(CompoundTag tag) {
        if (tag.contains("S")) return tag.getString("S");
        if (tag.contains("N")) return numeric(tag.getDouble("N"));
        if (tag.contains("B")) return tag.getBoolean("B");
        if (tag.contains("C")) return new Cursor(unpack(tag.getCompound("C")), tag.getInt("I"));
        if (tag.contains("R")) {
            int[] range = tag.getIntArray("R");
            return new Range(range[0], range[1], range[2]);
        }
        if (tag.contains("L")) {
            var list = new ArrayList<Object>();
            for (var item : tag.getList("L", Tag.TAG_COMPOUND)) list.add(unpack((CompoundTag)item));
            return list;
        }
        if (tag.contains("M")) {
            var data = tag.getList("M", Tag.TAG_COMPOUND);
            Map<Object, Object> map = new LinkedHashMap<>();
            for (int i = 0; i < data.size(); i+=2) map.put(unpack(data.getCompound(i)), unpack(data.getCompound(i+1)));
            return map;
        }
        return NONE;
    }
}
