// Nada Almaazmi 100066099
// Nada Raslan 100065544
// Wassan Awadallah 100067154

package team.riscv.parser;

import java.util.List;

import team.riscv.cpu.Processor;
import team.riscv.memory.DataMemory;
import team.riscv.model.Instruction;
import team.riscv.model.Instruction.Operation;
import team.riscv.model.ProcessorSnapshot;
import team.riscv.model.ProcessorSnapshot.Status;

/**
 * Member 2 parser checks. No external libraries.
 * Run after building: java -cp build/classes;build/test-classes team.riscv.parser.ParserChecks
 */
public final class ParserChecks {
    private static int checks;
    private static final int N = Instruction.NONE;

    public static void main(String[] args) {
        everyInstructionFormat();
        registerNames();
        immediates();
        memoryOperands();
        labelsAndBranches();
        commentsBlankLinesAndDirectives();
        errorsAreReported();
        errorPositions();
        programsRunOnProcessor();
        System.out.println("PASS: " + checks + " parser checks.");
    }

    private static void everyInstructionFormat() {
        String source = """
                add x1, x2, x3
                sub x4, x5, x6
                addi x7, x8, -12
                lw x9, 16(x10)
                sw x11, -8(x12)
                xwsum x3, x1, x2
                beq x1, x2, end
                bne x3, x4, end
                end:
                """;
        List<Instruction> got = ok(source);
        List<Instruction> expected = List.of(
                new Instruction(Operation.ADD, 1, 2, 3, 0, 0, 1),
                new Instruction(Operation.SUB, 4, 5, 6, 0, 4, 2),
                new Instruction(Operation.ADDI, 7, 8, N, -12, 8, 3),
                new Instruction(Operation.LW, 9, 10, N, 16, 12, 4),
                new Instruction(Operation.SW, N, 12, 11, -8, 16, 5), // rs1 = base, rs2 = stored value
                new Instruction(Operation.XWSUM, 3, 1, 2, 0, 20, 6),
                new Instruction(Operation.BEQ, N, 1, 2, 8, 24, 7),   // end is at 32; 32 - 24
                new Instruction(Operation.BNE, N, 3, 4, 4, 28, 8));
        check(got.equals(expected), "All eight instruction formats produce the agreed Instruction fields");
        check(ok("ADD X1, X2, X3").equals(ok("add x1, x2, x3")), "Instruction and register names ignore case");
        check(ok("  add   x1 ,x2,   x3  ").equals(ok("add x1, x2, x3")), "Extra spaces are allowed");
        check(ok("\tadd\tx1,\tx2,\tx3").equals(ok("add x1, x2, x3")), "Tabs are allowed");
    }

    private static void registerNames() {
        String[] abi = {"zero", "ra", "sp", "gp", "tp", "t0", "t1", "t2", "s0", "s1",
                "a0", "a1", "a2", "a3", "a4", "a5", "a6", "a7",
                "s2", "s3", "s4", "s5", "s6", "s7", "s8", "s9", "s10", "s11",
                "t3", "t4", "t5", "t6"};
        for (int i = 0; i < 32; i++) {
            check(ok("add x" + i + ", x0, x0").get(0).rd() == i, "x" + i + " is register " + i);
            check(ok("add " + abi[i] + ", x0, x0").get(0).rd() == i, abi[i] + " is register " + i);
        }
        check(ok("add fp, x0, x0").get(0).rd() == 8, "fp is s0 (x8)");
        for (String bad : new String[]{"x32", "x-1", "x01", "r1", "t7", "s12", "a8", "1"}) {
            hasError("add " + bad + ", x0, x0", 1, "not a register", "Reject register name " + bad);
        }
    }

    private static void immediates() {
        check(imm("addi x1, x0, 2047") == 2047, "Largest 12-bit immediate");
        check(imm("addi x1, x0, -2048") == -2048, "Smallest 12-bit immediate");
        check(imm("addi x1, x0, +5") == 5, "Explicit plus sign");
        check(imm("addi x1, x0, 0x7FF") == 2047, "Hexadecimal immediate");
        check(imm("addi x1, x0, -0x10") == -16, "Negative hexadecimal immediate");
        check(imm("addi x1, x0, 0b101") == 5, "Binary immediate");
        check(imm("addi x1, x0, 007") == 7, "Leading zeros are decimal");
        hasError("addi x1, x0, 2048", 1, "out of range", "Reject 2048");
        hasError("addi x1, x0, -2049", 1, "out of range", "Reject -2049");
        hasError("addi x1, x0, 0x800", 1, "out of range", "Reject 0x800");
        hasError("addi x1, x0, 99999999999999999999999", 1, "out of range", "Huge numbers do not crash");
        hasError("addi x1, x0, ten", 1, "not a number", "Reject a word as an immediate");
        hasError("addi x1, x0, x2", 1, "is a register", "Explain a register used as an immediate");
        hasError("addi x1, x0, 1.5", 1, "not a number", "Reject decimals");
        hasError("addi x1, x0, 0x", 1, "not a number", "Reject 0x without digits");
    }

    private static void memoryOperands() {
        Instruction lw = ok("lw t0, 8(sp)").get(0);
        check(lw.rd() == 5 && lw.rs1() == 2 && lw.immediate() == 8 && lw.rs2() == N, "LW with ABI names");
        check(ok("lw x1, (x2)").get(0).immediate() == 0, "Missing offset means 0");
        check(ok("lw x1, 0( x2 )").equals(ok("lw x1, 0(x2)")), "Spaces inside parentheses");
        check(ok("lw x1, -4 (x2)").get(0).immediate() == -4, "Space before parenthesis");
        check(ok("sw x1, 2047(x2)").get(0).immediate() == 2047, "Largest store offset");
        hasError("sw x1, 2048(x2)", 1, "out of range", "Reject store offset 2048");
        hasError("lw x1, x2", 1, "offset(register)", "LW needs offset(register)");
        hasError("lw x1, 8(x2", 1, "offset(register)", "Missing closing parenthesis");
        hasError("lw x1, 8(x2)x", 1, "offset(register)", "Text after the parenthesis");
        hasError("lw x1, 8(x99)", 1, "not a register", "Bad base register");
        hasError("lw x1, 8()", 1, "register is missing", "Empty base register");
        hasError("lw x1, 8(x2), 4", 1, "needs 2 operands", "LW with too many operands");
    }

    private static void labelsAndBranches() {
        String loop = """
                    addi x1, x0, 3
                loop:
                    addi x1, x1, -1
                    bne x1, x0, loop
                """;
        List<Instruction> got = ok(loop);
        check(got.get(2).immediate() == -4, "Backward branch offset is target - branch address");
        check(AssemblyParser.parse(loop).labels().get("loop") == 4, "Label address");

        List<Instruction> sameLine = ok("start: addi x1, x0, 1\nbeq x0, x0, start");
        check(sameLine.get(1).immediate() == -4, "Label on the same line as an instruction");
        check(ok("a: b: addi x1, x0, 1\nbeq x0, x0, b").get(1).immediate() == -4, "Two labels on one line");
        check(ok("beq x0, x0, done\naddi x1, x0, 1\ndone:").get(0).immediate() == 8,
                "Forward branch to a label after the last instruction");
        check(ok("my_label.2: addi x1, x0, 1\nbeq x0, x0, my_label.2").size() == 2, "Label with _ . and digits");
        check(ok("self: beq x0, x0, self").get(0).immediate() == 0, "Branch to itself is offset 0");

        hasError("beq x1, x2, nowhere", 1, "not defined", "Undefined label");
        hasError("Loop: addi x1, x0, 1\nbeq x0, x0, loop", 2, "Did you mean 'Loop'", "Labels are case-sensitive");
        hasError("beq x1, x2, 8", 1, "must be a label", "Numeric branch targets are rejected");
        hasError("a: addi x1, x0, 1\na: addi x2, x0, 2", 2, "already defined on line 1", "Duplicate label");
        hasError("1abc: addi x1, x0, 1", 1, "not a valid label", "Label starting with a digit");

        // A branch can reach 4094 bytes forward; 1025 instructions ahead is 4100 bytes.
        StringBuilder far = new StringBuilder("beq x0, x0, far\n");
        for (int i = 0; i < 1024; i++) far.append("addi x1, x1, 1\n");
        far.append("far:\n");
        hasError(far.toString(), 1, "too far", "Branch target out of range");
    }

    private static void commentsBlankLinesAndDirectives() {
        String source = """
                # whole-line comment
                .text
                .globl main

                main:   addi x1, x0, 5   # set x1
                        add x2, x1, x1#no space before comment
                """;
        List<Instruction> got = ok(source);
        check(got.size() == 2, "Comments, blank lines and .text/.globl are skipped");
        check(got.get(0).sourceLine() == 5 && got.get(1).sourceLine() == 6, "Source lines match editor lines");
        check(got.get(0).address() == 0 && got.get(1).address() == 4, "Skipped lines take no address");
        check(ok("add x1, x2, x3\r\naddi x4, x0, 1\r\n").get(1).sourceLine() == 2, "Windows line endings");
        check(ok("").isEmpty() && ok("   \n# only a comment\n").isEmpty(), "Empty program parses to no instructions");
        check(AssemblyParser.parse(null).ok(), "Null text is treated as empty");
        hasError(".data\nadd x1, x2, x3", 1, "isn't supported", "Data directives are rejected");
        hasError(".word 5", 1, "isn't supported", ".word is rejected");
    }

    private static void errorsAreReported() {
        hasError("mul x1, x2, x3", 1, "Unknown instruction 'mul'", "Unknown instruction");
        hasError("li x1, 5", 1, "pseudo-instruction", "li gets a pseudo-instruction hint");
        hasError("nop", 1, "ADDI x0, x0, 0", "nop gets a hint");
        hasError("mv x1, x2", 1, "pseudo-instruction", "mv gets a hint");
        hasError("add x1, x2", 1, "needs 3 operands", "Too few operands");
        hasError("add x1, x2, x3, x4", 1, "needs 3 operands", "Too many operands");
        hasError("add", 1, "needs 3 operands", "No operands");
        hasError("add x1,, x3", 1, "operand is missing", "Empty operand between commas");
        hasError("add x1, x2, x3,", 1, "needs 3 operands", "Trailing comma");
        hasError("add x1 x2 x3", 1, "needs 3 operands", "Missing commas");
        hasError("xwsum x1, x2, 5", 1, "not a register", "XWSUM takes registers only");

        // All errors are reported, sorted by line, and no instructions are returned.
        ParseResult result = AssemblyParser.parse("add x1, x2, x3\nfoo x1\naddi x1, x0, 5000\nbeq x0, x0, missing");
        check(!result.ok() && result.instructions().isEmpty(), "A program with errors returns no instructions");
        check(result.errors().size() == 3, "Every bad line is reported");
        check(result.errors().get(0).line() == 2 && result.errors().get(1).line() == 3
                && result.errors().get(2).line() == 4, "Errors are sorted by line");

        ParseResult two = AssemblyParser.parse("add x40, x2, x50");
        check(two.errors().size() == 2, "Two bad registers on one line give two errors");
    }

    private static void errorPositions() {
        ParseError register = only("add x1, x99, x3");
        check(register.column() == 8 && register.length() == 3, "Bad register is underlined exactly");
        ParseError mnemonic = only("   foo x1");
        check(mnemonic.column() == 3 && mnemonic.length() == 3, "Unknown instruction is underlined exactly");
        ParseError offset = only("lw x1, 9000(x2)");
        check(offset.column() == 7 && offset.length() == 4, "Out-of-range offset is underlined exactly");
        ParseError base = only("lw x1, 4( x77 )");
        check(base.column() == 10 && base.length() == 3, "Bad base register is underlined exactly");
        ParseError label = only("loop: beq x0, x0, Lop");
        check(label.column() == 18 && label.length() == 3, "Undefined label is underlined exactly");
        check(only("add x1, x2, x99").toString().startsWith("Line 1: "), "Error text names the line");
    }

    private static void programsRunOnProcessor() {
        // Parsed text runs on Member 1's processor and gives the expected registers.
        int[] loop = run("""
                    addi x1, x0, 3      # counter
                    addi x2, x0, 0      # total
                loop:
                    addi x2, x2, 10
                    addi x1, x1, -1
                    bne  x1, x0, loop
                """);
        check(loop[1] == 0 && loop[2] == 30, "Parsed loop runs three times");

        int[] memory = run("""
                    addi x1, x0, 100
                    addi x2, x0, -42
                    sw   x2, 8(x1)
                    lw   x3, 8(x1)
                """);
        check(memory[3] == -42, "Parsed SW then LW round-trips through Member 3's memory");

        int[] branch = run("""
                    addi x1, x0, 7
                    addi x2, x0, 7
                    beq  x1, x2, skip
                    addi x3, x0, 99     # skipped
                skip:
                    addi x4, x0, 1
                """);
        check(branch[3] == 0 && branch[4] == 1, "Taken BEQ skips an instruction");

        int[] baseline = run("""
                    addi x1, x0, 20
                    addi x2, x0, 10
                    add  x5, x2, x2
                    add  x5, x5, x2
                    add  x3, x1, x5
                """);
        check(baseline[3] == 50, "Baseline XWSUM comparison program gives x3 = 50");
    }

    // ---- helpers ----

    private static List<Instruction> ok(String source) {
        ParseResult result = AssemblyParser.parse(source);
        if (!result.ok()) throw new AssertionError("Expected no errors for:\n" + source + "\nGot: " + result.errors());
        return result.instructions();
    }

    private static int imm(String source) {
        return ok(source).get(0).immediate();
    }

    private static ParseError only(String source) {
        ParseResult result = AssemblyParser.parse(source);
        if (result.errors().size() != 1) throw new AssertionError("Expected one error, got " + result.errors());
        return result.errors().get(0);
    }

    private static void hasError(String source, int line, String fragment, String name) {
        ParseResult result = AssemblyParser.parse(source);
        boolean found = result.errors().stream()
                .anyMatch(e -> e.line() == line && e.message().contains(fragment));
        check(found && result.instructions().isEmpty(), name + " -> got " + result.errors());
    }

    private static int[] run(String source) {
        DataMemory memory = new DataMemory();
        Processor processor = new Processor(memory);
        processor.loadProgram(ok(source));
        ProcessorSnapshot snapshot = processor.snapshot();
        for (int cycle = 0; cycle < 1000 && snapshot.status() != Status.FINISHED; cycle++) {
            snapshot = processor.step();
            if (snapshot.status() == Status.ERROR) throw new AssertionError("Processor error: " + snapshot.message());
        }
        check(snapshot.status() == Status.FINISHED, "Program finishes");
        return snapshot.registers();
    }

    private static void check(boolean condition, String name) {
        checks++;
        if (!condition) throw new AssertionError("FAILED: " + name);
    }
}
