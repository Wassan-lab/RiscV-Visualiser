// Nada Almaazmi 100066099
// Nada Raslan 100065544
// Wassan Awadallah 100067154

package team.riscv.parser;

import java.util.List;
import java.util.Map;

import team.riscv.model.Instruction;

/**
 * What the parser produced from the editor text.
 * If there is any error, instructions is empty, so a broken program is never half-loaded.
 * labels maps each label name to its byte address.
 */
public record ParseResult(List<Instruction> instructions, List<ParseError> errors, Map<String, Integer> labels) {

    public ParseResult {
        instructions = List.copyOf(instructions);
        errors = List.copyOf(errors);
        labels = Map.copyOf(labels);
        if (!errors.isEmpty() && !instructions.isEmpty()) {
            throw new IllegalArgumentException("A result with errors must not contain instructions.");
        }
    }

    /** True when the program can be loaded into the processor. */
    public boolean ok() {
        return errors.isEmpty();
    }
}
