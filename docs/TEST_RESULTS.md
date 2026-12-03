# Integrated Test Results

**Project:** RISC-V Visualiser\
**Source revision:** `73e3754d73a59bf5136147877c5d86e18ddc728d`\
**Verification date:** 2026-12-03

## Automated verification

All ten automated suites passed against the source revision above. Tests cover the integrated application, rather than separate numbered contributions.

| Area | Recorded result |
|---|---|
| Processor | 14 groups passed: stage timing, overlap, stalls, branches, memory, reset, overflow and reference-model comparisons. |
| Processor interface | 7 groups passed: Step/Run/Pause/Reset, WB highlights, register formatting and execution termination. |
| Memory and performance | 1,105 checks passed: memory, formulas, Amdahl, saved comparisons and Swing panels. |
| Assembly parser | 154 checks passed. |
| XWSUM | 21,010 checks passed. |
| MAC | 2,985 checks passed. |
| Assembly editor | 73 checks passed, including automatic loading. |
| Custom datapath | 33 checks passed. |
| Run comparison | 29 checks passed, including both built-in pairs. |
| Workspace integration | 110 checks passed, including shared state and layout behavior. |

Counts include repeated/generated cases and are not counts of distinct architectural scenarios.

### Verification environment

The documentation review used OpenJDK 21.0.13.1 on Linux with Swing tests in headless mode. The environment's compiler lacks release-target support: the standard `java Build.java test` command stopped at `--release 21` with “release version 21 not supported”. Main and test sources were then compiled with the installed Java 21 compiler directly, and the same ten suites listed in `Build.java` were executed successfully. No application or build source was modified.

This run verifies the tests, not the native desktop window or the packaged-JAR launch. The repository also contains earlier recorded Windows checks, and the project's captured terminal output reports all ten suites passing through the standard build command. Do not treat this Linux run as a new Windows verification.

On a full Java 21 or newer JDK, reproduce the normal workflow from the project root:

```sh
java Build.java test
java Build.java
java -jar dist/RiscV-Visualiser.jar
```

## Representative results

| Case | Expected and verified result |
|---|---|
| Single ADDI | x1 becomes 5 at WB in cycle 5; x0 stays zero. |
| Memory load/store | 42 at byte address 100; bytes `2A 00 00 00`; LW returns 42 in x3. |
| Amdahl example | f = 0.5, s = 2 gives approximately 1.333×. |
| Amdahl boundaries | f = 0 gives 1×; f = 1 gives s; s = 1 gives 1×. |

At the assumed 100 MHz clock, the built-in comparison results are:

| Program | Cycles | Completed instructions | CPI | IPC | Time (μs) | Intended result |
|---|---:|---:|---:|---:|---:|---|
| Weighted sum with ADD | 15 | 5 | 3.000 | 0.333 | 0.150 | x3 = 50 |
| Weighted sum with XWSUM | 9 | 3 | 3.000 | 0.333 | 0.090 | x3 = 50 |
| Dot product with ADD loops | 272 | 125 | 2.176 | 0.460 | 2.720 | x10 = 70 |
| Dot product with MAC | 86 | 43 | 2.000 | 0.500 | 0.860 | x10 = 70 |

Measured speedups are 15/9 ≈ 1.667× and 272/86 ≈ 3.163×. Counts include setup, stalls and pipeline filling/draining. Both custom operations use one EX cycle in this educational model.

## Scope and limitations

- Saved comparisons validate completion, workload/input identifiers and selected register outputs. They do not compare every memory output or prove arbitrary program equivalence.
- Amdahl's 100-second/75-second bars are illustrative, independent of measured runs.
- No cross-check against RARS or physical hardware is claimed.
- Headless UI tests do not establish readability or interaction quality on every desktop. Recheck the packaged app on the submission machine after code changes.

Detailed cases: [Editor and custom ISA](EDITOR_AND_CUSTOM_ISA_TESTS.md), [Memory and performance](MEMORY_AND_PERFORMANCE_TESTS.md), [Processor](PIPELINE.md).
