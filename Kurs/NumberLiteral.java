public class NumberLiteral {
    public final String raw;
    public final int base;

    public NumberLiteral(String raw, int base) {
        this.raw  = raw;
        this.base = base;
    }

    public String baseLabel() {
        return switch (base) {
            case 2  -> "2 (BIN)";
            case 8  -> "8 (OCT)";
            case 10 -> "10 (DEC)";
            case 16 -> "16 (HEX)";
            default -> String.valueOf(base);
        };
    }

    @Override
    public String toString() {
        return raw;
    }
}
