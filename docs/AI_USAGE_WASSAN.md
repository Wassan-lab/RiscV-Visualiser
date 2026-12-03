# AI Usage Log — Wassan Awadallah

**Project:** RISC-V Visualiser  
**Course:** CCEN 350 — Computer Architecture  
**Tool:** ChatGPT / Codex

ChatGPT/Codex was used to generate and revise Java code, suggest implementation approaches, explain errors, prepare tests and improve documentation. The assistance focused on data memory, performance analysis and their integration with the simulator.

## Code Assistance and Verification

| Area | AI Assistance | Verification |
|---|---|---|
| Data memory | Generated and refined the byte-array memory implementation, little-endian word reads/writes, alignment and bounds validation, reset and memory snapshots. | Automated tests checked valid and invalid accesses, stored values, reset and independent snapshots. |
| Memory inspector | Helped implement the byte/word table, hexadecimal and signed-decimal display, address navigation and highlighting of current-cycle stores. | Display tests and the load/store example checked the stored bytes, highlighted address and loaded value. |
| Performance metrics | Helped implement cycle and completed-instruction displays, CPI, IPC and simulated execution time, including handling undefined ratios. | Values were checked against processor counters and calculations using the assumed 100 MHz clock. |
| Amdahl’s Law | Generated calculator logic and interactive controls, then helped clarify the theoretical result and illustrative Before/After bars. | Tests checked the formula and boundary cases, including 50% improved by 2× giving approximately 1.333× overall speedup. |
| Run comparison | Helped implement saving completed runs, validating identifiers and selected outputs, calculating measured speedup and displaying comparison bars. | Automated comparison tests and built-in examples verified XWSUM’s 1.667× and MAC’s 3.163× speedups. |
| Integration and interface | Helped connect memory/performance views to processor snapshots, troubleshoot build issues and improve Performance tab spacing, labels and separation of measured and theoretical results. | Integrated tests and desktop example runs checked updates and interaction. |


## Limitations

Passing tests supports the tested cases rather than proving correctness for every program. Run comparison checks identifiers and selected register outputs; it does not verify every memory output of arbitrary edited programs. Performance results use the simulator’s timing assumptions.

This document summarises AI assistance. The separate submission prompt log records the relevant requests and responses.
