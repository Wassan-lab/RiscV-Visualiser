# Interface Design

**Initial processor styling:** Nada Raslan\
**Performance refinements:** Wassan Awadallah\
**Editor and custom datapath:** Nada Almaazmi

The final application uses white cards, a pale-blue background, blue accents and shared typography from `UiTheme`. Stage cards, editor and live detail views share one execution state.

## Current layout

- Controls and all five pipeline stages stay above the editor in the left pane.
- The right pane contains Registers, Memory, Performance and Custom instructions.
- Registers form one continuous x0–x31 table; blue indicates a write at WB.
- Memory displays four bytes per aligned word and highlights stores for the current cycle.
- Performance separates current-run metrics, measured comparisons and the independent Amdahl calculator.
- The custom datapath scales to its pane. Its encoding section can collapse in a shallow view.
- Resizing keeps execution state. Long code, tables and forms scroll within their own views.

Run `java Build.java run` to inspect the current application. No separate theme ZIP is required.

## Historical preview

[white-blue-preview.png](white-blue-preview.png) is an early processor-only preview from 2026-11-27. It documents the original styling, not the final integrated workspace or current test evidence. The earlier split register banks and read-only assembly preview have been replaced by the layout above.

## Recorded AI assistance

Nada Raslan used ChatGPT/Codex for the original minimal white-and-blue restyle. The recorded request was: “okay lets focus on my part and change its aesthetics, make it more minimalistic, white & blues, and more organized”. Changes covered the theme, processor UI classes, presentation tests, notes and preview.

Original verification used automated UI checks and offscreen visual inspection. The original personal Windows verification entry was not completed in these notes. Subsequent Performance-tab assistance is summarised in [Wassan's AI log](AI_USAGE_WASSAN.md); editor/custom-datapath assistance is in [Nada Almaazmi's AI log](AI_USAGE_NADA_ALMAAZMI.md).
