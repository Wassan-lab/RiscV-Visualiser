# Application Integration

The application combines the editor/parser, processor, registers, memory, performance analysis and custom-instruction datapath in one workspace.

## Entry point and shared state

`CombinedApp` is the executable entry point. It creates one `DataMemory` instance shared by the processor and memory inspector. `SimulationWorkspace` places execution and the editor on the left, with Registers, Memory, Performance and Custom instructions tabs on the right.

The processor snapshot listener refreshes the memory/performance views, editor stage markers and custom datapath after each step, load and reset. Do not replay snapshot write events into memory: the processor has already performed those writes.

Valid editor changes load automatically after a typing pause. Selecting an example loads it immediately. Loading stops playback and resets execution and memory. Invalid edits disable execution until corrected.

## Memory and timing

- LW and SW access shared memory at MEM; register results commit at WB.
- Word accesses must be aligned and within the 4096-byte memory.
- Memory write highlights represent the current cycle, including same-value stores.
- CPI and IPC use the processor’s cycle and completed-instruction counters.
- Simulated time uses an assumed 100 MHz clock; playback delay does not change it.
- Swing updates run on the event-dispatch thread. Run advances one cycle per timer event and stops on FINISHED or ERROR.

## Custom instructions and comparisons

XWSUM and MAC are decoded and executed by the processor. The custom datapath uses snapshot operands and intermediate values; MAC also reads its destination as an accumulator and checks that dependency.

After successful completion, the application supplies the workload identifier, input identifier and selected intended outputs to the Performance panel. Saved baseline and improved runs remain available when the next example loads.

| Pair | Intended result | Baseline cycles | Custom cycles | Speedup |
|---|---|---:|---:|---:|
| Weighted sum with ADD / XWSUM | x3 = 50 | 15 | 9 | 1.667× |
| Dot product with ADD loops / MAC | x10 = 70 | 272 | 86 | 3.163× |

The comparison checks identifiers and selected register outputs. It does not validate every memory output or prove arbitrary edited programs equivalent. Amdahl’s calculator is independent of saved runs.

## Build and verify

Use a full Java 21 or newer JDK from the repository root:

```sh
java Build.java test
java Build.java
java Build.java run
```

The package is `dist/RiscV-Visualiser.jar`; launch it with `java -jar dist/RiscV-Visualiser.jar`. No separate milestone ZIP installation is needed.

See [Test results](TEST_RESULTS.md) for recorded verification. Recheck the packaged desktop app on the submission machine after later code changes.
