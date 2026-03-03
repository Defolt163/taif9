public class Lex {
    public int table; // 1=tw,2=tl,3=tn,4=ti,0=error
    public int index;
    public String text;
    public Lex(int table, int index, String text) { this.table=table; this.index=index; this.text=text; }
    @Override public String toString() { return "["+table+","+index+"]("+text+")"; }
}
