package dev.pomforge.generate;

/** Small helper that keeps indentation consistent with the style profile. */
final class SourceBuilder {
    private final StringBuilder sb = new StringBuilder();
    private final String unit;
    private int level;

    SourceBuilder(int indent) {
        this.unit = indent == 1 ? "\t" : " ".repeat(indent <= 0 ? 4 : indent);
    }

    SourceBuilder line(String s) {
        if (s.isEmpty()) sb.append('\n');
        else sb.append(unit.repeat(level)).append(s).append('\n');
        return this;
    }

    /** Adds the line only when it is not empty. */
    SourceBuilder opt(String s) {
        return s == null || s.isEmpty() ? this : line(s);
    }

    SourceBuilder blank() {
        sb.append('\n');
        return this;
    }

    SourceBuilder in() {
        level++;
        return this;
    }

    SourceBuilder out() {
        level = Math.max(0, level - 1);
        return this;
    }

    @Override
    public String toString() {
        return sb.toString();
    }
}
