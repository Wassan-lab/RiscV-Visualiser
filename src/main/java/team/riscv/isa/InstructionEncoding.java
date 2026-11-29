// Nada Almaazmi 100066099
// Nada Raslan 100065544
// Wassan Awadallah 100067154

package team.riscv.isa;

import team.riscv.model.Instruction;
import team.riscv.model.Instruction.Operation;

/**
 * 32-bit machine-code encoding and decoding for our instructions.
 *
 * The seven RV32I instructions use the standard RISC-V encodings, so their words
 * match what RARS shows in its "Code" column.
 *
 * XWSUM (custom extension, Module F):
 *   XWSUM rd, rs1, rs2   means   rd = rs1 + 3 * rs2   (low 32 bits kept)
 *
 *   R-type layout, like ADD and SUB:
 *   | funct7  | rs2   | rs1   | funct3 | rd    | opcode  |
 *   | 31..25  | 24..20| 19..15| 14..12 | 11..7 | 6..0    |
 *   | 0000000 |  rs2  |  rs1  |  000   |  rd   | 0001011 |
 *
 *   Opcode 0001011 is "custom-0", which the RISC-V specification reserves for
 *   non-standard extensions, so XWSUM can never clash with a standard instruction.
 *   Keeping the R-type layout means the decoder reads rd, rs1 and rs2 from the same
 *   bit positions as ADD; only the opcode check selects the custom datapath.
 *
 * MAC (second custom instruction, multiply-accumulate):
 *   MAC rd, rs1, rs2   means   rd = rd + rs1 * rs2   (low 32 bits kept)
 *
 *   | 0000000 |  rs2  |  rs1  |  001   |  rd   | 0001011 |
 *
 *   Same custom-0 opcode and R-type layout as XWSUM; funct3 = 001 tells them apart,
 *   just as funct3/funct7 tell ADD and SUB apart under the standard OP opcode.
 *   The rd field is used twice: as the accumulator read in ID and as the destination in WB.
 */
public final class InstructionEncoding {

    public static final int OPCODE_OP = 0b0110011;      // ADD, SUB
    public static final int OPCODE_OP_IMM = 0b0010011;  // ADDI
    public static final int OPCODE_LOAD = 0b0000011;    // LW
    public static final int OPCODE_STORE = 0b0100011;   // SW
    public static final int OPCODE_BRANCH = 0b1100011;  // BEQ, BNE
    public static final int OPCODE_CUSTOM_0 = 0b0001011; // XWSUM, MAC

    public static final int XWSUM_FUNCT3 = 0b000;
    public static final int XWSUM_FUNCT7 = 0b0000000;
    public static final int MAC_FUNCT3 = 0b001;
    public static final int MAC_FUNCT7 = 0b0000000;

    private InstructionEncoding() {
    }

    /** The fixed control fields of an operation, as the decoder sees them. */
    public record ControlFields(int opcode, int funct3, int funct7) {
    }

    /** opcode, funct3 and funct7 for an operation. funct7 is 0 where the format has none. */
    public static ControlFields controlFields(Operation operation) {
        return switch (operation) {
            case ADD -> new ControlFields(OPCODE_OP, 0b000, 0b0000000);
            case SUB -> new ControlFields(OPCODE_OP, 0b000, 0b0100000);
            case ADDI -> new ControlFields(OPCODE_OP_IMM, 0b000, 0);
            case LW -> new ControlFields(OPCODE_LOAD, 0b010, 0);
            case SW -> new ControlFields(OPCODE_STORE, 0b010, 0);
            case BEQ -> new ControlFields(OPCODE_BRANCH, 0b000, 0);
            case BNE -> new ControlFields(OPCODE_BRANCH, 0b001, 0);
            case XWSUM -> new ControlFields(OPCODE_CUSTOM_0, XWSUM_FUNCT3, XWSUM_FUNCT7);
            case MAC -> new ControlFields(OPCODE_CUSTOM_0, MAC_FUNCT3, MAC_FUNCT7);
        };
    }

    /** The 32-bit machine word for an instruction. */
    public static int encode(Instruction instruction) {
        Operation operation = instruction.operation();
        ControlFields c = controlFields(operation);
        int rd = Math.max(instruction.rd(), 0);
        int rs1 = instruction.rs1();
        int rs2 = Math.max(instruction.rs2(), 0);
        int imm = instruction.immediate();
        return switch (operation) {
            case ADD, SUB, XWSUM, MAC ->
                    c.funct7() << 25 | rs2 << 20 | rs1 << 15 | c.funct3() << 12 | rd << 7 | c.opcode();
            case ADDI, LW ->
                    (imm & 0xFFF) << 20 | rs1 << 15 | c.funct3() << 12 | rd << 7 | c.opcode();
            case SW ->
                    ((imm >> 5) & 0x7F) << 25 | rs2 << 20 | rs1 << 15 | c.funct3() << 12
                            | (imm & 0x1F) << 7 | c.opcode();
            case BEQ, BNE ->
                    ((imm >> 12) & 1) << 31 | ((imm >> 5) & 0x3F) << 25 | rs2 << 20 | rs1 << 15
                            | c.funct3() << 12 | ((imm >> 1) & 0xF) << 8 | ((imm >> 11) & 1) << 7 | c.opcode();
        };
    }

    /**
     * Rebuilds an Instruction from a machine word.
     * address and sourceLine are not part of the word, so the caller supplies them.
     * Throws IllegalArgumentException for a word that is not one of our eight instructions.
     */
    public static Instruction decode(int word, int address, int sourceLine) {
        int opcode = word & 0x7F;
        int rd = (word >>> 7) & 0x1F;
        int funct3 = (word >>> 12) & 0x7;
        int rs1 = (word >>> 15) & 0x1F;
        int rs2 = (word >>> 20) & 0x1F;
        int funct7 = (word >>> 25) & 0x7F;
        int none = Instruction.NONE;

        switch (opcode) {
            case OPCODE_OP -> {
                if (funct3 == 0 && funct7 == 0b0000000) return new Instruction(Operation.ADD, rd, rs1, rs2, 0, address, sourceLine);
                if (funct3 == 0 && funct7 == 0b0100000) return new Instruction(Operation.SUB, rd, rs1, rs2, 0, address, sourceLine);
            }
            case OPCODE_CUSTOM_0 -> {
                if (funct3 == XWSUM_FUNCT3 && funct7 == XWSUM_FUNCT7) {
                    return new Instruction(Operation.XWSUM, rd, rs1, rs2, 0, address, sourceLine);
                }
                if (funct3 == MAC_FUNCT3 && funct7 == MAC_FUNCT7) {
                    return new Instruction(Operation.MAC, rd, rs1, rs2, 0, address, sourceLine);
                }
            }
            case OPCODE_OP_IMM -> {
                if (funct3 == 0) return new Instruction(Operation.ADDI, rd, rs1, none, word >> 20, address, sourceLine);
            }
            case OPCODE_LOAD -> {
                if (funct3 == 0b010) return new Instruction(Operation.LW, rd, rs1, none, word >> 20, address, sourceLine);
            }
            case OPCODE_STORE -> {
                if (funct3 == 0b010) {
                    int imm = (word >> 25) << 5 | (word >>> 7) & 0x1F; // sign comes from bit 31
                    return new Instruction(Operation.SW, none, rs1, rs2, imm, address, sourceLine);
                }
            }
            case OPCODE_BRANCH -> {
                if (funct3 == 0b000 || funct3 == 0b001) {
                    int imm = (word >> 31) << 12            // imm[12], sign-extended
                            | ((word >>> 7) & 1) << 11      // imm[11]
                            | ((word >>> 25) & 0x3F) << 5   // imm[10:5]
                            | ((word >>> 8) & 0xF) << 1;    // imm[4:1]; imm[0] is always 0
                    Operation op = funct3 == 0 ? Operation.BEQ : Operation.BNE;
                    return new Instruction(op, none, rs1, rs2, imm, address, sourceLine);
                }
            }
            default -> {
            }
        }
        throw new IllegalArgumentException(String.format(
                "0x%08X is not a supported instruction (opcode %7s, funct3 %3s, funct7 %7s).", word,
                bits(opcode, 7), bits(funct3, 3), bits(funct7, 7)));
    }

    /** A value as a fixed-width binary string, for displays such as the datapath view. */
    public static String bits(int value, int width) {
        StringBuilder text = new StringBuilder(width);
        for (int bit = width - 1; bit >= 0; bit--) text.append((value >>> bit) & 1);
        return text.toString();
    }
}
