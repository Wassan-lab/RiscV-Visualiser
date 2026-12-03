# Assembly Editor, Parser and Custom ISA Extension

**Contributor:** Nada Almaazmi

**Course:** CCEN 350 — Computer Architecture
**Project:** Interactive RISC-V Architectural Visualiser
**Contribution:** Assembly Code Input & Parser (core feature) and Module F — Custom ISA Extension and Datapath

## 1. Overview

This part of the simulator covers everything between the text a user types and the instructions the processor executes, plus the custom instruction extension:

- An **assembly editor** with syntax highlighting, live error checking and pipeline-stage markers.
- A **two-pass parser** that turns RV32I assembly into the shared `Instruction` records used by the processor.
- **Module F**: two custom instructions, **XWSUM** and **MAC**, including their encoding, decoding, execution in the pipeline and an animated datapath view.
- **Example programs**, including two baseline-versus-custom comparison pairs measured with the Performance panel.

| Area | Main files |
|---|---|
| Editor | `ui/AssemblyEditorPanel.java` |
| Parser | `parser/AssemblyParser.java`, `ParseResult.java`, `ParseError.java` |
| Examples | `parser/ExamplePrograms.java` |
| Encoding and decoding | `isa/InstructionEncoding.java` |
| Custom execution | `cpu/Processor.java` (XWSUM and MAC cases, MAC accumulator hazard) |
| Datapath view | `ui/CustomDatapathPanel.java` |

## 2. Assembly Editor

The editor sits below the pipeline in the left pane of the integrated workspace.

- **Syntax highlighting:** instructions in blue, custom instructions (XWSUM, MAC) in purple, registers in teal, numbers in orange, comments in grey italics and label definitions in bold.
- **Live validation:** the text is parsed about 150 ms after typing stops. Each error gets a red underline at its exact position, a red line number, a light red line background and a hover tooltip. All errors are also listed under the editor; clicking one selects the faulty text.
- **Automatic loading:** valid edits load after a 150 ms typing pause. Editing pauses execution; Step and Run remain disabled until the current code is valid and loaded. Loading resets registers, memory and execution counters.
- **Pipeline-stage markers:** while the loaded program runs, small tags (IF, ID, EX, MEM, WB) beside the line numbers show which source line is in which stage. If the text is edited after loading, the tags are hidden, because they would no longer match the running program.
- **Examples:** selecting an example replaces the editor text and loads it immediately. Undo (Ctrl+Z) restores the previous text.

**Design choice:** highlighting uses a small separate lexer, while validity is decided only by the parser. This keeps colouring fast and tolerant of half-typed lines, while the parser remains the single source of truth for errors.

## 3. Parser

### 3.1 Accepted syntax

| Feature | Rule |
|---|---|
| Instructions | ADD, SUB, ADDI, LW, SW, BEQ, BNE, XWSUM, MAC (any letter case) |
| Registers | `x0`–`x31` and ABI names (`zero`, `ra`, `sp`, `t0`–`t6`, `s0`–`s11`, `fp`, `a0`–`a7`, …) |
| Immediates | Decimal, hexadecimal (`0x1F`) or binary (`0b101`), optional sign; 12-bit range −2048…2047 |
| Memory operands | `offset(register)`; `(x1)` means offset 0 |
| Labels | `name:` at the start of a line, alone or before an instruction; case-sensitive (as in RARS) |
| Branch targets | Labels only; the parser computes the byte offset |
| Comments | `#` to the end of the line |
| Directives | `.text`, `.globl` and `.global` are ignored so compatible text-only programs can be pasted; `.data`, `.word` etc. are rejected with an explanation |

### 3.2 Two passes

1. **Pass 1** reads every line, records each label with the address of the next instruction, and assigns instruction addresses 0, 4, 8, …
2. **Pass 2** builds each instruction now that every label is known. For branches it stores `immediate = target address − branch address`, as defined in the shared `Instruction.java`.

Two passes are required because a branch may refer to a label defined later (a forward branch).

### 3.3 Errors

The parser reports **every** error, not only the first, each with its line, column and length so the editor can underline the exact text. If there is any error, the result contains **no** instructions. Messages explain how to fix the problem, for example:

- `'x99' is not a register. Use x0 to x31 or a name such as zero, sp, t0, s1 or a0.`
- `The value 5000 is out of range. ADDI accepts -2048 to 2047.`
- `The label 'loop' is not defined. Did you mean 'Loop'? Labels are case-sensitive.`
- `'li' is a pseudo-instruction and isn't supported. Write ADDI rd, x0, value instead …`

The parser also rejects branch targets beyond the 13-bit branch range (−4096…4094 bytes), duplicate labels and malformed memory operands.

## 4. Custom ISA Extension (Module F)

Both custom instructions use the **custom-0** major opcode `0001011`, which the RISC-V specification reserves for non-standard extensions, so they cannot clash with standard instructions. Both use the R-type layout, so `rd`, `rs1` and `rs2` sit in the same bit positions as in ADD; funct3 tells the two apart.

| Field | funct7 [31:25] | rs2 [24:20] | rs1 [19:15] | funct3 [14:12] | rd [11:7] | opcode [6:0] |
|---|---|---|---|---|---|---|
| XWSUM | 0000000 | rs2 | rs1 | **000** | rd | **0001011** |
| MAC | 0000000 | rs2 | rs1 | **001** | rd | **0001011** |

Examples: `xwsum x3, x1, x2` = `0x0020818B`; `mac x10, x5, x6` = `0x0062950B`.

### 4.1 XWSUM — weighted sum

`XWSUM rd, rs1, rs2` computes `rd = rs1 + 3 × rs2` (low 32 bits).

- **Use:** address and index calculations with a ×3 scale, such as pixel addresses in 24-bit RGB images (`base + 3 × i`) or arrays with a three-byte stride. It follows the same idea as the official RISC-V Zba instructions `sh1add`/`sh2add`/`sh3add`, which combine a shift and an add for address generation.
- **Hardware (EX):** `rs2 << 1` (wiring only), an adder computing `2×rs2 + rs2`, and a second adder adding `rs1`. The result enters the EX result MUX on input 1, selected by `CustomSel = 1`.
- **Intermediate values** recorded for the animation: `doubledRs2`, `tripledRs2`, `result`.

### 4.2 MAC — multiply-accumulate

`MAC rd, rs1, rs2` computes `rd = rd + rs1 × rs2` (low 32 bits).

- **Use:** the core operation of dot products, digital filters (FIR), matrix multiplication and neural-network layers. Digital signal processors provide it as a single instruction for this reason.
- **Hardware (EX):** a multiplier computes `rs1 × rs2`, then an adder adds the accumulator (the old value of `rd`). The result enters the same MUX input.
- **Third register read:** MAC reads `rd` as well as writing it, so the register file needs a **third read port**. This is the main hardware cost of MAC beyond the multiplier.
- **New hazard:** because `rd` is also a source, MAC must stall in ID while an older instruction in EX or MEM is still writing that register (`Instruction.readsRd()` and the hazard check in `Processor.decode`). Without this check, two consecutive MACs into the same accumulator would read a stale value; a test (`MacChecks`) shows the correct sum 10 instead of the stale 5.
- **Intermediate values** recorded for the animation: `accValue` (old `rd`, read in ID), `product`, `result`.

### 4.3 Pipeline behaviour

Both instructions pass through IF, ID, EX, MEM and WB like ADD:

- **ID:** the decoder recognises custom-0, uses funct3 to choose the operation and sets `CustomSel = 1` and register write. Operands are read when they are ready.
- **EX:** the custom unit computes the result in one cycle.
- **MEM:** no memory access; the result passes through.
- **WB:** `rd` is written.

They follow the processor’s hazard policy: no forwarding, so a dependent instruction waits in ID until its producer reaches WB (two stall cycles for an immediately preceding producer).

## 5. Datapath Visualisation

The *Custom instructions* tab shows whichever custom instruction is in the pipeline (preferring EX, then ID, MEM, WB, IF).

- **Encoding bar:** the 32-bit word split into funct7, rs2, rs1, funct3, rd and opcode, with the fields the decoder checks highlighted after decode, plus the machine word in hexadecimal.
- **Datapath:** five stage columns with pipeline registers, instruction memory, decoder, register file, the unused ALU (greyed), the custom unit, the result MUX (with the dashed `CustomSel` control line from the decoder), the unused data memory (greyed) and write-back.
- **Animation:** the parts used in the current stage are highlighted. In EX the three steps (XWSUM: shift, triple, add; MAC: multiply, accumulate, select) light up one after another. A stall turns the register file orange with a *waiting* badge.
- **Explanation:** one sentence per cycle describing the step with real values, for example `1) multiply x5 × x6: 1 × 5 = 5; 2) add the accumulator x10: 0 + 5 = 5`.

All values come from the processor's snapshots; the view performs no calculations of its own, so it always matches the simulator.

## 6. Measured Performance

Each pair uses identical inputs and is compared on its intended outputs only (temporary registers excluded), using the run comparison and a 100 MHz modelled clock.

| Pair | Baseline | Custom | Measured speedup |
|---|---|---|---|
| `x3 = x1 + 3 × x2` (x1 = 20, x2 = 10) | 3 ADDs: 15 cycles, 5 instructions | XWSUM: 9 cycles, 3 instructions | **1.667×** |
| Dot product of [1, 2, 3, 4] and [5, 6, 7, 8] | Multiply by repeated addition: 272 cycles, 125 instructions | MAC: 86 cycles, 43 instructions | **3.163×** |

**Why XWSUM is faster:** the baseline's three ADDs depend on each other, and without forwarding each waits two cycles: 5 instructions + 4 fill/drain + 6 stall cycles = 15. The XWSUM version has 3 instructions + 4 + 2 stall cycles = 9.

**Why MAC is faster:** the base subset has no multiply, so the baseline multiplies by adding `a[i]` to itself `b[i]` times. Its instruction count grows with the values (125 instructions for b = 5…8), while the MAC loop is a fixed 6 instructions per element (43 in total).

**Measured versus theoretical:** the Amdahl calculator predicts `S = 1 / ((1 − f) + f / s)` from an assumed affected fraction `f` and local speedup `s`. The measured speedup instead comes from real cycle counts, which include stalls and pipeline filling. The calculator uses user-supplied assumptions and does not derive them automatically from these runs.

## 7. Trade-offs and Limitations

- **Single-cycle multiplier:** MAC finishes EX in one cycle. Real multipliers usually take several cycles or are pipelined; this simplification keeps the pipeline unchanged and is stated here explicitly.
- **Speedup depends on the pipeline:** part of XWSUM's gain comes from the stalls a no-forwarding pipeline adds between dependent ADDs. With forwarding the gain would be closer to the instruction-count ratio.
- **MAC baseline:** multiplying by repeated addition only works for a positive multiplier, so the example vectors are positive. This also makes the baseline unusually slow; a processor with the RV32M `MUL` instruction would narrow the gap.
- **XWSUM is specialised:** it helps only code with a ×3 pattern.
- **Hardware cost:** XWSUM adds two adders; MAC adds a multiplier, an adder and a third register-file read port.
- **Parser scope:** no pseudo-instructions, numeric branch offsets or data directives; memory is initialised by the program itself (ADDI + SW).

## 8. Integration

The editor and custom ISA connect to the processor and performance views through the shared model:

| File | Change |
|---|---|
| `model/Instruction.java` (shared) | Added `MAC`; added `readsRd()` and `isCustom()` |
| `model/ProcessorSnapshot.java` (shared) | Documented the MAC value names (comment only) |
| `cpu/Processor.java` (Nada Raslan) | Removed the XWSUM rejection; added XWSUM and MAC execution, decode fields and the MAC accumulator hazard check |
| `cpu/ProcessorChecks.java` (Nada Raslan) | The check that XWSUM is *rejected* now checks that it is accepted |
| `ui/PipelinePanel.java` (Nada Raslan) | Formats MAC and shows `accValue` |
| `ui/CombinedApp.java` (Wassan Awadallah) | Connects automatic editor loading, the custom datapath and comparisons using each workload’s intended outputs |
| `Build.java` (Wassan Awadallah) | `java Build.java test` runs all ten test suites |

The integrated test suites cover the processor, memory, editor, custom ISA, displays and shared workspace.

## 9. Testing

See `EDITOR_AND_CUSTOM_ISA_TESTS.md`. The integrated build runs ten suites, including parser, custom-instruction, editor, datapath and comparison tests.


Comparison validation checks workload/input identifiers and selected register outputs. It does not prove equivalence of arbitrary edited programs or compare all memory outputs.
