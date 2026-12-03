# Project Documentation

These guides describe the integrated RISC-V Visualiser. Start the application using the [repository build/run instructions](../README.md#build-and-run).

## Technical guides

| Document | Contents |
|---|---|
| [Integration](INTEGRATION.md) | Entry point, shared state, snapshots, automatic loading and comparisons. |
| [Processor and pipeline](PIPELINE.md) | Five-stage execution, stalls, branches, register timing and reset. |
| [Processor interface](PROCESSOR_UI.md) | Controls, examples and snapshot callbacks. |
| [Interface design](UI_DESIGN.md) | Current workspace, styling and historical preview context. |
| [Editor and custom ISA](EDITOR_AND_CUSTOM_ISA.md) | Parser, syntax, XWSUM/MAC encodings and datapath. |
| [Memory and performance](MEMORY_AND_PERFORMANCE.md) | Memory model, metrics, Amdahl and measured speedup. |

## Verification

- [Integrated test results](TEST_RESULTS.md): source revision, environment, all ten suites and measured results.
- [Editor and custom ISA cases](EDITOR_AND_CUSTOM_ISA_TESTS.md).
- [Memory and performance cases](MEMORY_AND_PERFORMANCE_TESTS.md).

The PNG preview in this folder shows an earlier processor-only interface; it is not a screenshot of the final application.

## Contributions and AI assistance

| Contributor | Main areas |
|---|---|
| Nada Raslan | Processor, pipeline, registers, execution controls, shared layout and related tests. |
| Nada Almaazmi | Assembly editor/parser, XWSUM/MAC, encoding, custom datapath, examples and related tests. |
| Wassan Awadallah | Memory inspector, performance metrics, Amdahl, comparison engine, Performance interface and related tests. |

AI assistance is recorded in [Nada Almaazmi's log](AI_USAGE_NADA_ALMAAZMI.md), [Wassan's log](AI_USAGE_WASSAN.md), and the recorded-assistance sections of the processor/interface guides for Nada Raslan. Personal-review entries not recorded in the original logs remain unverified; the documentation cleanup does not fill them on anyone's behalf.

These technical guides support the final report and AI prompt log; they are not substitutes for the submitted deliverables listed in the repository README.
