# Processor Interface

**Contributor:** Nada Raslan

The integrated Swing workspace places controls, pipeline and assembly editor on the left. Registers, Memory, Performance and Custom instructions appear in the right-hand detail tabs. The divider resizes the panes while retaining execution state.

## Running and trying examples

From the project root with a Java 21 or newer JDK:

```sh
java Build.java test
java Build.java run
```

- **Single ADDI:** Step five times. x1 becomes 0x00000005 / 5 only at WB; its row highlights blue.
- **Dependent arithmetic:** select the example and step until STALLED appears. It finishes with x1 = 5, x2 = 10 and x3 = 5.
- **Branch loop:** Run repeats the loop and finishes with x1 = 0 and x2 = 3. Pause stops playback; Reset clears execution while retaining the program.

Examples load immediately on selection. Valid editor changes load automatically; invalid code disables execution. Playback delays of 100, 300, 700 or 1200 ms change animation speed, not simulated cycle counts.

## Interface components

| Component | Responsibility |
|---|---|
| `UiTheme` | Shared colors, fonts, cards, buttons and scrolling styles. |
| `PipelinePanel` | Five stages, instruction/source information, operands and stall reasons. |
| `RegisterPanel` | x0–x31 in hexadecimal/signed decimal, with WB highlights. |
| `ProcessorPanel` | Step, Run, Pause, Reset, playback delay and snapshot callbacks. |
| `SimulationWorkspace` | Shared execution/detail layout and resizable panes. |
| `CombinedApp` | Final launcher and component wiring. |

## Integration rules

The single snapshot listener updates all dependent views on Swing's event-dispatch thread. Keep callbacks short; avoid blocking work. Loading, Reset, FINISHED and ERROR stop playback as appropriate. UI labels such as PAUSED describe playback without changing the processor's snapshot status enum.

Use the application launcher above; older standalone demo launchers are development utilities. See [Integration](INTEGRATION.md) and [Test results](TEST_RESULTS.md).

## Recorded AI assistance

Nada Raslan used ChatGPT/Codex on 2026-11-27 for the Swing panels, development launcher, tests and notes. Automated checks covered timing, register formatting, stalls, controls, termination and reset; offscreen previews were inspected. The original notes requested separate Windows interaction checks and personal code review. Those entries were not filled in this file and are not asserted here.
