# Member 2 — Test Results and Verification

**Project:** RISC-V Visualiser
**Course:** CCEN 350 — Computer Architecture
**Test environment:** Windows 11, Java (Temurin) JDK 21.0.13
**Status:** Editor, parser, XWSUM, MAC, datapath view and comparisons tested; all team suites pass.

## 1. Automated Testing

All suites run with one command:

```powershell
java Build.java test
```

| Suite | Owner | Result |
|---|---|---|
| `cpu.ProcessorChecks` | Member 1 | All 14 check groups passed |
| `ui.UiChecks` | Member 1 | All 7 check groups passed |
| `tests.Member3Tests` | Member 3 | 1,105 checks passed |
| `parser.ParserChecks` | Member 2 | 154 checks passed |
| `isa.XwsumChecks` | Member 2 | 21,010 checks passed |
| `isa.MacChecks` | Member 2 | 2,985 checks passed |
| `ui.EditorChecks` | Member 2 | 66 checks passed |
| `ui.DatapathChecks` | Member 2 | 33 checks passed |
| `ui.ComparisonChecks` | Member 2 | 29 checks passed |

Large check counts come from generated cases (for example, 20,000 random encode/decode round trips) and should not be read as that many distinct scenarios.

## 2. Parser Verification

| Case | Input | Expected | Result |
|---|---|---|---|
| All formats | `add`, `sub`, `addi`, `lw`, `sw`, `xwsum`, `mac`, `beq`, `bne` | Fields match `Instruction.java` (SW: rs1 = base, rs2 = value) | Passed |
| Register names | `x0`–`x31` and all ABI names, `fp` = x8 | Correct register numbers | Passed |
| Bad registers | `x32`, `x01`, `t7`, `s12`, `a8` | Error "not a register" | Passed |
| Immediate range | `2047`, `-2048` accepted; `2048`, `-2049`, `0x800` rejected | Range −2048…2047 | Passed |
| Number formats | `0x7FF`, `-0x10`, `0b101`, `+5` | 2047, −16, 5, 5 | Passed |
| Memory operands | `8(sp)`, `(x2)`, `0( x2 )`, `-4 (x2)` | Correct base and offset | Passed |
| Forward and backward branches | `loop:` before / `done:` after | Offset = target − branch address | Passed |
| Branch range | Label 4,100 bytes ahead | Error "too far" | Passed |
| Labels | Duplicate, case mismatch, starting with a digit | Clear error; "Did you mean 'Loop'?" | Passed |
| Pseudo-instructions | `li`, `mv`, `nop` | Error with the base-instruction replacement | Passed |
| Several errors | Three bad lines | Three errors, sorted by line, no instructions returned | Passed |
| Error positions | `add x1, x99, x3` | Column 8, length 3 | Passed |
| End to end | Parsed loop, SW/LW and branch programs on the processor | Expected registers and memory | Passed |

## 3. Custom Instruction Verification

### 3.1 Encoding

| Instruction | Expected word | Result |
|---|---|---|
| `add x1, x2, x3` | `0x003100B3` | Passed |
| `sub x4, x5, x6` | `0x40628233` | Passed |
| `addi x1, x0, -1` | `0xFFF00093` | Passed |
| `lw x9, 16(x10)` | `0x01052483` | Passed |
| `sw x11, -8(x12)` | `0xFEB62C23` | Passed |
| `beq x1, x2, +8` | `0x00208463` | Passed |
| `bne x1, x0, -4` | `0xFE009EE3` | Passed |
| `xwsum x3, x1, x2` | `0x0020818B` (custom-0, funct3 000) | Passed |
| `mac x10, x5, x6` | `0x0062950B` (custom-0, funct3 001) | Passed |

The standard words were checked against the RISC-V encoding rules. Unsupported words (all zeros, MUL, LH, JAL, custom-0 with funct3 = 010) are rejected by the decoder.

### 3.2 Execution

| Case | Expected | Result |
|---|---|---|
| XWSUM with 300+ random 32-bit inputs, including overflow | `(int)(rs1 + 3L × rs2)` | Passed |
| MAC with 300+ random 32-bit inputs, including overflow | `(int)(rd + (long) rs1 × rs2)` | Passed |
| XWSUM with rs1 = rs2, rd = rs1, rd = rs2, rs1 = x0 | 4 × x1, overwrites, 3 × rs2 | Passed |
| MAC with rd = rs1, rd = rs1 = rs2, rd = x0 | 15, 12, x0 stays 0 | Passed |
| Two MACs into one accumulator | 100 + 12 + 12 = 124 | Passed |
| Latency | One XWSUM or MAC: 5 cycles, same as ADD | Passed |
| XWSUM data hazards | Stalls on rs1, rs2 and for consumers of rd (8 cycles for two instructions) | Passed |
| MAC accumulator hazard | `addi x10…` then `mac x10…` stalls; two MACs into x10 stall; into x10 and x11 do not | Passed |
| Hazard correctness | `mac x10` twice with 1 × 5 gives 10, not the stale 5 | Passed |
| Pipeline values | ID: opcode, funct3, CustomSel, rs1/rs2 (and accValue for MAC); EX: intermediate values and result | Passed |

## 4. Editor, Datapath View and Comparison

| Area | Case | Result |
|---|---|---|
| Editor | Highlighting colours for instructions, XWSUM/MAC, registers, numbers, comments and labels | Passed |
| Editor | Errors list every problem and disable Load; fixing the code enables it | Passed |
| Editor | Load sends exactly the parsed program and the right workload name | Passed |
| Editor | Stage tags follow the pipeline using editor line numbers; hidden after edits | Passed |
| Editor | Undo restores the previous text, not just colours | Passed |
| Datapath | XWSUM and MAC followed through IF → ID (stall) → EX → MEM → WB with real values | Passed |
| Datapath | Accumulator note shown only when MAC waits for its accumulator | Passed |
| Datapath | EX preferred when two custom instructions are in flight | Passed |
| Datapath | Painting every state, including extreme register numbers | Passed |
| Comparison | XWSUM pair in the real Performance panel: 1.667× | Passed |
| Comparison | MAC dot-product pair in the real Performance panel: 3.163× | Passed |
| Comparison | Saving in either order works; edited inputs and mixed workloads are rejected | Passed |

## 5. Measured Results

| Program | Cycles | Instructions | CPI | Result |
|---|---|---|---|---|
| x1 + 3×x2 with ADD (baseline) | 15 | 5 | 3.00 | x3 = 50 |
| x1 + 3×x2 with XWSUM | 9 | 3 | 3.00 | x3 = 50 |
| Dot product with ADD loops (baseline) | 272 | 125 | 2.18 | x10 = 70 |
| Dot product with MAC | 86 | 43 | 2.00 | x10 = 70 |

Measured speedups at the 100 MHz modelled clock: **1.667×** (XWSUM) and **3.163×** (MAC).

## 6. Manual Verification in the Application

The complete application was launched and driven through its real window (Step, Open example, Save baseline, Save improved), and screenshots were inspected:

- The editor shows highlighting, red underlines, the error list and a disabled Load button for invalid code.
- Stage tags beside the line numbers follow the pipeline.
- The Custom instructions tab shows XWSUM and MAC decode, stalls and the EX steps with correct values.
- The Performance tab shows the measured speedups and comparison bars for both pairs.

## 7. Not Yet Verified

- The standard instruction encodings have not been cross-checked inside RARS. XWSUM and MAC cannot be run in RARS because they are custom.
- The parser was not tested with programs copied from RARS beyond the supported subset.
- The final JAR was launched on one Windows machine only.
