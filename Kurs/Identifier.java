public class Identifier {
    private final String name;
    private String type = "unknown";
    private boolean defined = false;

    public Identifier(String name) {
        this.name = name;
    }

    public String getName() { return name; }
    public String getType() { return type; }
    public boolean isDefined() { return defined; }

    public void setType(String t) { type = t; }
    public void setDefined(boolean d) { defined = d; }

    @Override
    public String toString() {
        return name + (type.isEmpty() ? "" : " : " + type)
                + (defined ? " (val)" : "");
    }
}
