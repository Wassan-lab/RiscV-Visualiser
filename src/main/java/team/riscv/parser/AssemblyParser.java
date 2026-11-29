// Nada Almaazmi 100066099
// Nada Raslan 100065544
// Wassan Awadallah 100067154

package team.riscv.parser;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import team.riscv.model.Instruction;
import team.riscv.model.Instruction.Operation;

/**
 * Turns the assembly editor's text into Instruction records for the processor.
 *
 * Supported syntax (close to RARS):
 *   loop:  addi x1, x1, -1    # comment
 *          lw   t0, 8(sp)
 *          sw   t0, (a0)      # offset 0
 *          bne  x1, x0, loop
 *          xwsum x3, x1, x2   # custom: x3 = x1 + 3 * x2
 *          mac  x10, x5, x6   # custom: x10 = x10 + x5 * x6
 *
 * Rules:
 * - Instructions and register names ignore case. Labels are case-sensitive, as in RARS.
 * - Registers may be x0-x31 or ABI names (zero, ra, sp, t0-t6, s0-s11, fp, a0-a7, ...).
 * - Immediates may be decimal or hexadecimal (0x...) or binary (0b...), with an optional sign.
 * - Operands are separated by commas. Comments start with '#'.
 * - Branch targets must be labels. The parser stores target - branch address as the immediate.
 * - .text and .globl/.global lines are accepted and ignored so RARS programs can be pasted in.
 *
 * The parser runs two passes: the first gives every instruction its address (0, 4, 8, ...)
 * and records labels, the second builds the instructions now that every label is known.
 * It reports every error it finds, not only the first one.
 */
public final class AssemblyParser {

    /** Instruction names, lower case. The editor can use this for syntax highlighting. */
    public static final Set<String> MNEMONICS = Set.of("add", "sub", "addi", "lw", "sw", "beq", "bne", "xwsum", "mac");

    private static final String SUPPORTED = "ADD, SUB, ADDI, LW, SW, BEQ, BNE, XWSUM and MAC";
    private static final Pattern LABEL_DEFINITION = Pattern.compile("([A-Za-z_][A-Za-z0-9_.]*)\\s*:");
    private static final Pattern LABEL_NAME = Pattern.compile("[A-Za-z_][A-Za-z0-9_.]*");
    private static final Pattern NUMBER = Pattern.compile("[+-]?(0[xX][0-9a-fA-F]+|0[bB][01]+|[0-9]+)");
    private static final Pattern MEMORY_OPERAND = Pattern.compile("(.*?)\\s*\\(\\s*(.*?)\\s*\\)");

    private static final Map<String, Integer> REGISTERS = buildRegisterNames();

    /** Every accepted register name, lower case. The editor can use this for syntax highlighting. */
    public static final Set<String> REGISTER_NAMES = REGISTERS.keySet();

    private static final Map<String, String> PSEUDO_HINTS = Map.of(
            "nop", "Write ADDI x0, x0, 0 instead.",
            "li", "Write ADDI rd, x0, value instead (value from -2048 to 2047).",
            "mv", "Write ADDI rd, rs, 0 instead.",
            "j", "Write BEQ x0, x0, label instead.",
            "beqz", "Write BEQ rs, x0, label instead.",
            "bnez", "Write BNE rs, x0, label instead.");

    private AssemblyParser() {
    }

    /** A piece of a line and where it starts (column 0 is the first character). */
    private record Token(String text, int column) {
        int length() {
            return text.length();
        }
    }

    /** An instruction line found in the first pass, built in the second. */
    private record Line(int number, Token mnemonic, List<Token> operands, int address) {
    }

    public static ParseResult parse(String source) {
        if (source == null) source = "";
        String[] lines = source.split("\r\n|\r|\n", -1);

        List<ParseError> errors = new ArrayList<>();
        Map<String, Integer> labels = new LinkedHashMap<>();
        Map<String, Integer> labelLines = new HashMap<>();
        List<Line> instructionLines = new ArrayList<>();

        // Pass 1: find labels and give each instruction its address.
        int address = 0;
        for (int i = 0; i < lines.length; i++) {
            String text = lines[i];
            int lineNumber = i + 1;
            int comment = text.indexOf('#');
            int end = comment < 0 ? text.length() : comment;
            int position = skipSpaces(text, 0, end);

            // A line may start with one or more labels: "loop:" or "a: b: add x1, x1, x1".
            Matcher label = LABEL_DEFINITION.matcher(text);
            label.region(position, end);
            while (label.lookingAt()) {
                String name = label.group(1);
                if (labels.containsKey(name)) {
                    errors.add(new ParseError(lineNumber, label.start(1), name.length(),
                            "Label '" + name + "' is already defined on line " + labelLines.get(name) + "."));
                } else {
                    labels.put(name, address);
                    labelLines.put(name, lineNumber);
                }
                position = skipSpaces(text, label.end(), end);
                label.region(position, end);
            }
            if (position == end) continue;

            int wordEnd = position;
            while (wordEnd < end && !Character.isWhitespace(text.charAt(wordEnd))) wordEnd++;
            Token mnemonic = new Token(text.substring(position, wordEnd), position);

            if (mnemonic.text().startsWith(".")) {
                String directive = mnemonic.text().toLowerCase(Locale.ROOT);
                if (!directive.equals(".text") && !directive.equals(".globl") && !directive.equals(".global")) {
                    errors.add(new ParseError(lineNumber, mnemonic.column(), mnemonic.length(),
                            "The directive '" + mnemonic.text() + "' isn't supported. Write only instructions;"
                                    + " registers and data memory start at zero."));
                }
                continue;
            }
            if (mnemonic.text().endsWith(":")) {
                errors.add(new ParseError(lineNumber, mnemonic.column(), mnemonic.length(),
                        "'" + mnemonic.text() + "' is not a valid label. A label must start with a letter or _"
                                + " and contain only letters, digits, _ and '.'."));
                continue;
            }

            instructionLines.add(new Line(lineNumber, mnemonic, splitOperands(text, wordEnd, end), address));
            address += 4;
        }

        // Pass 2: build each instruction now that every label address is known.
        List<Instruction> instructions = new ArrayList<>();
        for (Line line : instructionLines) {
            Instruction instruction = build(line, labels, errors);
            if (instruction != null) instructions.add(instruction);
        }

        if (!errors.isEmpty()) {
            errors.sort(Comparator.comparingInt(ParseError::line).thenComparingInt(ParseError::column));
            return new ParseResult(List.of(), errors, labels);
        }
        return new ParseResult(instructions, List.of(), labels);
    }

    /** Returns the instruction, or null after adding errors for this line. */
    private static Instruction build(Line line, Map<String, Integer> labels, List<ParseError> errors) {
        int before = errors.size();
        Token mnemonic = line.mnemonic();
        String name = mnemonic.text().toLowerCase(Locale.ROOT);
        Operation operation = switch (name) {
            case "add" -> Operation.ADD;
            case "sub" -> Operation.SUB;
            case "addi" -> Operation.ADDI;
            case "lw" -> Operation.LW;
            case "sw" -> Operation.SW;
            case "beq" -> Operation.BEQ;
            case "bne" -> Operation.BNE;
            case "xwsum" -> Operation.XWSUM;
            case "mac" -> Operation.MAC;
            default -> null;
        };
        if (operation == null) {
            String hint = PSEUDO_HINTS.get(name);
            String message = hint != null
                    ? "'" + mnemonic.text() + "' is a pseudo-instruction and isn't supported. " + hint
                    : "Unknown instruction '" + mnemonic.text() + "'. Supported instructions: " + SUPPORTED + ".";
            errors.add(error(line, mnemonic, message));
            return null;
        }

        List<Token> operands = line.operands();
        String format = format(operation);
        int expected = (operation == Operation.LW || operation == Operation.SW) ? 2 : 3;
        if (operands.size() != expected) {
            errors.add(error(line, mnemonic, operation + " needs " + expected + " operands: " + format
                    + " (found " + operands.size() + ")."));
            return null;
        }
        for (Token operand : operands) {
            if (operand.text().isEmpty()) {
                errors.add(error(line, operand, "An operand is missing. Expected: " + format + "."));
                return null;
            }
        }

        int rd = Instruction.NONE;
        int rs1 = Instruction.NONE;
        int rs2 = Instruction.NONE;
        int immediate = 0;

        switch (operation) {
            case ADD, SUB, XWSUM, MAC -> {
                rd = register(line, operands.get(0), errors);
                rs1 = register(line, operands.get(1), errors);
                rs2 = register(line, operands.get(2), errors);
            }
            case ADDI -> {
                rd = register(line, operands.get(0), errors);
                rs1 = register(line, operands.get(1), errors);
                immediate = immediate12(line, operands.get(2), operation, errors);
            }
            case LW, SW -> {
                // LW rd, offset(rs1)    SW rs2, offset(rs1)
                int first = register(line, operands.get(0), errors);
                if (operation == Operation.LW) rd = first;
                else rs2 = first;
                Token memory = operands.get(1);
                Matcher m = MEMORY_OPERAND.matcher(memory.text());
                if (!m.matches()) {
                    errors.add(error(line, memory, "Write the address as offset(register), for example 8(x1) or (x1)."
                            + " Expected: " + format + "."));
                } else {
                    rs1 = register(line, new Token(m.group(2), memory.column() + m.start(2)), errors);
                    String offset = m.group(1);
                    if (!offset.isEmpty()) {
                        immediate = immediate12(line, new Token(offset, memory.column() + m.start(1)), operation, errors);
                    }
                }
            }
            case BEQ, BNE -> {
                rs1 = register(line, operands.get(0), errors);
                rs2 = register(line, operands.get(1), errors);
                immediate = branchOffset(line, operands.get(2), labels, errors);
            }
        }

        if (errors.size() > before) return null;
        try {
            return new Instruction(operation, rd, rs1, rs2, immediate, line.address(), line.number());
        } catch (IllegalArgumentException e) {
            // The checks above should prevent this; keep the editor informative if they ever miss a case.
            errors.add(error(line, mnemonic, e.getMessage()));
            return null;
        }
    }

    private static int register(Line line, Token token, List<ParseError> errors) {
        if (token.text().isEmpty()) {
            errors.add(error(line, token, "A register is missing."));
            return 0;
        }
        Integer number = REGISTERS.get(token.text().toLowerCase(Locale.ROOT));
        if (number == null) {
            errors.add(error(line, token, "'" + token.text() + "' is not a register. Use x0 to x31"
                    + " or a name such as zero, sp, t0, s1 or a0."));
            return 0;
        }
        return number;
    }

    private static int immediate12(Line line, Token token, Operation operation, List<ParseError> errors) {
        Long value = number(line, token, errors);
        if (value == null) return 0;
        if (value < -2048 || value > 2047) {
            errors.add(error(line, token, "The value " + token.text() + " is out of range. " + operation
                    + " accepts -2048 to 2047."));
            return 0;
        }
        return value.intValue();
    }

    private static Long number(Line line, Token token, List<ParseError> errors) {
        String text = token.text();
        if (!NUMBER.matcher(text).matches()) {
            String message = REGISTERS.containsKey(text.toLowerCase(Locale.ROOT))
                    ? "Expected a number here, but '" + text + "' is a register."
                    : "'" + text + "' is not a number. Use decimal (12, -4), hexadecimal (0x1F) or binary (0b101).";
            errors.add(error(line, token, message));
            return null;
        }
        boolean negative = text.startsWith("-");
        String digits = (text.startsWith("-") || text.startsWith("+")) ? text.substring(1) : text;
        int radix = 10;
        if (digits.length() > 2 && (digits.charAt(1) == 'x' || digits.charAt(1) == 'X')) radix = 16;
        if (digits.length() > 2 && (digits.charAt(1) == 'b' || digits.charAt(1) == 'B')) radix = 2;
        if (radix != 10) digits = digits.substring(2);
        BigInteger value = new BigInteger(digits, radix);
        if (negative) value = value.negate();
        // Anything this large is out of every range we accept; clamp so the caller reports it.
        if (value.bitLength() > 40) return value.signum() < 0 ? Long.MIN_VALUE : Long.MAX_VALUE;
        return value.longValue();
    }

    private static int branchOffset(Line line, Token token, Map<String, Integer> labels, List<ParseError> errors) {
        String name = token.text();
        if (!LABEL_NAME.matcher(name).matches()) {
            errors.add(error(line, token, "The branch target must be a label, for example: BEQ x1, x2, loop."));
            return 0;
        }
        Integer target = labels.get(name);
        if (target == null) {
            String message = "The label '" + name + "' is not defined.";
            for (String known : labels.keySet()) {
                if (known.equalsIgnoreCase(name)) {
                    message += " Did you mean '" + known + "'? Labels are case-sensitive.";
                    break;
                }
            }
            errors.add(error(line, token, message));
            return 0;
        }
        int offset = target - line.address();
        if (offset < -4096 || offset > 4094) {
            errors.add(error(line, token, "The label '" + name + "' is too far away (" + offset
                    + " bytes). A branch can reach -4096 to 4094 bytes."));
            return 0;
        }
        return offset;
    }

    private static String format(Operation operation) {
        return switch (operation) {
            case ADD, SUB, XWSUM, MAC -> operation + " rd, rs1, rs2";
            case ADDI -> "ADDI rd, rs1, immediate";
            case LW -> "LW rd, offset(rs1)";
            case SW -> "SW rs2, offset(rs1)";
            case BEQ, BNE -> operation + " rs1, rs2, label";
        };
    }

    /** Splits the text after the instruction name at commas, remembering each operand's column. */
    private static List<Token> splitOperands(String text, int from, int end) {
        List<Token> operands = new ArrayList<>();
        if (text.substring(from, end).isBlank()) return operands;
        int start = from;
        for (int i = from; i <= end; i++) {
            if (i == end || text.charAt(i) == ',') {
                operands.add(trimmed(text, start, i));
                start = i + 1;
            }
        }
        return operands;
    }

    private static Token trimmed(String text, int start, int end) {
        int s = skipSpaces(text, start, end);
        int e = end;
        while (e > s && Character.isWhitespace(text.charAt(e - 1))) e--;
        return new Token(text.substring(s, e), s);
    }

    private static int skipSpaces(String text, int from, int end) {
        while (from < end && Character.isWhitespace(text.charAt(from))) from++;
        return from;
    }

    private static ParseError error(Line line, Token token, String message) {
        return new ParseError(line.number(), token.column(), token.length(), message);
    }

    private static Map<String, Integer> buildRegisterNames() {
        Map<String, Integer> names = new HashMap<>();
        for (int i = 0; i < 32; i++) names.put("x" + i, i);
        String[] abi = {"zero", "ra", "sp", "gp", "tp", "t0", "t1", "t2", "s0", "s1",
                "a0", "a1", "a2", "a3", "a4", "a5", "a6", "a7",
                "s2", "s3", "s4", "s5", "s6", "s7", "s8", "s9", "s10", "s11",
                "t3", "t4", "t5", "t6"};
        for (int i = 0; i < abi.length; i++) names.put(abi[i], i);
        names.put("fp", 8); // fp is another name for s0
        return Map.copyOf(names);
    }
}
