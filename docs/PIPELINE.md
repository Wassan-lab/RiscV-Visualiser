# Processor and Pipeline

**Contributor:** Nada Raslan

The processor executes ADD, SUB, ADDI, LW, SW, BEQ and BNE, plus XWSUM and MAC, through IF, ID, EX, MEM and WB. Run `java Build.java test` for integrated verification and `java Build.java run` for the desktop application.

## Processor API

| Method | Purpose |
|---|---|
| `new Processor(memory)` | Connect the shared memory implementation. |
| `loadProgram(instructions)` | Validate/copy the program and reset execution and memory. |
| `step()` | Advance one simulated clock cycle and return a snapshot. |
| `snapshot()` | Read state without advancing execution. |
| `reset()` | Clear execution and memory while retaining the program. |
| `programSize()` | Return the number of static instructions. |

## Architectural behavior

- One independent ADDI passes through five cycles and writes its register only at WB. Independent sequences take N + 4 cycles.
- There is no forwarding. ID waits for pending writes in EX/MEM; WB values are visible to ID in the same cycle. An immediate dependency normally inserts two stalls.
- x0 ignores writes. A load into x0 still accesses memory and can report an invalid address.
- SW checks both the base and data operands. Memory access occurs at MEM; a load writes its register at WB.
- BEQ/BNE compare latched operands in EX. Fetching pauses during branch ID/EX and resumes after resolution; there is no speculative fetch or branch prediction.
- Branch offsets are bytes relative to the branch address. Taken targets must be four-byte aligned and within the loaded program, or exactly at its end to drain and finish.
- Stores and branches also count as completed at WB. Bubbles do not. FINISHED can retain the last WB instruction in the snapshot.
- XWSUM and MAC each use one EX cycle in this model. MAC reads its previous destination value as an accumulator and stalls on that additional dependency.
- Arithmetic wraps to the low 32 bits. Snapshots copy mutable state and assign each fetched instruction a distinct instance ID.
- Invalid accesses stop with ERROR; older effects already performed in that cycle remain. This is a fail-stop model, not architectural trap recovery.

## Verification and integration

Processor checks cover stage timing, overlap, hazards, memory, branches, reset, overflow, custom support and generated programs compared with a sequential reference. See [Test results](TEST_RESULTS.md). The application uses the shared `DataMemory`; test-only memory implementations are not used by the GUI.

Run is driven by a Swing timer, rather than an unbounded event-thread loop. Snapshot write maps describe completed effects and must not be replayed into memory.

## Recorded AI assistance

Nada Raslan used ChatGPT/Codex on 2026-11-27 for pipeline implementation, standalone checks and documentation. The original milestone was compiled/run with OpenJDK 21 using source/target 17; this is historical validation, not the final project's build target. Current builds target Java 21.

The original log requested the student's own test results, code review and explanation of stalls, branches and WB behavior. That personal verification was not recorded in these notes; it must not be inferred from automated results. No RARS cross-check is claimed.
