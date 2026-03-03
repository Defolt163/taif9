public class Lexeme {
    public final int table;
    public final int index;
    public final String text;

    public Lexeme(int table, int index, String text) {
        this.table = table;
        this.index = index;
        this.text = text;
    }

    public String posString() {
        return "[" + table + "." + (index + 1) + "]";
    }

    @Override
    public String toString() {
        return text + " " + posString();
    }
}
