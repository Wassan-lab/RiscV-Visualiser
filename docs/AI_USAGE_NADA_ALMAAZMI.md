# AI Usage Log — Nada Almaazmi

**Project:** RISC-V Visualiser
**Course:** CCEN 350 — Computer Architecture
**Tool:** Claude (Anthropic), used through Claude Code
**Dates:** 2026-11-28 to 2026-11-29

AI was used as a programming assistant for the editor, parser and custom ISA work: it wrote most of the code, tests and documentation listed below from my requests. I chose what to build, made the design decisions shown in section 2, and must be able to explain and defend every part in the viva.

> **Student verification:** the last column of the table in section 1 is for me to complete after I have run the tests myself, read the code and checked that I can explain it. Personal verification entries must be completed by Nada Almaazmi; automated results do not establish personal code review.

## 1. Prompt Log

Requests below are summaries of the recorded development prompts; contributor names and documentation links have been normalised for the final project.

| # | My request (summary) | What the AI produced | AI-side verification | Student verification |
|---|---|---|---|---|
| 1 | Read the project spec, our plan PDF and teammates' messages; list what we chose, what Nada Almaazmi must do and the deliverables. | Summary of marks, chosen modules (D and F), Nada Almaazmi tasks and deliverables, plus the state of the GitHub repository. | Read both documents and the repository. | Not recorded |
| 2 | Start on the parser; do not push anything to GitHub. | `AssemblyParser`, `ParseResult`, `ParseError` and `ParserChecks` (154 checks), on a local branch only. | Tests passed; parsed programs run on Nada Raslan's processor. | Not recorded |
| 3 | Implement XWSUM. | `InstructionEncoding` (encode/decode for all instructions, custom-0 opcode for XWSUM), XWSUM execution and decode fields in `Processor`, `XwsumChecks`. | 21,010 checks; baseline vs XWSUM = 15 vs 9 cycles. | Not recorded |
| 4 | Asked whether changing teammates' files is acceptable. | Explanation that integration requires small changes and a list of exactly what changed. | — | Not recorded |
| 5 | Build the assembly editor. | `AssemblyEditorPanel` (highlighting, live errors, Load, stage tags, undo), `ExamplePrograms`, `EditorChecks`. | Tests passed; screenshots of the real window inspected. | Not recorded |
| 6 | Build the XWSUM datapath animation. | Datapath view for the Custom instructions tab, `DatapathChecks`. | Tests passed; screenshots at each stage inspected. | Not recorded |
| 7 | Fix the baseline vs XWSUM comparison. | Intended-output selection per workload (temporary x5 excluded); `ComparisonChecks`. | 1.667× shown in the real Performance panel. | Not recorded |
| 8 | Asked whether XWSUM is useful, and for other instruction ideas. | Assessment of XWSUM (Zba-like, ×3 indexing; niche) and candidates that can be measured against the base subset (MAC, indexed load, decrement-and-branch, shift-add). | — | Not recorded |
| 9 | Add MAC while keeping XWSUM. | MAC (custom-0, funct3 001) in the model, parser, encoding, processor (including the accumulator hazard), datapath view and dot-product examples; `MacChecks`. | 2,985 checks; dot product 272 vs 86 cycles = 3.163×. | Not recorded |
| 10 | Write the documentation and wrap up. | `Build.java` runs all suites; this log, the report draft, the test results and the README update. | Historical development run: all 9 suites passed; the integrated build now contains 10 suites. | Not recorded |

## 2. Decisions I Made

- Assigned scope from the team plan: editor, parser, custom instruction, its animation and the example programs.
- Keep **XWSUM** (our team's original idea) and **add MAC** as a second custom instruction, after comparing alternatives.
- Work only on a local branch; nothing is pushed to GitHub until I say so.
- Order of work: parser, XWSUM, editor, animation, comparison, MAC, documentation.

## 3. Problems Found and Fixed During Development

These show where AI output needed testing and correction:

| Problem | How it was found | Fix |
|---|---|---|
| A colour constant named `ERROR` clashed with a Swing constant, so the editor did not compile. | Compiler error | Renamed to `ERROR_RED`. |
| Undo after replacing the whole text left the editor empty. | Found while writing the undo test | Grouped the remove and insert into one undoable edit. |
| The editor crashed in headless test runs (keyboard shortcut lookup). | Test failure | Used Ctrl directly when no screen is available. |
| Error messages and explanations did not wrap and were cut off. | Screenshots | Swing's HTML treats CSS pixel widths as 1.3× larger; widths now divided by 1.3. |
| Labels in the datapath diagram were hidden under boxes. | Screenshots | Labels are now drawn last; boxes moved. |
| A datapath test checked the panel only after the program finished. | Test failure (the panel was correct) | Test now checks the panel after every cycle. |
| The comparison never matched: all 32 registers were compared, including the baseline's temporary x5. | Analysis of the comparison code | Each workload declares its intended outputs. |
| The MAC stall explanation mentioned the accumulator even when MAC was waiting for x6. | Screenshot | The note now appears only when the accumulator is the cause. |

## 4. Verification and Limitations

- Automated tests cover the parser, custom ISA, editor, datapath and comparison cases. Integrated results are recorded in [Test results](TEST_RESULTS.md). Passing tests do not establish exhaustive coverage. See `EDITOR_AND_CUSTOM_ISA_TESTS.md`.
- Passing tests do not prove the design is the best one; the trade-offs are discussed in `EDITOR_AND_CUSTOM_ISA.md`, section 7.
- Standard encodings were not cross-checked in RARS.
- I must review the code myself and be ready to explain, in particular: the two-pass parser and branch offsets, the custom-0 encoding and funct3, why MAC needs a third read port and an accumulator hazard check, and why each measured speedup comes out as it does.
