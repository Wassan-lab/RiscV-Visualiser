# Memory and Performance Test Results

**Contributor:** Wassan Awadallah

**Project:** RISC-V Visualiser  
**Course:** CCEN 350 — Computer Architecture  
**Recorded manual environment:** Windows, Java JDK 25.0.2  
**Status:** Integrated memory and performance checks passed; see [Test results](TEST_RESULTS.md) for the full application.

## 1. Automated Testing

Run the full suite with `java Build.java test`. Memory and performance coverage includes valid and invalid accesses, little-endian values, reset, snapshots, CPI/IPC/time, Amdahl boundary cases, comparison validation and display updates. [Test results](TEST_RESULTS.md) records the integrated run.

## 2. Data Memory Verification

The Data Memory Inspector was tested using a four-instruction program:

```asm
ADDI x1, x0, 100
ADDI x2, x0, 42
SW x2, 0(x1)
LW x3, 0(x1)
```

The following results were observed:

| Test | Expected Result | Observed Result |
|---|---|---|
| Store address | `0x0064` | `0x0064` |
| Stored bytes | `2A 00 00 00` | `2A 00 00 00` |
| Hexadecimal word | `0x0000002A` | `0x0000002A` |
| Signed decimal word | `42` | `42` |
| Loaded register x3 | `42` | `42` |
| SW highlighting | Memory row highlighted | Passed |
| Memory reset | Word returns to zero | Passed |

These results verify the shared-memory connection between the processor and the memory inspector for the tested program.

## 3. Performance Metrics Verification

The Memory Load / Store program completed in 10 simulated cycles with four completed instructions at the configured 100 MHz clock frequency.

| Metric | Expected | Observed |
|---|---|---|
| Cycles | 10 | 10 |
| Completed instructions | 4 | 4 |
| CPI | 2.500 | 2.500 |
| IPC | 0.400 | 0.400 |
| Simulated execution time | 0.100 µs | 0.100 µs |
| Processor status | FINISHED | FINISHED |

The calculations were verified using:

$$
CPI = \frac{10}{4} = 2.5
$$

$$
IPC = \frac{4}{10} = 0.4
$$

$$
T = \frac{10}{100,000,000} = 10^{-7}\ \text{s} = 0.100\ \mu\text{s}
$$

The execution time represents simulated processor time, not the real elapsed time of the Java application.

## 4. Amdahl's Law Verification

The interactive calculator was tested using 50% affected execution time and a local improvement factor of 2.

$$
S = \frac{1}{(1-0.5)+\frac{0.5}{2}} \approx 1.333
$$

**Observed result:** `1.333×`

The slider and improvement-factor control update the theoretical result interactively.

## 5. Measured Speedup Comparison

At the same assumed 100 MHz clock:

| Pair | Baseline cycles / time | Custom cycles / time | Intended result | Speedup |
|---|---|---|---|---|
| ADD / XWSUM | 15 / 0.150 µs | 9 / 0.090 µs | x3 = 50 | 1.667× |
| ADD loops / MAC | 272 / 2.720 µs | 86 / 0.860 µs | x10 = 70 | 3.163× |

The comparison divides baseline time by custom time. The saved results and bars use completed runs with matching workload/input identifiers and selected outputs. Incomplete runs and specified mismatches are rejected. Memory-output equivalence for arbitrary edited programs is not checked.

## 6. GUI and Integration Verification

Manual testing confirmed that:

- Processor steps update the Memory and Performance tabs.
- Switching tabs preserves the simulation state.
- Register values update after instruction completion.
- Memory writes are highlighted during the relevant processor cycle.
- Reset clears memory and performance counters.
- The application builds and launches as `RiscV-Visualiser.jar`.
- The interface uses a consistent blue-and-white tabbed design.

## 7. Scope of Evidence

The parser, custom instructions, datapath and both comparisons are integrated and covered by the recorded automated tests. Passing these cases does not prove correctness for every program or desktop configuration. Repeat the build, packaged-app launch and demonstration examples on the final submission machine after code changes. No RARS cross-check is claimed.
