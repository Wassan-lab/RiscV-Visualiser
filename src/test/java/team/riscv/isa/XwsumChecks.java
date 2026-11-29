// Nada Almaazmi 100066099
// Nada Raslan 100065544
// Wassan Awadallah 100067154

package team.riscv.isa;

import java.util.List;
import java.util.Map;
import java.util.Random;

import team.riscv.cpu.Processor;
import team.riscv.memory.DataMemory;
import team.riscv.model.Instruction;
import team.riscv.model.Instruction.Operation;
import team.riscv.model.ProcessorSnapshot;
import team.riscv.model.ProcessorSnapshot.StageView;
import team.riscv.model.ProcessorSnapshot.Status;
import team.riscv.parser.AssemblyParser;
import team.riscv.parser.ParseResult;
import team.riscv.performance.PerformanceEngine;
import team.riscv.performance.PerformanceEngine.RunResult;
import team.riscv.performance.PerformanceMetrics;

/**
 * Member 2 checks for the XWSUM custom instruction: encoding, decoding, execution,
 * pipeline behaviour and the baseline vs. improved comparison.
 * Run after building: java -cp build/classes;build/test-classes team.riscv.isa.XwsumChecks
 */
public final class XwsumChecks {
    private static int checks;
    private static final int N = Instruction.NONE;
    private static final int ID = 1, EX = 2;

    public static void main(String[] args) {
        knownEncodings();
        roundTrip();
        rejectsUnknownWords();
        arithmetic();
        registerCases();
        pipelineValues();
        stallsAndTiming();
        speedupComparison();
        System.out.println("PASS: " + checks + " XWSUM checks.");
    }

    /** Standard words match RARS; the XWSUM word follows our custom-0 layout. */
    private static void knownEncodings() {
        check(word("add x1, x2, x3") == 0x003100B3, "ADD encoding");
        check(word("sub x4, x5, x6") == 0x40628233, "SUB encoding");
        check(word("addi x1, x0, -1") == 0xFFF00093, "ADDI encoding with negative immediate");
        check(word("lw x9, 16(x10)") == 0x01052483, "LW encoding");
        check(word("sw x11, -8(x12)") == 0xFEB62C23, "SW encoding with split negative offset");
        check(word("beq x1, x2, t\naddi x0, x0, 0\nt:") == 0x00208463, "BEQ encoding, forward");
        check(word("t: bne x1, x0, t") == 0x00009063, "BNE encoding, offset 0");
        check(InstructionEncoding.encode(new Instruction(Operation.BNE, N, 1, 0, -4, 4, 1)) == 0xFE009EE3,
                "BNE encoding, backward");
        check(word("xwsum x3, x1, x2") == 0x0020818B, "XWSUM encoding");

        int xwsum = word("xwsum x31, x30, x29");
        check((xwsum & 0x7F) == 0b0001011, "XWSUM opcode is custom-0");
        check(((xwsum >>> 12) & 7) == 0 && (xwsum >>> 25) == 0, "XWSUM funct3 and funct7 are zero");
        check(((xwsum >>> 7) & 31) == 31 && ((xwsum >>> 15) & 31) == 30 && ((xwsum >>> 20) & 31) == 29,
                "XWSUM register fields sit where ADD's do");
        check(InstructionEncoding.bits(0b0001011, 7).equals("0001011"), "Binary text for displays");
    }

    /** decode(encode(x)) gives back x for thousands of random valid instructions. */
    private static void roundTrip() {
        Random random = new Random(350);
        Operation[] operations = Operation.values();
        for (int i = 0; i < 20000; i++) {
            Operation op = operations[random.nextInt(operations.length)];
            int rd = random.nextInt(32), rs1 = random.nextInt(32), rs2 = random.nextInt(32);
            int imm12 = random.nextInt(4096) - 2048;
            int branch = (random.nextInt(4096) - 2048) * 2;
            int address = random.nextInt(1000) * 4;
            Instruction original = switch (op) {
                case ADD, SUB, XWSUM, MAC -> new Instruction(op, rd, rs1, rs2, 0, address, 1);
                case ADDI, LW -> new Instruction(op, rd, rs1, N, imm12, address, 1);
                case SW -> new Instruction(op, N, rs1, rs2, imm12, address, 1);
                case BEQ, BNE -> new Instruction(op, N, rs1, rs2, branch, address, 1);
            };
            Instruction back = InstructionEncoding.decode(InstructionEncoding.encode(original), address, 1);
            check(back.equals(original), "Round trip " + original);
        }
        for (int imm : new int[]{-2048, -1, 0, 1, 2047}) {
            Instruction sw = new Instruction(Operation.SW, N, 1, 2, imm, 0, 1);
            check(InstructionEncoding.decode(InstructionEncoding.encode(sw), 0, 1).equals(sw), "SW edge " + imm);
        }
        for (int imm : new int[]{-4096, -2, 2, 2048, 4094}) {
            Instruction b = new Instruction(Operation.BEQ, N, 1, 2, imm, 0, 1);
            check(InstructionEncoding.decode(InstructionEncoding.encode(b), 0, 1).equals(b), "Branch edge " + imm);
        }
    }

    private static void rejectsUnknownWords() {
        int[] bad = {
                0x00000000,                     // all zeros is not valid RISC-V
                0xFFFFFFFF,
                0x0020A18B,                     // custom-0 with funct3 = 010 (001 is MAC)
                0x0220818B,                     // custom-0 with funct7 = 0000001
                0x023100B3,                     // MUL (funct7 = 0000001) is not supported
                0x00001083,                     // LH (funct3 = 001) is not supported
                0x0000006F,                     // JAL is not supported
        };
        for (int w : bad) {
            try {
                InstructionEncoding.decode(w, 0, 1);
                check(false, String.format("Word 0x%08X should be rejected", w));
            } catch (IllegalArgumentException expected) {
                check(expected.getMessage().contains("not a supported instruction"), "Clear decode error");
            }
        }
    }

    /** rd = rs1 + 3 * rs2 for any 32-bit values, keeping the low 32 bits. */
    private static void arithmetic() {
        int[][] cases = {
                {20, 10}, {0, 0}, {-5, 7}, {7, -5}, {-1, -1},
                {Integer.MAX_VALUE, 0}, {0, Integer.MAX_VALUE}, {Integer.MIN_VALUE, Integer.MIN_VALUE},
                {1, 0x55555555}, {0x7FFFFFFF, 0x7FFFFFFF}, {123456789, -987654321},
        };
        for (int[] c : cases) {
            check(runOnMemory(c[0], c[1]) == expected(c[0], c[1]), "XWSUM " + c[0] + " + 3*" + c[1]);
        }
        Random random = new Random(100066099);
        for (int i = 0; i < 300; i++) {
            int a = random.nextInt(), b = random.nextInt();
            check(runOnMemory(a, b) == expected(a, b), "Random XWSUM " + a + ", " + b);
        }
    }

    private static void registerCases() {
        check(registers("addi x1, x0, 5\nxwsum x3, x1, x1")[3] == 20, "rs1 = rs2 gives 4 * x1");
        check(registers("addi x1, x0, 5\naddi x2, x0, 2\nxwsum x1, x1, x2")[1] == 11, "rd = rs1 overwrites rs1");
        check(registers("addi x1, x0, 5\naddi x2, x0, 2\nxwsum x2, x1, x2")[2] == 11, "rd = rs2 overwrites rs2");
        check(registers("addi x1, x0, 5\nxwsum x0, x1, x1")[0] == 0, "x0 stays zero");
        check(registers("addi x2, x0, 7\nxwsum x3, x0, x2")[3] == 21, "rs1 = x0 gives 3 * rs2");
        check(registers("addi x1, x0, -9\nxwsum x3, x1, x0")[3] == -9, "rs2 = x0 copies rs1");
    }

    /** The values the datapath animation will read from each stage. */
    private static void pipelineValues() {
        Processor cpu = load("addi x1, x0, 20\naddi x2, x0, 10\nxwsum x3, x1, x2\nadd x4, x1, x2");
        StageView decoded = null, executed = null, addDecoded = null;
        ProcessorSnapshot s = cpu.snapshot();
        while (s.status() != Status.FINISHED) {
            s = cpu.step();
            StageView id = s.stages().get(ID), ex = s.stages().get(EX);
            if (isOp(id, Operation.XWSUM) && !id.stalled()) decoded = id;
            if (isOp(ex, Operation.XWSUM)) executed = ex;
            if (isOp(id, Operation.ADD) && !id.stalled()) addDecoded = id;
            if (s.registerWrites().containsKey(3)) {
                check(s.stages().get(4).instruction().operation() == Operation.XWSUM, "x3 is written at WB");
            }
        }
        check(decoded != null && executed != null && addDecoded != null, "XWSUM passes through ID and EX");
        Map<String, Integer> id = decoded.values();
        check(id.get("opcode") == 0b0001011 && id.get("funct3") == 0 && id.get("funct7") == 0,
                "ID shows the custom-0 opcode and funct fields");
        check(id.get("customSelected") == 1 && id.get("regWrite") == 1, "ID selects the custom datapath");
        check(id.get("rs1Value") == 20 && id.get("rs2Value") == 10, "ID reads rs1 and rs2");
        Map<String, Integer> ex = executed.values();
        check(ex.get("doubledRs2") == 20, "EX: rs2 << 1");
        check(ex.get("tripledRs2") == 30, "EX: (rs2 << 1) + rs2");
        check(ex.get("result") == 50, "EX: rs1 + 3 * rs2");
        check(addDecoded.values().get("customSelected") == 0
                        && addDecoded.values().get("opcode") == 0b0110011,
                "ADD keeps the normal datapath");
        check(s.registers()[3] == 50 && s.registers()[4] == 30, "Final registers");
    }

    private static void stallsAndTiming() {
        check(cycles("xwsum x3, x1, x2") == 5, "One XWSUM takes 5 cycles like ADD");
        check(cycles("xwsum x3, x1, x2") == cycles("add x3, x1, x2"), "XWSUM has the same latency as ADD");
        // XWSUM waits for its sources, and later instructions wait for XWSUM: 2 stalls each way.
        check(cycles("addi x2, x0, 1\nxwsum x3, x1, x2") == 8, "XWSUM stalls on rs2 produced just before");
        check(cycles("addi x1, x0, 1\nxwsum x3, x1, x2") == 8, "XWSUM stalls on rs1 produced just before");
        check(cycles("xwsum x3, x1, x2\nadd x4, x3, x0") == 8, "A consumer stalls on XWSUM's rd");
        check(cycles("xwsum x0, x1, x2\nadd x4, x0, x0") == 6, "No false dependency through x0");

        Processor cpu = load("addi x2, x0, 1\nxwsum x3, x1, x2");
        boolean sawStall = false;
        for (ProcessorSnapshot s = cpu.snapshot(); s.status() != Status.FINISHED; ) {
            s = cpu.step();
            StageView id = s.stages().get(ID);
            if (isOp(id, Operation.XWSUM) && id.stalled()) {
                sawStall = true;
                check(id.stallReason().contains("x2"), "Stall reason names x2");
                check(id.values().get("customSelected") == 1, "A stalled XWSUM still shows it was decoded");
            }
        }
        check(sawStall, "The XWSUM stall is visible in ID");
    }

    /** The baseline and XWSUM programs from MEMBER3_INTEGRATION.md, measured on the simulator. */
    private static void speedupComparison() {
        String baseline = """
                addi x1, x0, 20
                addi x2, x0, 10
                add  x5, x2, x2
                add  x5, x5, x2
                add  x3, x1, x5
                """;
        String improved = """
                addi x1, x0, 20
                addi x2, x0, 10
                xwsum x3, x1, x2
                """;
        ProcessorSnapshot base = finish(load(baseline));
        ProcessorSnapshot fast = finish(load(improved));
        check(base.registers()[3] == 50 && fast.registers()[3] == 50, "Both programs give x3 = 50");
        check(base.registers()[1] == fast.registers()[1] && base.registers()[2] == fast.registers()[2],
                "Inputs x1 and x2 are identical");

        double clock = PerformanceMetrics.DEFAULT_CLOCK_HZ;
        RunResult b = RunResult.from("x1+3*x2", "x1=20,x2=10", base, clock, Map.of("x3", base.registers()[3]));
        RunResult f = RunResult.from("x1+3*x2", "x1=20,x2=10", fast, clock, Map.of("x3", fast.registers()[3]));
        double speedup = PerformanceEngine.measuredSpeedup(b, f);
        check(Math.abs(speedup - (double) base.cycleCount() / fast.cycleCount()) < 1e-12,
                "Measured speedup is the cycle ratio at the same clock");
        check(speedup > 1, "XWSUM version is faster");
        check(base.completedInstructions() == 5 && fast.completedInstructions() == 3, "Instruction counts");
        System.out.printf("Baseline: %d cycles, %d instructions (CPI %.2f). XWSUM: %d cycles, %d instructions"
                        + " (CPI %.2f). Measured speedup %.3fx.%n",
                base.cycleCount(), base.completedInstructions(), b.metrics().cpi().getAsDouble(),
                fast.cycleCount(), fast.completedInstructions(), f.metrics().cpi().getAsDouble(), speedup);
    }

    // ---- helpers ----

    private static int expected(int a, int b) {
        return (int) (a + 3L * b);
    }

    /** Loads any 32-bit inputs from memory, since ADDI only reaches 12 bits. */
    private static int runOnMemory(int a, int b) {
        DataMemory memory = new DataMemory();
        Processor cpu = new Processor(memory);
        cpu.loadProgram(parse("lw x1, 0(x0)\nlw x2, 4(x0)\nxwsum x3, x1, x2\nsw x3, 8(x0)"));
        memory.writeWord(0, a); // seed after loading, because loading resets memory
        memory.writeWord(4, b);
        ProcessorSnapshot s = finish(cpu);
        check(memory.readWord(8) == s.registers()[3], "Stored value matches x3");
        return s.registers()[3];
    }

    private static int word(String source) {
        return InstructionEncoding.encode(parse(source).get(0));
    }

    private static List<Instruction> parse(String source) {
        ParseResult result = AssemblyParser.parse(source);
        if (!result.ok()) throw new AssertionError("Parse failed: " + result.errors());
        return result.instructions();
    }

    private static Processor load(String source) {
        Processor cpu = new Processor(new DataMemory());
        cpu.loadProgram(parse(source));
        return cpu;
    }

    private static ProcessorSnapshot finish(Processor cpu) {
        ProcessorSnapshot s = cpu.snapshot();
        for (int i = 0; i < 1000 && s.status() != Status.FINISHED; i++) {
            s = cpu.step();
            if (s.status() == Status.ERROR) throw new AssertionError("Processor error: " + s.message());
        }
        check(s.status() == Status.FINISHED, "Program finishes");
        return s;
    }

    private static int[] registers(String source) {
        return finish(load(source)).registers();
    }

    private static long cycles(String source) {
        return finish(load(source)).cycleCount();
    }

    private static boolean isOp(StageView stage, Operation operation) {
        return stage.instruction() != null && stage.instruction().operation() == operation;
    }

    private static void check(boolean condition, String name) {
        checks++;
        if (!condition) throw new AssertionError("FAILED: " + name);
    }
}
