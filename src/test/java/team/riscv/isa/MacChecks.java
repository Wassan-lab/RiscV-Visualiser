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
import team.riscv.parser.ExamplePrograms;
import team.riscv.parser.ParseResult;
import team.riscv.performance.PerformanceEngine;
import team.riscv.performance.PerformanceEngine.RunResult;
import team.riscv.performance.PerformanceMetrics;

/**
 * Member 2 checks for the MAC custom instruction (rd = rd + rs1 * rs2): parsing, encoding,
 * execution, the accumulator hazard, pipeline values and the dot-product comparison.
 * Run after building: java -cp build/classes;build/test-classes team.riscv.isa.MacChecks
 */
public final class MacChecks {
    private static int checks;
    private static final int ID = 1, EX = 2;

    public static void main(String[] args) {
        parsing();
        encoding();
        arithmetic();
        registerCases();
        accumulatorHazard();
        pipelineValues();
        dotProduct();
        System.out.println("PASS: " + checks + " MAC checks.");
    }

    private static void parsing() {
        Instruction mac = parse("mac x10, x5, x6").get(0);
        check(mac.operation() == Operation.MAC && mac.rd() == 10 && mac.rs1() == 5 && mac.rs2() == 6
                && mac.immediate() == 0, "MAC parses as rd, rs1, rs2");
        check(parse("MAC a0, t0, t1").equals(parse("mac x10, x5, x6")), "Upper case and ABI names");
        check(mac.readsRd() && mac.isCustom() && mac.writesRegister(), "MAC reads rd and is custom");
        check(!parse("xwsum x3, x1, x2").get(0).readsRd(), "XWSUM does not read rd");
        check(!AssemblyParser.parse("mac x10, x5").ok(), "MAC needs three operands");
        check(!AssemblyParser.parse("mac x10, x5, 3").ok(), "MAC takes registers only");
        check(AssemblyParser.MNEMONICS.contains("mac"), "Editor highlights mac");
    }

    private static void encoding() {
        int word = InstructionEncoding.encode(parse("mac x10, x5, x6").get(0));
        check(word == 0x0062950B, String.format("MAC encoding, got 0x%08X", word));
        check((word & 0x7F) == 0b0001011, "MAC uses the custom-0 opcode, like XWSUM");
        check(((word >>> 12) & 7) == 0b001, "funct3 = 001 tells MAC apart from XWSUM (000)");
        check((word >>> 25) == 0, "funct7 = 0000000");
        check(InstructionEncoding.decode(word, 0, 1).operation() == Operation.MAC, "Decode back to MAC");
        check(InstructionEncoding.decode(0x0020818B, 0, 1).operation() == Operation.XWSUM, "XWSUM still decodes");
        Random random = new Random(7);
        for (int i = 0; i < 2000; i++) {
            Instruction original = new Instruction(Operation.MAC, random.nextInt(32), random.nextInt(32),
                    random.nextInt(32), 0, random.nextInt(500) * 4, 1);
            check(InstructionEncoding.decode(InstructionEncoding.encode(original), original.address(), 1).equals(original),
                    "Round trip " + original);
        }
        var control = InstructionEncoding.controlFields(Operation.MAC);
        check(control.opcode() == 0b0001011 && control.funct3() == 1 && control.funct7() == 0, "Control fields");
    }

    /** rd = rd + rs1 * rs2 for any 32-bit values, keeping the low 32 bits. */
    private static void arithmetic() {
        int[][] cases = {
                {0, 3, 4}, {10, 3, 4}, {-5, 7, -2}, {0, -1, -1}, {1, 0, 123456},
                {Integer.MAX_VALUE, 1, 1}, {0, 65536, 65536}, {Integer.MIN_VALUE, -1, 1},
                {123, 0x7FFFFFFF, 0x7FFFFFFF}, {-1, 46341, 46341},
        };
        for (int[] c : cases) {
            check(runOnMemory(c[0], c[1], c[2]) == expected(c[0], c[1], c[2]),
                    "MAC " + c[0] + " + " + c[1] + "*" + c[2]);
        }
        Random random = new Random(100066099);
        for (int i = 0; i < 300; i++) {
            int acc = random.nextInt(), a = random.nextInt(), b = random.nextInt();
            check(runOnMemory(acc, a, b) == expected(acc, a, b), "Random MAC");
        }
    }

    private static void registerCases() {
        check(registers("addi x1, x0, 3\naddi x2, x0, 4\nmac x1, x1, x2")[1] == 15, "rd = rs1: 3 + 3*4");
        check(registers("addi x1, x0, 3\nmac x1, x1, x1")[1] == 12, "rd = rs1 = rs2: 3 + 3*3");
        check(registers("addi x1, x0, 3\naddi x2, x0, 4\nmac x0, x1, x2")[0] == 0, "x0 stays zero");
        check(registers("addi x1, x0, 3\naddi x2, x0, 4\naddi x10, x0, 100\nmac x10, x1, x2\nmac x10, x1, x2")[10] == 124,
                "Two MACs accumulate: 100 + 12 + 12");
        check(registers("addi x1, x0, -3\naddi x2, x0, 4\nmac x10, x1, x2")[10] == -12, "Negative product");
    }

    /** MAC must wait for its accumulator, not just rs1 and rs2. */
    private static void accumulatorHazard() {
        check(cycles("mac x10, x1, x2") == 5, "One MAC takes 5 cycles like ADD");
        check(cycles("addi x11, x0, 5\nmac x10, x1, x2") == 6, "No stall without a dependency");
        check(cycles("addi x10, x0, 5\nmac x10, x1, x2") == 8, "Stall on the accumulator rd written just before");
        check(cycles("addi x1, x0, 5\nmac x10, x1, x2") == 8, "Stall on rs1");
        check(cycles("addi x2, x0, 5\nmac x10, x1, x2") == 8, "Stall on rs2");
        check(cycles("mac x10, x1, x2\nmac x10, x1, x2") == 8, "Back-to-back MACs into one accumulator stall");
        check(cycles("mac x10, x1, x2\nmac x11, x1, x2") == 6, "MACs into different accumulators do not");
        check(cycles("mac x0, x1, x2\nmac x0, x1, x2") == 6, "No false dependency through x0");
        // Without the accumulator check the second MAC would read the old x10 and give 5, not 10.
        check(registers("addi x1, x0, 1\naddi x2, x0, 5\nmac x10, x1, x2\nmac x10, x1, x2")[10] == 10,
                "The accumulator hazard gives the right sum");

        Processor cpu = load("addi x10, x0, 5\nmac x10, x1, x2");
        boolean sawStall = false;
        for (ProcessorSnapshot s = cpu.snapshot(); s.status() != Status.FINISHED; ) {
            s = cpu.step();
            StageView id = s.stages().get(ID);
            if (is(id, Operation.MAC) && id.stalled()) {
                sawStall = true;
                check(id.stallReason().contains("x10"), "Stall reason names the accumulator");
            }
        }
        check(sawStall, "The accumulator stall is visible in ID");
    }

    private static void pipelineValues() {
        Processor cpu = load("addi x1, x0, 6\naddi x2, x0, 7\naddi x10, x0, 8\nadd x0, x0, x0\nadd x0, x0, x0\nmac x10, x1, x2");
        Map<String, Integer> id = null, ex = null;
        ProcessorSnapshot s = cpu.snapshot();
        while (s.status() != Status.FINISHED) {
            s = cpu.step();
            if (is(s.stages().get(ID), Operation.MAC) && !s.stages().get(ID).stalled()) id = s.stages().get(ID).values();
            if (is(s.stages().get(EX), Operation.MAC)) ex = s.stages().get(EX).values();
        }
        check(id != null && ex != null, "MAC passes through ID and EX");
        check(id.get("rs1Value") == 6 && id.get("rs2Value") == 7 && id.get("accValue") == 8, "ID reads three registers");
        check(id.get("customSelected") == 1 && id.get("funct3") == 1 && id.get("opcode") == 0b0001011, "ID decode fields");
        check(ex.get("product") == 42 && ex.get("result") == 50, "EX: 6*7 = 42, 8 + 42 = 50");
        check(s.registers()[10] == 50, "x10 = 50 after WB");
    }

    /** The dot-product pair: same inputs, same sum, MAC version much faster. */
    private static void dotProduct() {
        ProcessorSnapshot base = finish(load(ExamplePrograms.ALL.get(6).source()));
        ProcessorSnapshot fast = finish(load(ExamplePrograms.ALL.get(7).source()));
        check(base.registers()[10] == 70 && fast.registers()[10] == 70, "Both dot products give 70");
        double clock = PerformanceMetrics.DEFAULT_CLOCK_HZ;
        String w = ExamplePrograms.DOT_PRODUCT_WORKLOAD;
        RunResult b = RunResult.from(w, ExamplePrograms.inputId(w), base, clock,
                ExamplePrograms.intendedOutputs(w, base.registers()));
        RunResult f = RunResult.from(w, ExamplePrograms.inputId(w), fast, clock,
                ExamplePrograms.intendedOutputs(w, fast.registers()));
        double speedup = PerformanceEngine.measuredSpeedup(b, f);
        check(Math.abs(speedup - (double) base.cycleCount() / fast.cycleCount()) < 1e-12, "Speedup is the cycle ratio");
        check(speedup > 3, "MAC version is more than 3x faster");
        System.out.printf("Dot product baseline: %d cycles, %d instructions. MAC: %d cycles, %d instructions."
                        + " Measured speedup %.3fx.%n",
                base.cycleCount(), base.completedInstructions(), fast.cycleCount(), fast.completedInstructions(), speedup);
    }

    // ---- helpers ----

    private static int expected(int acc, int a, int b) {
        return (int) ((long) acc + (long) a * (long) b);
    }

    private static int runOnMemory(int acc, int a, int b) {
        DataMemory memory = new DataMemory();
        Processor cpu = new Processor(memory);
        cpu.loadProgram(parse("lw x1, 0(x0)\nlw x2, 4(x0)\nlw x3, 8(x0)\nmac x3, x1, x2\nsw x3, 12(x0)"));
        memory.writeWord(0, a);
        memory.writeWord(4, b);
        memory.writeWord(8, acc);
        ProcessorSnapshot s = finish(cpu);
        check(memory.readWord(12) == s.registers()[3], "Stored value matches x3");
        return s.registers()[3];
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
        for (int i = 0; i < 5000 && s.status() != Status.FINISHED; i++) {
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

    private static boolean is(StageView stage, Operation operation) {
        return stage.instruction() != null && stage.instruction().operation() == operation;
    }

    private static void check(boolean condition, String name) {
        checks++;
        if (!condition) throw new AssertionError("FAILED: " + name);
    }
}
