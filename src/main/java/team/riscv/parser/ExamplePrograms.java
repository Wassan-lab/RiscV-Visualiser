// Nada Almaazmi 100066099
// Nada Raslan 100065544
// Wassan Awadallah 100067154

package team.riscv.parser;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Built-in assembly examples for the editor's example menu.
 * The first four match the programs the app showed before the editor existed.
 * Then two comparison pairs, each with the same inputs and the same intended output:
 *   XWSUM pair: x3 = x1 + 3 * x2 = 50
 *   MAC pair:   x10 = dot product of a = [1, 2, 3, 4] and b = [5, 6, 7, 8] = 70
 */
public final class ExamplePrograms {

    /** id is the workload name used when comparing completed runs. */
    public record Example(String name, String id, String source) {
    }

    /** Workload id shared by both comparison programs, so their runs can be compared. */
    public static final String COMPARISON_WORKLOAD = "x1-plus-3x2";

    /** Workload id shared by both dot-product programs. */
    public static final String DOT_PRODUCT_WORKLOAD = "dot-product";

    /** Both dot-product programs store the same two vectors first, so their inputs are identical. */
    private static final String DOT_PRODUCT_INPUTS = """
            # Inputs: a = [1, 2, 3, 4] at address 0, b = [5, 6, 7, 8] at address 16
                addi x1, x0, 1
                sw   x1, 0(x0)
                addi x1, x0, 2
                sw   x1, 4(x0)
                addi x1, x0, 3
                sw   x1, 8(x0)
                addi x1, x0, 4
                sw   x1, 12(x0)
                addi x1, x0, 5
                sw   x1, 16(x0)
                addi x1, x0, 6
                sw   x1, 20(x0)
                addi x1, x0, 7
                sw   x1, 24(x0)
                addi x1, x0, 8
                sw   x1, 28(x0)
            """;

    public static final List<Example> ALL = List.of(
            new Example("Single ADDI", "single-addi", """
                    # One instruction moving through IF, ID, EX, MEM and WB.
                    addi x1, x0, 5
                    """),
            new Example("Dependent arithmetic", "dependent-arithmetic", """
                    # Each instruction needs the previous result, so the pipeline stalls.
                    addi x1, x0, 5
                    add  x2, x1, x1      # x2 = 10
                    sub  x3, x2, x1      # x3 = 5
                    """),
            new Example("Branch loop", "branch-loop", """
                    # Count x1 down from 3; x2 counts the iterations.
                        addi x1, x0, 3
                    loop:
                        addi x2, x2, 1
                        addi x1, x1, -1
                        bne  x1, x0, loop
                    """),
            new Example("Memory load / store", "memory-load-store", """
                    # Store 42 at address 100, then load it back into x3.
                    addi x1, x0, 100
                    addi x2, x0, 42
                    sw   x2, 0(x1)
                    lw   x3, 0(x1)
                    """),
            new Example("x1 + 3*x2 with ADD (baseline)", COMPARISON_WORKLOAD, """
                    # Baseline: x3 = x1 + 3 * x2 using three ADDs.
                    # Compare with the XWSUM version in the Performance tab.
                    addi x1, x0, 20
                    addi x2, x0, 10
                    add  x5, x2, x2      # x5 = 2 * x2
                    add  x5, x5, x2      # x5 = 3 * x2
                    add  x3, x1, x5      # x3 = 50
                    """),
            new Example("x1 + 3*x2 with XWSUM (custom)", COMPARISON_WORKLOAD, """
                    # Improved: the custom XWSUM instruction does it in one step.
                    # Compare with the ADD version in the Performance tab.
                    addi  x1, x0, 20
                    addi  x2, x0, 10
                    xwsum x3, x1, x2     # x3 = x1 + 3 * x2 = 50
                    """),
            new Example("Dot product with ADD loops (baseline)", DOT_PRODUCT_WORKLOAD, """
                    # Baseline: x10 = a[0]*b[0] + ... + a[3]*b[3] = 70.
                    # The base instructions have no multiply, so each a[i]*b[i]
                    # is done by adding a[i] to itself b[i] times (b[i] must be > 0).
                    # Compare with the MAC version in the Performance tab.
                    """ + DOT_PRODUCT_INPUTS + """
                    # Dot product
                        addi x10, x0, 0      # sum
                        addi x11, x0, 0      # address of a[i]
                        addi x12, x0, 4      # elements left
                    next:
                        lw   x5, 0(x11)      # a[i]
                        lw   x6, 16(x11)     # b[i]
                        addi x7, x0, 0       # x7 = a[i] * b[i], by repeated addition
                    multiply:
                        add  x7, x7, x5
                        addi x6, x6, -1
                        bne  x6, x0, multiply
                        add  x10, x10, x7    # sum += a[i] * b[i]
                        addi x11, x11, 4
                        addi x12, x12, -1
                        bne  x12, x0, next
                    """),
            new Example("Dot product with MAC (custom)", DOT_PRODUCT_WORKLOAD, """
                    # Improved: x10 = a[0]*b[0] + ... + a[3]*b[3] = 70.
                    # The custom MAC instruction multiplies and adds in one step.
                    # Compare with the ADD-loop version in the Performance tab.
                    """ + DOT_PRODUCT_INPUTS + """
                    # Dot product
                        addi x10, x0, 0      # sum
                        addi x11, x0, 0      # address of a[i]
                        addi x12, x0, 4      # elements left
                    next:
                        lw   x5, 0(x11)      # a[i]
                        lw   x6, 16(x11)     # b[i]
                        mac  x10, x5, x6     # sum += a[i] * b[i]
                        addi x11, x11, 4
                        addi x12, x12, -1
                        bne  x12, x0, next
                    """));

    /** Initial state shared by every run: the simulator always starts with zero registers and memory. */
    public static final String DEFAULT_INPUT = "reset-zero-registers-and-memory";

    /**
     * What a completed run of this workload started from. Both comparison programs set their
     * inputs with the same ADDIs, so they share one input description.
     */
    public static String inputId(String workloadId) {
        if (COMPARISON_WORKLOAD.equals(workloadId)) return "x1=20, x2=10";
        if (DOT_PRODUCT_WORKLOAD.equals(workloadId)) return "a=[1,2,3,4], b=[5,6,7,8]";
        return DEFAULT_INPUT;
    }

    /**
     * The registers that hold a workload's intended result, by name ("x3"), in register order.
     * For the comparison pair these are the inputs x1, x2 and the output x3. The baseline's
     * temporary x5 is left out: the XWSUM version never writes it, so it would always differ.
     * For the dot-product pair it is the sum x10 and the final loop address and counter (x11, x12);
     * x6 and x7 are scratch registers the MAC version uses differently.
     * Every other workload compares all 32 registers.
     */
    public static Map<String, Integer> intendedOutputs(String workloadId, int[] registers) {
        Map<String, Integer> outputs = new LinkedHashMap<>();
        int[] selected = COMPARISON_WORKLOAD.equals(workloadId) ? new int[]{1, 2, 3}
                : DOT_PRODUCT_WORKLOAD.equals(workloadId) ? new int[]{10, 11, 12}
                : allRegisters();
        for (int register : selected) outputs.put("x" + register, registers[register]);
        return outputs;
    }

    private static int[] allRegisters() {
        int[] all = new int[32];
        for (int i = 0; i < 32; i++) all[i] = i;
        return all;
    }

    private ExamplePrograms() {
    }
}
