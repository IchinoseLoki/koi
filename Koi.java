import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Consumer;
import java.util.regex.*;

/** Koi: an integer language compiled directly to stack instructions. Requires Java 17+. */
public final class Koi {
    enum Op {
        CONST, GET, SET, PRINT, ADD, SUB, MUL, DIV, MOD, NEG,
        LT, LE, GT, GE, EQ, NE, JZ, JMP, HALT
    }
    record Token(String text, int line, int column) {
        Fail error(String message) { return new Fail(line + ":" + column + "  " + message); }
    }
    static final class Fail extends RuntimeException {
        private static final long serialVersionUID = 1L;
        Fail(String msg) { super(msg); }
    }
    record Ins(Op op, long value, Token source) {
        String label() {
            return switch (op) {
                case GET, SET -> op + " " + source.text + "@" + value;
                case JZ, JMP, CONST -> op + " " + value;
                default -> op.toString();
            };
        }
    }
    record Program(List<Ins> code, int slots) {
        String listing(int pc) {
            Ins ins = code.get(pc);
            return String.format(Locale.ROOT, "%04d  L%-3d  %s", pc, ins.source.line, ins.label());
        }
    }

    private static final Pattern TOKEN = Pattern.compile(
        "[ \\t]+|\\n|//[^\\n]*|[A-Za-z_][A-Za-z0-9_]*|[0-9]+|==|!=|<=|>=|[-+*/%(){};=<>]");
    static List<Token> lex(String source) {
        String s = source.replace("\r\n", "\n").replace('\r', '\n');
        List<Token> result = new ArrayList<>();
        int line = 1, column = 1;
        Matcher scanner = TOKEN.matcher(s);
        for (int pos = 0; pos < s.length();) {
            scanner.region(pos, s.length());
            if (!scanner.lookingAt())
                throw new Token("", line, column).error("unexpected character '" + s.charAt(pos) + "'");
            String text = scanner.group();
            if (text.equals("\n")) {
                ++line;
                column = 1;
            } else {
                if (!text.isBlank() && !text.startsWith("//"))
                    result.add(new Token(text, line, column));
                column += text.length();
            }
            pos = scanner.end();
        }
        result.add(new Token("<end>", line, column));
        return result;
    }

    private record Infix(int precedence, Op op) {}
    private static final Map<String, Infix> BINARY = Map.ofEntries(
        Map.entry("==", new Infix(1, Op.EQ)), Map.entry("!=", new Infix(1, Op.NE)),
        Map.entry("<", new Infix(2, Op.LT)), Map.entry("<=", new Infix(2, Op.LE)),
        Map.entry(">", new Infix(2, Op.GT)), Map.entry(">=", new Infix(2, Op.GE)),
        Map.entry("+", new Infix(3, Op.ADD)), Map.entry("-", new Infix(3, Op.SUB)),
        Map.entry("*", new Infix(4, Op.MUL)), Map.entry("/", new Infix(4, Op.DIV)),
        Map.entry("%", new Infix(4, Op.MOD)));
    private static final Set<String> KEYWORDS = Set.of("let", "print", "if", "else", "while");

    static final class Compiler {
        private final List<Token> tokens;
        private final List<Ins> code = new ArrayList<>();
        private final Deque<Map<String, Integer>> scopes = new ArrayDeque<>();
        private int pos, slots, depth;

        Compiler(String source) {
            tokens = lex(source);
            scopes.push(new HashMap<>());
        }
        Token peek() { return tokens.get(pos); }
        Token advance() {
            if (peek().text.equals("<end>")) throw peek().error("unexpected end of file");
            return tokens.get(pos++);
        }
        boolean take(String text) {
            if (!peek().text.equals(text)) return false;
            ++pos;
            return true;
        }
        void expect(String text) {
            if (!take(text)) throw peek().error("expected '" + text + "', found '" + peek().text + "'");
        }
        Token name() {
            Token t = peek();
            if (KEYWORDS.contains(t.text) || !t.text.matches("[a-zA-Z_][a-zA-Z0-9_]*"))
                throw t.error("expected a variable name");
            return advance();
        }
        int slot(Token t) {
            for (var scope : scopes) {
                Integer index = scope.get(t.text);
                if (index != null) return index;
            }
            throw t.error("undefined variable '" + t.text + "'");
        }
        int emit(Op op, long value, Token source) {
            code.add(new Ins(op, value, source));
            return code.size() - 1;
        }
        // Fill the forward branch target once the body has been compiled.
        void patch(int at) {
            Ins old = code.get(at);
            code.set(at, new Ins(old.op, code.size(), old.source));
        }
        void enter() {
            if (++depth > 128) throw peek().error("nesting too deep");
        }
        void expression(int min) {
            enter();
            Token t = peek();
            if (take("(")) {
                expression(1);
                expect(")");
            } else if (take("-")) {
                expression(5);
                emit(Op.NEG, 0, t);
            } else if (Character.isDigit(t.text.charAt(0))) {
                advance();
                try { emit(Op.CONST, Long.parseLong(t.text), t); }
                catch (NumberFormatException e) { throw t.error("integer literal too large"); }
            } else {
                Token id = name();
                emit(Op.GET, slot(id), id);
            }
            while (true) {
                Infix next = BINARY.get(peek().text);
                if (next == null || next.precedence < min) break;
                Token operator = advance();
                // The higher threshold makes operators of the same precedence left associative.
                expression(next.precedence + 1);
                emit(next.op, 0, operator);
            }
            --depth;
        }
        void block() {
            enter();
            expect("{");
            scopes.push(new HashMap<>());
            while (!take("}")) {
                if (peek().text.equals("<end>")) throw peek().error("expected '}'");
                statement();
            }
            scopes.pop();
            --depth;
        }
        void statement() {
            Token t = peek();
            if (take("let")) {
                Token id = name();
                if (scopes.peek().containsKey(id.text)) throw id.error("duplicate variable '" + id.text + "'");
                expect("=");
                expression(1);
                expect(";");
                scopes.peek().put(id.text, slots);
                emit(Op.SET, slots++, id);
            } else if (take("print")) {
                expression(1);
                expect(";");
                emit(Op.PRINT, 0, t);
            } else if (take("if")) {
                expression(1);
                int otherwise = emit(Op.JZ, -1, t);
                block();
                if (take("else")) {
                    int done = emit(Op.JMP, -1, t);
                    patch(otherwise);
                    block();
                    patch(done);
                } else patch(otherwise);
            } else if (take("while")) {
                int start = code.size();
                expression(1);
                int done = emit(Op.JZ, -1, t);
                block();
                emit(Op.JMP, start, t);
                patch(done);
            } else {
                Token id = name();
                int index = slot(id);
                expect("=");
                expression(1);
                expect(";");
                emit(Op.SET, index, id);
            }
        }
        Program compile() {
            while (!peek().text.equals("<end>")) statement();
            emit(Op.HALT, 0, peek());
            return new Program(List.copyOf(code), slots);
        }
    }

    static long binary(Op op, long left, long right) {
        return switch (op) {
            case ADD -> Math.addExact(left, right);
            case SUB -> Math.subtractExact(left, right);
            case MUL -> Math.multiplyExact(left, right);
            case DIV -> {
                if (right == 0) throw new ArithmeticException("division by zero");
                if (left == Long.MIN_VALUE && right == -1) throw new ArithmeticException("integer overflow");
                yield left / right;
            }
            case MOD -> {
                if (right == 0) throw new ArithmeticException("remainder by zero");
                yield left % right;
            }
            case EQ -> left == right ? 1 : 0;
            case NE -> left != right ? 1 : 0;
            case LT -> left < right ? 1 : 0;
            case LE -> left <= right ? 1 : 0;
            case GT -> left > right ? 1 : 0;
            case GE -> left >= right ? 1 : 0;
            default -> throw new IllegalStateException("invalid binary opcode");
        };
    }
    @FunctionalInterface
    interface Trace {
        void before(Program program, int pc, Deque<Long> stack);
    }
    static void run(Program p, long budget, Consumer<Long> output, Trace trace) {
        long[] locals = new long[p.slots];
        Deque<Long> stack = new ArrayDeque<>();
        int pc = 0;
        while (true) {
            Ins ins = p.code.get(pc);
            if (budget-- <= 0) throw ins.source.error("instruction limit reached");
            if (trace != null) trace.before(p, pc, stack);
            ++pc;
            try {
                switch (ins.op) {
                    case CONST -> stack.push(ins.value);
                    case GET -> stack.push(locals[(int) ins.value]);
                    case SET -> locals[(int) ins.value] = stack.pop();
                    case NEG -> stack.push(Math.negateExact(stack.pop()));
                    case PRINT -> output.accept(stack.pop());
                    case JZ -> { if (stack.pop() == 0) pc = (int) ins.value; }
                    case JMP -> pc = (int) ins.value;
                    case HALT -> { return; }
                    default -> {
                        long right = stack.pop(), left = stack.pop();
                        stack.push(binary(ins.op, left, right));
                    }
                }
            } catch (ArithmeticException e) {
                throw ins.source.error(e.getMessage());
            }
        }
    }
    /** A breakpoint stops before the next instruction on the requested source line. */
    static final class Stepper implements Trace {
        private final Scanner input;
        private final Consumer<String> display;
        private int until = 0;
        Stepper(Scanner input, Consumer<String> display) {
            this.input = input;
            this.display = display;
        }
        @Override public void before(Program program, int pc, Deque<Long> stack) {
            if (until < 0) return;
            if (until != 0 && program.code.get(pc).source.line != until) return;
            until = 0;
            display.accept(program.listing(pc) + "    stack=" + stack);
            for (;;) {
                display.accept("[Enter] step   [b N] run to line N   [c] continue   [q] quit");
                String command = input.hasNextLine() ? input.nextLine().trim() : "q";
                if (command.isEmpty()) return;
                if (command.equals("c")) { until = -1; return; }
                if (command.equals("q")) throw new Stopped();
                if (command.matches("b +[1-9][0-9]{0,8}")) {
                    until = Integer.parseInt(command.substring(1).trim());
                    return;
                }
                display.accept("Unknown command");
            }
        }
    }
    static final class Stopped extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }
    public static void main(String[] args) {
        boolean dis = args.length == 2 && args[0].equals("--list");
        boolean trace = args.length == 2 && args[0].equals("--trace");
        boolean step = args.length == 2 && args[0].equals("--step");
        if (!dis && !trace && !step && args.length != 1) {
            System.err.println("Usage: java Koi.java [--list|--trace|--step] path.koi");
            System.exit(2);
        }
        String path = args[args.length - 1];
        try {
            Program program = new Compiler(Files.readString(Path.of(path))).compile();
            if (dis) {
                for (int pc = 0; pc < program.code.size(); ++pc)
                    System.out.println(program.listing(pc));
            } else {
                Trace observer = trace ? (p, pc, stack) ->
                    System.err.println(p.listing(pc) + "    stack=" + stack) : null;
                if (step) observer = new Stepper(new Scanner(System.in), System.err::println);
                run(program, 1_000_000, System.out::println, observer);
            }
        } catch (Stopped stop) {
            System.err.println("Stopped.");
        } catch (Fail | IOException e) {
            System.err.println(path + ":" + e.getMessage());
            System.exit(1);
        }
    }
}
