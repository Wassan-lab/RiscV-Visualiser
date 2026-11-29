// Nada Almaazmi 100066099
// Nada Raslan 100065544
// Wassan Awadallah 100067154

package team.riscv.parser;

/**
 * One problem found in the assembly text.
 * line starts at 1, like the editor's line numbers.
 * column starts at 0 and, with length, marks the text to underline in the editor.
 */
public record ParseError(int line, int column, int length, String message) {

    public ParseError {
        if (line < 1) throw new IllegalArgumentException("Line must start at 1.");
        if (column < 0 || length < 0) throw new IllegalArgumentException("Column and length cannot be negative.");
        if (message == null || message.isBlank()) throw new IllegalArgumentException("Message is required.");
    }

    @Override
    public String toString() {
        return "Line " + line + ": " + message;
    }
}
