# RISC-V Visualiser

**CCEN 350 | Computer Architecture & Organization**\
**Final Project:** Interactive RISC-V Architectural Visualizer & Simulator

**Team members:** Nada Raslan 100065544, Wassan Awadallah 100067154, Nada Almaazmi 100066099

**Project Identifier:** CCEN350_Risc-V_Visualizer

## Project Overview

RISC-V Visualiser is a Java-based desktop application designed to demonstrate the internal operation of an RV32I processor through an interactive graphical interface.

The application allows users to observe instruction execution across a five-stage pipeline, inspect register and memory values, and analyze processor performance.

The project is developed using Java Swing.

The workspace uses one side-by-side layout. The left pane keeps the execution
controls, all five pipeline stages in one row, status and assembly editor visible
without page scrolling. The right pane contains Registers, Memory, Performance
and Custom instructions tabs. Drag the divider left or right to change pane
widths while retaining the program, execution state and selected detail tab.
Stage cards resize together; one continuous table lists x0–x31 and diagrams scale to fit.
Long code, tables and performance forms can still scroll within their own views.
In a shallow pane, the custom-instruction view collapses its encoding section to
give the live diagram more space. Use the Encoding checkbox to expand it.


## Selected Specialisations

Our project implements two advanced modules:

- **Module D — Performance and Amdahl’s Law Engine:** execution metrics, an interactive theoretical speedup calculator, and measured comparisons between completed runs.
- **Module F — Custom ISA Extension and Datapath:** XWSUM and MAC custom instructions, with decoding and datapath visualisation.


## Features

### Assembly Editor and Parser
- Editor with syntax highlighting for instructions, registers, numbers, labels and comments.
- Supports ADD, SUB, ADDI, LW, SW, BEQ, BNE and the custom XWSUM and MAC.
- Registers as x0–x31 or ABI names; decimal, hexadecimal and binary immediates; labels for branches.
- Selecting an example updates and loads it immediately; valid edits load automatically
  after a 150 ms typing pause. Loading resets execution, registers and memory.
- Live error checking: red underlines, an error list and clear messages. Editing pauses
  execution; Step/Run stay disabled until the current code is valid and loaded.
- Tags beside the line numbers show which pipeline stage each line is in while it runs.
- Built-in example programs, including two baseline-versus-custom comparison pairs.

### 1. Processor Visualisation
- Five-stage pipeline: IF, ID, EX, MEM, and WB.
- Step, Run, Pause, and Reset controls.
- Cycle-by-cycle instruction execution.
- Pipeline stalls and instruction dependencies.
- Register file displaying x0–x31 in hexadecimal and signed decimal.

### 2. Data Memory Inspector
- Byte-addressable memory with word-aligned access.
- Little-endian memory representation.
- Hexadecimal and signed decimal word values.
- Address navigation.
- Real-time highlighting of memory writes during SW instructions.

### 3. Performance and Amdahl's Law
- Live cycle count and completed instruction count.
- CPI and IPC calculations.
- Simulated execution time.
- Interactive Amdahl's Law calculator.
- Baseline and improved-run comparison.
- Measured speedup and execution-time visualisation.

### 4. Custom ISA Extension
Two custom instructions in the RISC-V custom-0 opcode space (`0001011`), R-type format:

| Instruction | Operation | funct3 | Example word |
|---|---|---|---|
| `XWSUM rd, rs1, rs2` | rd = rs1 + 3 × rs2 | 000 | `xwsum x3, x1, x2` = `0x0020818B` |
| `MAC rd, rs1, rs2` | rd = rd + rs1 × rs2 (multiply-accumulate) | 001 | `mac x10, x5, x6` = `0x0062950B` |

- The Custom instructions tab animates decoding (opcode, funct3, CustomSel) and the EX datapath step by step with the processor's real values.
- MAC reads rd as its accumulator, so it uses a third register read port and stalls until that register is up to date.
- Measured with the built-in examples at a 100 MHz modelled clock:

| Comparison | Baseline | Custom | Speedup |
|---|---|---|---|
| x1 + 3 × x2 | 15 cycles (3 ADDs) | 9 cycles (XWSUM) | 1.667× |
| Dot product of two 4-element vectors | 272 cycles (multiply by repeated addition) | 86 cycles (MAC) | 3.163× |

To compare: open the baseline example, Run, then *Save baseline* in the Performance tab; open the custom example, Run, then *Save improved*.

## Technologies

- Java 21-compatible source code
- Java Swing
- Git and GitHub

## Build and Run

A Java Development Kit (JDK) version 21 or newer is required.

From the project directory, run:

```bash
java Build.java test
```

To build the executable JAR:

```bash
java Build.java
```

To launch the application:

```bash
java Build.java run
```

Alternatively, after building:

```bash
java -jar dist/RiscV-Visualiser.jar
```

## Testing

`java Build.java test` builds the project and runs all ten test suites. The current implementation has passed:

- 14 processor test groups and 7 processor UI test groups.
- 1,105 memory, performance, Amdahl's Law, comparison, and Swing checks.
- 154 parser, 21,010 XWSUM, 2,985 MAC, 73 editor, 33 datapath-view and 29 comparison checks (including automatic-loading integration).
- Workspace integration checks cover shared memory and custom-instruction updates,
  layout changes during Run, and scrolling at desktop and smaller window sizes.

Manual integration tests have also verified memory stores and loads, register updates, memory reset, performance metrics, the editor, the custom-instruction animation and both completed-run comparisons.

Details: [Documentation index](docs/README.md) and [integrated test results](docs/TEST_RESULTS.md).

## Shared Model Files

- `Instruction.java` — Represents an instruction shared between the parser and processor, including the custom XWSUM and MAC.
- `ProcessorSnapshot.java` — Contains processor state, pipeline information, register values, and execution counters.
- `MemoryAccess.java` — Defines the interface for memory reading, writing, resetting, and snapshots.

## Development Status

All components are integrated and tested: the assembly editor and parser, the processor and register display, the data-memory inspector, the performance and Amdahl's Law engine, and the custom ISA extension (XWSUM and MAC) with its datapath view.

## Contributions & AI Usage

**Nada Raslan**
Code: Processor engine, five-stage pipeline, register file and display, execution controls, UI layout, and automated tests
Report: Introduction, Processor, pipeline, registers, Trade-offs and limitations
AI Usage: ChatGPT/Codex for code generation, UI design, and test creation

**Wassan Awadallah**
Code: Data memory, performance metrics, Amdahl’s Law calculator, measured run comparison and automated tests, performance tab
Report: Memory and Performance, Testing and Results
AI Usage: ChatGPT/Codex for code generation, debugging, and UI fixes

**Nada Almaazmi**
Code: Assembly editor, two-pass assembly parser, custom instructions, animated custom-instruction datapath, example programs, baseline-versus-custom speedup comparisons
Report: System Architecture, Assembly editor and custom instruction
AI Usage: Claude code was used for code generation and initial testing.

## Submission Contents

- Demonstration video
- Presentation video
- Presentation slides (PDF)
- Technical report (PDF)
- Source code, configuration, examples and tests
- Executable application (JAR)
- AI usage prompt log
- README with build and run instructions
