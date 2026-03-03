import java.util.*;
import java.io.*;

class ParserException extends Exception {
    public ParserException(String m) { super(m); }
}

abstract class ASTNode {
    public String name;
    public List<ASTNode> children = new ArrayList<>();
    public ASTNode(String n){ name = n; }
    public void add(ASTNode c){ children.add(c); }
    public String toStringTree(String indent) {
        StringBuilder sb = new StringBuilder();
        sb.append(indent).append(name).append("\n");
        for (ASTNode ch: children) sb.append(ch.toStringTree(indent + "  "));
        return sb.toString();
    }
}

class ASTLeaf extends ASTNode {
    public String token;
    public int tnIndex = -1;

    public ASTLeaf(String name, String token){
        this(name, token, -1);
    }

    public ASTLeaf(String name, String token, int tnIndex){
        super(name);
        this.token   = token;
        this.tnIndex = tnIndex;
    }

    @Override
    public String toStringTree(String indent) {
        return indent + name + " : " + token + "\n";
    }
}

public class Parser {
    private final List<Lexeme> lex;
    int pos = 0;
    public final List<String> derivation = new ArrayList<>();

    public Parser(List<Lexeme> lexemes) { this.lex = lexemes; }

    private String toBinaryFromTN(int idx) {
        if (idx < 0 || idx >= Tables.TN.size()) return "?";

        NumberLiteral nl = Tables.TN.get(idx);
        String raw = nl.raw;
        int base   = nl.base;

        boolean isReal = raw.contains(".") || raw.contains("E") || raw.contains("e");

        if (!isReal) {
            long v = Long.parseLong(raw, base);
            return Long.toBinaryString(v);
        } else {
            double d = Double.parseDouble(raw);
            long bits = Double.doubleToLongBits(d);
            String bin = Long.toBinaryString(bits);
            if (bin.length() < 64) {
                StringBuilder sb = new StringBuilder();
                for (int i = bin.length(); i < 64; i++) sb.append('0');
                sb.append(bin);
                bin = sb.toString();
            }
            return bin;
        }
    }

    private void skipCommentTokens() {
        while (pos + 3 < lex.size()) {
            Lexeme l1 = lex.get(pos);
            Lexeme l2 = lex.get(pos + 1);

            if (l1.table == 2 && l1.text.equals("(") &&
                    l2.table == 2 && l2.text.equals("*"))
            {
                pos += 2;
                while (pos + 1 < lex.size()) {
                    Lexeme a = lex.get(pos);
                    Lexeme b = lex.get(pos + 1);
                    if (a.table == 2 && a.text.equals("*") &&
                            b.table == 2 && b.text.equals(")"))
                    {
                        pos += 2;
                        break;
                    }
                    pos++;
                }
                continue;
            }
            break;
        }
    }

    private Lexeme cur() {
        skipCommentTokens();
        if (pos < lex.size()) return lex.get(pos);
        return new Lexeme(0, -1, "$");
    }

    private boolean accept(int table, String text) {
        skipCommentTokens();
        Lexeme l = cur();
        if (l.table == table &&
                (text == null || l.text.equalsIgnoreCase(text) || l.text.equals(text))) {
            pos++;
            return true;
        }
        return false;
    }

    private Lexeme expect(int table, String text) throws ParserException {
        skipCommentTokens();
        Lexeme l = cur();
        if (l.table == table &&
                (text==null || l.text.equalsIgnoreCase(text) || l.text.equals(text))) {
            pos++;
            return l;
        }
        throw new ParserException(
                "Ожидался токен " +
                        (text==null?("type"+table):text) +
                        " вместо '" + l.text + "' на позиции " + pos
        );
    }

    private boolean isType(Lexeme l) {
        if (l.table != 1) return false;
        String kw = l.text;
        return "#".equals(kw) || "@".equals(kw) || "&".equals(kw);
    }

    private boolean isRelOp(String t) {
        return t.equals("<>") ||
                t.equals("=")  ||
                t.equals("<")  ||
                t.equals("<=") ||
                t.equals(">")  ||
                t.equals(">=");
    }


    private boolean isAddOp(String t) {
        return t.equals("+") ||
                t.equals("-") ||
                t.equalsIgnoreCase("or");
    }


    private boolean isMulOp(String t) {
        return t.equals("*") ||
                t.equals("/") ||
                t.equalsIgnoreCase("and");
    }

    private boolean startsOperator(Lexeme l) {
        if (l.table == 2 && "[".equals(l.text)) return true;
        if (l.table == 4) return true;
        if (l.table == 1) {
            String kw = l.text.toLowerCase();
            return kw.equals("if") ||
                    kw.equals("for") ||
                    kw.equals("while") ||
                    kw.equals("enter") ||
                    kw.equals("displ");
        }
        return false;
    }

    public ASTNode parseProgram() throws ParserException {
        pos = 0;
        derivation.clear();

        derivation.add("<программа> ::= begin var <описание> {; <оператор>} end");

        expect(1, "begin");
        expect(1, "var");

        ASTNode root = new ASTNode("program"){};

        root.add(parseDescriptionBlock());
        root.add(parseStatements());

        expect(1, "end");
        return root;
    }
    private ASTNode parseDescriptionBlock() throws ParserException {
        ASTNode node = new ASTNode("description_block"){};
        boolean hasAny = false;

        while (isType(cur())) {
            hasAny = true;

            Lexeme t = cur();
            pos++;

            derivation.add("<описание> ::= <тип> : <идентификатор> { , <идентификатор> }");

            ASTNode decl = new ASTNode("declaration"){};
            decl.add(new ASTLeaf("type", t.text));

            expect(2, ":");

            decl.add(parseIdList());
            node.add(decl);
        }

        if (!hasAny) {
            throw new ParserException("После ключевого слова var отсутствует описание данных.");
        }

        return node;
    }


    private ASTNode parseIdList() throws ParserException {
        derivation.add("<список_идентификаторов> ::= <идентификатор> { , <идентификатор> }");

        ASTNode node = new ASTNode("idlist"){};

        Lexeme l = cur();
        if (l.table == 4) {
            pos++;
            node.add(new ASTLeaf("id", l.text));
        } else throw new ParserException("Ожидался идентификатор");

        while (accept(2, ",")) {
            Lexeme n = cur();
            if (n.table == 4) {
                pos++;
                node.add(new ASTLeaf("id", n.text));
            } else throw new ParserException("Ожидался идентификатор после ','");
        }
        return node;
    }

    private ASTNode parseStatements() throws ParserException {
        derivation.add("<последовательность_операторов> ::= { ; <оператор> }");

        ASTNode node = new ASTNode("statements"){};
        while (accept(2, ";")) {
            node.add(parseOperator());
        }
        return node;
    }

    private ASTNode parseOperator() throws ParserException {
        Lexeme l = cur();

        if (l.table == 2 && "[".equals(l.text)) return parseCompound();
        if (l.table == 4) return parseAssignment();

        if (l.table == 1) {
            String kw = l.text.toLowerCase();
            if (kw.equals("if"))    return parseIf();
            if (kw.equals("for"))   return parseFor();
            if (kw.equals("while")) return parseWhile();
            if (kw.equals("enter")) return parseEnter();
            if (kw.equals("displ")) return parseDispl();
        }

        throw new ParserException(
                "Ожидался оператор, найдено: '" + l.text + "' на позиции " + pos
        );
    }
    private ASTNode parseCompound() throws ParserException {
        derivation.add("<составной> ::= '[' <оператор> { [ ':' ] <оператор> } ']'");

        expect(2, "[");

        ASTNode node = new ASTNode("compound"){};

        node.add(parseOperator());

        while (true) {
            accept(2, ":");
            Lexeme l = cur();
            if (startsOperator(l)) {
                node.add(parseOperator());
            } else break;
        }

        expect(2, "]");
        return node;
    }

    private ASTNode parseAssignment() throws ParserException {
        derivation.add("<присваивания> ::= <идентификатор> assign <выражение>");

        ASTNode node = new ASTNode("assignment"){};
        Lexeme id = expect(4, null);
        node.add(new ASTLeaf("id", id.text));
        expect(2, "assign");
        node.add(parseExpression());
        return node;
    }

    private ASTNode parseIf() throws ParserException {
        derivation.add("<условный> ::= if <выражение> then <оператор> [else <оператор>] end");

        expect(1, "if");
        ASTNode node = new ASTNode("if"){};

        node.add(parseExpression());
        expect(1, "then");
        node.add(parseOperator());
        if (accept(1, "else")) node.add(parseOperator());
        expect(1, "end");

        return node;
    }

    private ASTNode parseFor() throws ParserException {
        derivation.add("<фиксированного_цикла> ::= for <присваивания> val <выражение> do <оператор>");

        expect(1, "for");
        ASTNode assign = parseAssignment();

        ASTNode node = new ASTNode("for"){};
        node.add(assign);

        expect(1, "val");
        node.add(parseExpression());
        expect(1, "do");
        node.add(parseOperator());
        return node;
    }
    private ASTNode parseWhile() throws ParserException {
        derivation.add("<условного_цикла> ::= while <выражение> do <оператор> next");

        expect(1, "while");
        ASTNode node = new ASTNode("while"){};

        node.add(parseExpression());
        expect(1, "do");
        node.add(parseOperator());
        expect(1, "next");
        return node;
    }
    private ASTNode parseEnter() throws ParserException {
        derivation.add("<ввода> ::= enter <идентификатор> { <идентификатор> }");

        expect(1, "enter");
        ASTNode node = new ASTNode("enter"){};

        Lexeme l = expect(4, null);
        node.add(new ASTLeaf("id", l.text));

        while (true) {
            Lexeme n = cur();
            if (n.table == 4) {
                pos++;
                node.add(new ASTLeaf("id", n.text));
            } else break;
        }

        return node;
    }

    private ASTNode parseDispl() throws ParserException {
        derivation.add("<вывода> ::= displ <выражение> { , <выражение> }");

        expect(1, "displ");
        ASTNode node = new ASTNode("displ"){};

        node.add(parseExpression());
        while (accept(2, ",")) node.add(parseExpression());

        return node;
    }

    private ASTNode parseExpression() throws ParserException {
        derivation.add("<выражение> ::= <операнд> { <операции_группы_отношения> <операнд> }");

        ASTNode node = parseOperand();
        Lexeme l = cur();

        while (l.table == 2 && isRelOp(l.text)) {
            pos++;
            ASTLeaf op = new ASTLeaf("relop", l.text);
            ASTNode right = parseOperand();
            ASTNode bin  = new ASTNode("binexpr"){};
            bin.add(op);
            bin.add(node);
            bin.add(right);
            node = bin;
            l = cur();
        }
        return node;
    }

    private ASTNode parseOperand() throws ParserException {
        derivation.add("<операнд> ::= <слагаемое> { <операции_группы_сложения> <слагаемое> }");

        ASTNode node = parseSummand();
        Lexeme l = cur();

        while (l.table == 2 && isAddOp(l.text)) {
            pos++;
            ASTLeaf op = new ASTLeaf("addop", l.text);
            ASTNode right = parseSummand();
            ASTNode bin   = new ASTNode("binexpr"){};
            bin.add(op);
            bin.add(node);
            bin.add(right);
            node = bin;
            l = cur();
        }
        return node;
    }

    private ASTNode parseSummand() throws ParserException {
        derivation.add("<слагаемое> ::= <множитель> { <операции_группы_умножения> <множитель> }");

        ASTNode node = parseFactor();
        Lexeme l = cur();

        while (l.table == 2 && isMulOp(l.text)) {
            pos++;
            ASTLeaf op = new ASTLeaf("mulop", l.text);
            ASTNode right = parseFactor();
            ASTNode bin   = new ASTNode("binexpr"){};
            bin.add(op);
            bin.add(node);
            bin.add(right);
            node = bin;
            l = cur();
        }
        return node;
    }

    private ASTNode parseFactor() throws ParserException {

        Lexeme l = cur();

        if (l.table == 2 && l.text.equalsIgnoreCase("not")) {
            pos++;
            ASTNode node = new ASTNode("unary"){};
            node.add(new ASTLeaf("unop", "not"));
            node.add(parseFactor());
            return node;
        }


        if (l.table == 4) {
            pos++;
            return new ASTLeaf("id", l.text);
        }


        if (l.table == 3) {
            pos++;
            String bin = toBinaryFromTN(l.index);
            return new ASTLeaf("num", bin, l.index);
        }


        if (l.table == 1 &&
                (l.text.equalsIgnoreCase("true") ||
                        l.text.equalsIgnoreCase("false"))) {
            pos++;
            return new ASTLeaf("bool", l.text.toLowerCase());
        }

        if (l.table == 2 && "(".equals(l.text)) {
            pos++;
            ASTNode inside = parseExpression();
            expect(2, ")");
            return inside;
        }

        throw new ParserException(
                "Ожидался операнд вместо '" + l.text + "' на позиции " + pos
        );
    }
}
