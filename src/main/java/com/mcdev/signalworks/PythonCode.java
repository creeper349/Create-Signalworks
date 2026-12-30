package com.mcdev.signalworks;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class PythonCode {
    static final int MAX_SOURCE = 8192;
    static final int MAX_LINES = 256;
    static final Set<String> BUILTINS = Set.of("range", "len", "int", "float", "str", "bool", "min", "max", "abs", "round", "print", "sum", "enumerate", "zip", "all", "any");
    private static final Set<String> METHODS = Set.of("items", "keys", "values", "get", "startswith", "endswith", "lower", "upper", "strip");
    enum Op { CONST, GET, SET, UNPACK, POP, NEG, BINARY, INDEX, METHOD, LIST, DICT, JUMP, FALSE, AND, OR, CALL, RET, ITER, NEXT }
    enum Nothing { NONE }
    record Instruction(int line, Op op, Object parameter) { }
    record Function(List<String> args, int entry) { }
    record Call(String name, int count) { }
    record Next(List<String> names, int exit) { }
    record Line(int number, int indent, List<String> tokens) { }
    private record Loop(int start, List<Integer> ends) { }
    final List<Instruction> code = new ArrayList<>();
    final Map<String, Function> functions = new HashMap<>();
    private final List<Line> lines = new ArrayList<>();
    private int row, number, cursor;
    private List<String> tokens;
    private boolean function;
    private Loop loop;

    static PythonCode compile(String input) {
        var program = new PythonCode();
        if (input.length() > MAX_SOURCE) throw error(1, "source_too_long");
        String[] source = input.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        if (source.length > MAX_LINES) throw error(MAX_LINES, "too_many_lines");
        for (int i = 0; i < source.length; i++) program.lex(source[i].replace("\t", "    "), i + 1);
        if (program.lines.isEmpty()) throw error(1, "empty_program");
        program.block(0, 0);
        for (var entry : program.code) {
            if (entry.op() == Op.CALL) {
                var call = (Call) entry.parameter;
                if (!BUILTINS.contains(call.name) && !program.functions.containsKey(call.name) && !RobotPython.API.contains(call.name))
                    throw error(entry.line, "unknown_function " + call.name);
            }
        }
        program.lines.clear();
        program.tokens = null;
        return program;
    }

    private void lex(String s, int line) {
        var words = new ArrayList<String>();
        int indent = 0;
        while (indent < s.length() && s.charAt(indent) == ' ') indent++;
        if (indent > 64) throw error(line, "excessive_indentation");
        for (int i = indent; i < s.length();) {
            char c = s.charAt(i++);
            if (Character.isWhitespace(c)) continue;
            if (c == '#') break;
            if (words.size() >= 160) throw error(line, "line_too_complex");
            int start = i - 1;
            if (c == '\'' || c == '"') {
                StringBuilder literal = new StringBuilder("\"");
                while (i < s.length() && s.charAt(i) != c) {
                    char ch = s.charAt(i++);
                    if (ch == '\\' && i < s.length()) {
                        ch = switch (s.charAt(i++)) {
                            case 'n' -> '\n';
                            case 't' -> '\t';
                            case '\\' -> '\\';
                            case '"' -> '"';
                            case '\'' -> '\'';
                            default -> throw error(line, "unsupported_escape");
                        };
                    }
                    literal.append(ch);
                }
                if (i == s.length()) throw error(line, "unterminated_string");
                i++;
                words.add(literal.toString());
                continue;
            }
            if (Character.isLetter(c) || c == '_') {
                while (i < s.length() && (Character.isLetterOrDigit(s.charAt(i)) || s.charAt(i) == '_')) i++;
                if (i - start > 64) throw error(line, "identifier_too_long");
            } else if (Character.isDigit(c)) {
                while (i < s.length() && (Character.isDigit(s.charAt(i)) || s.charAt(i) == '.')) i++;
            } else if (i < s.length() && Set.of("==", "!=", "<=", ">=", "//", "+=", "-=", "*=", "/=", "%=", "**").contains(s.substring(start, i + 1))) {
                i++;
            } else if ("-+*/%=()[]{}:,<>.".indexOf(c) < 0) throw error(line, "invalid_character " + c);
            words.add(s.substring(start, i));
        }
        if (!words.isEmpty()) lines.add(new Line(line, indent, words));
    }

    private int emit(Op operation, Object data) {
        code.add(new Instruction(number, operation, data));
        return code.size() - 1;
    }

    private void patch(int jump) {
        var op = code.get(jump);
        code.set(jump, new Instruction(op.line, op.op, code.size()));
    }

    private boolean atEnd() { return cursor >= tokens.size(); }
    private String peek() { return atEnd() ? "" : tokens.get(cursor); }
    private String take() {
        if (atEnd()) throw error(number, "unexpected_end_of_line");
        return tokens.get(cursor++);
    }
    private boolean accept(String s) {
        if (!peek().equals(s)) return false;
        cursor++;
        return true;
    }
    private void expect(String s) { if (!accept(s)) throw error(number, "expected " + s); }
    private void end() { if (!atEnd()) throw error(number, "unexpected " + peek()); }
    private String name() {
        String s = take();
        if (!(Character.isLetter(s.charAt(0)) || s.charAt(0) == '_') || s.startsWith("__"))
            throw error(number, "expected_a_name");
        return s;
    }

    private void readLine() {
        Line next = lines.get(row++);
        tokens = next.tokens;
        number = next.number;
        cursor = 0;
    }

    private void body(int indent, int depth) {
        expect(":");
        end();
        if (row >= lines.size() || lines.get(row).indent <= indent) throw error(number, "indented_block_required");
        block(lines.get(row).indent, depth + 1);
    }

    private void block(int indent, int depth) {
        if (depth > 16) throw error(number, "nesting_limit");
        while (row < lines.size()) {
            var next = lines.get(row);
            if (next.indent < indent) break;
            if (next.indent > indent) throw error(next.number, "unexpected_indent");
            readLine();
            if (accept("if")) {
                List<Integer> ends = new ArrayList<>();
                while (true) {
                    expression(0);
                    int skip = emit(Op.FALSE, 0);
                    body(indent, depth);
                    if (row == lines.size() || lines.get(row).indent != indent ||
                            !Set.of("elif", "else").contains(lines.get(row).tokens.getFirst())) {
                        patch(skip);
                        break;
                    }
                    ends.add(emit(Op.JUMP, 0));
                    patch(skip);
                    readLine();
                    if (accept("elif")) continue;
                    expect("else");
                    body(indent, depth);
                    break;
                }
                ends.forEach(this::patch);
            } else if (peek().equals("for") || peek().equals("while")) {
                Loop outer = loop;
                boolean each = take().equals("for");
                var names = new ArrayList<String>();
                if (each) {
                    do names.add(name()); while (accept(","));
                    expect("in");
                    expression(0);
                    emit(Op.ITER, null);
                }
                int start = code.size();
                if (!each) expression(0);
                int done = emit(each ? Op.NEXT : Op.FALSE, 0);
                loop = new Loop(start, new ArrayList<>());
                body(indent, depth);
                emit(Op.JUMP, start);
                if (each) {
                    code.set(done, new Instruction(code.get(done).line, Op.NEXT, new Next(names, code.size())));
                    loop.ends.forEach(this::patch);
                    emit(Op.POP, null);
                } else {
                    patch(done);
                    loop.ends.forEach(this::patch);
                }
                loop = outer;
            } else if (accept("def")) {
                if (depth != 0) throw error(number, "functions_belong_at_top_level");
                String id = name();
                if (functions.containsKey(id) || BUILTINS.contains(id)) throw error(number, "duplicate_function");
                expect("(");
                List<String> args = new ArrayList<>();
                if (!accept(")")) {
                    do args.add(name()); while (accept(","));
                    expect(")");
                }
                if (args.size() > 16 || new HashSet<>(args).size() != args.size()) throw error(number, "invalid_parameters");
                int skip = emit(Op.JUMP, 0);
                functions.put(id, new Function(args, code.size()));
                function = true;
                body(indent, depth);
                function = false;
                emit(Op.CONST, Nothing.NONE);
                emit(Op.RET, null);
                patch(skip);
            } else {
                simple();
                end();
            }
        }
    }

    private void simple() {
        if (accept("pass")) return;
        if (accept("from")) {
            expect("signalworks");
            expect("import");
            do {
                if (!Set.of("robot", "network").contains(take())) throw error(number, "unknown_module");
            } while (accept(","));
        } else if (accept("import")) {
            if (!Set.of("robot", "network").contains(take())) throw error(number, "available_modules");
        } else if (accept("return")) {
            if (!function) throw error(number, "return_outside_function");
            if (atEnd()) emit(Op.CONST, Nothing.NONE);
            else expression(0);
            emit(Op.RET, null);
        } else if (peek().equals("break") || peek().equals("continue")) {
            if (loop == null) throw error(number, "outside_loop");
            if (take().equals("break")) loop.ends.add(emit(Op.JUMP, 0));
            else emit(Op.JUMP, loop.start);
        } else if (tokens.size() >= 3 && Set.of("=", "+=", "-=", "*=", "/=", "%=", ",").contains(tokens.get(1))) {
            var names = new ArrayList<String>();
            do names.add(name()); while (accept(","));
            String action = take();
            if (!"=".equals(action)) {
                if (names.size() != 1) throw error(number, "expected_equals");
                emit(Op.GET, names.getFirst());
                expression(0);
                emit(Op.BINARY, action.substring(0, 1));
            } else expression(0);
            if (names.size() == 1) emit(Op.SET, names.getFirst());
            else emit(Op.UNPACK, names);
        } else {
            expression(0);
            emit(Op.POP, null);
        }
    }

    private static int precedence(String s) {
        return switch (s) {
            case "or" -> 1;
            case "and" -> 2;
            case "==", "!=", ">", "<", ">=", "<=", "in", "not" -> 4;
            case "+", "-" -> 5;
            case "*", "/", "//", "%" -> 6;
            case "**" -> 8;
            default -> -1;
        };
    }

    private void expression(int min) {
        if (accept("not")) {
            expression(3);
            emit(Op.NEG, "not");
        } else if (peek().equals("-") || peek().equals("+")) {
            String op = take();
            expression(7);
            emit(Op.NEG, op);
        } else atom();
        while (true) {
            if (accept("[")) {
                expression(0);
                expect("]");
                emit(Op.INDEX, null);
            } else if (accept(".")) {
                String method = name();
                if (!METHODS.contains(method)) throw error(number, "unknown_method " + method);
                expect("(");
                emit(Op.METHOD, new Call(method, sequence(")", false)));
            } else break;
        }
        while (precedence(peek()) >= min) {
            String op = take();
            int priority = precedence(op);
            if (op.equals("and") || op.equals("or")) {
                int skip = emit(op.equals("and") ? Op.AND : Op.OR, 0);
                expression(priority + 1);
                patch(skip);
            } else {
                if (op.equals("not")) { expect("in"); op = "not in"; }
                expression(op.equals("**") ? priority : priority + 1);
                emit(Op.BINARY, op);
                if (priority == 4 && precedence(peek()) == 4) throw error(number, "chained_comparisons");
            }
        }
    }

    private int sequence(String terminator, boolean pairs) {
        int n = 0;
        if (!accept(terminator)) {
            do {
                expression(0);
                if (pairs) { expect(":"); expression(0); }
                n++;
            } while (accept(",") && !peek().equals(terminator));
            expect(terminator);
        }
        return n;
    }

    private void atom() {
        if (accept("(")) {
            if (accept(")")) { emit(Op.LIST, 0); return; }
            expression(0);
            if (accept(",")) emit(Op.LIST, 1 + sequence(")", false));
            else expect(")");
        } else if (accept("[")) emit(Op.LIST, sequence("]", false));
        else if (accept("{")) emit(Op.DICT, sequence("}", true));
        else if (accept("True")) emit(Op.CONST, true);
        else if (accept("False")) emit(Op.CONST, false);
        else if (accept("None")) emit(Op.CONST, Nothing.NONE);
        else if (peek().startsWith("\"")) emit(Op.CONST, take().substring(1));
        else if (!atEnd() && Character.isDigit(peek().charAt(0))) {
            try { emit(Op.CONST, PythonValues.numeric(Double.parseDouble(take()))); }
            catch (IllegalArgumentException e) { throw error(number, "invalid_number"); }
        } else {
            String id = name();
            if ((id.equals("robot") || id.equals("network")) && accept(".")) id += "." + name();
            if (accept("(")) emit(Op.CALL, new Call(id, sequence(")", false)));
            else emit(Op.GET, id);
        }
    }

    static IllegalArgumentException error(int line, String text) {
        return new IllegalArgumentException("L" + line + " · " + text);
    }
}
