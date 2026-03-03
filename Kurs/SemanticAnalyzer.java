import java.util.*;

public class SemanticAnalyzer {

    private final Parser parser;
    private final List<Lexeme> lex;

    public final List<String> errors = new ArrayList<>();


    private final Set<String> initialized = new HashSet<>();

    public SemanticAnalyzer(Parser p, List<Lexeme> lexemes) {
        this.parser = p;
        this.lex    = lexemes;
    }

    public void analyze(ASTNode root) {
        errors.clear();
        initialized.clear();
        collectDeclarations(root);
        process(root);
    }

    private void collectDeclarations(ASTNode node) {
        if (node == null) return;

        if ("description_block".equals(node.name)) {

            for (ASTNode decl : node.children) {

                if (decl.children.size() < 2) continue;

                ASTLeaf typeLeaf = (ASTLeaf) decl.children.get(0);
                String type = typeLeaf.token;

                switch (type) {
                    case "#": type = "int";   break;
                    case "@": type = "float"; break;
                    case "&": type = "bool";  break;
                }

                ASTNode idlist = decl.children.get(1);

                for (ASTNode idNode : idlist.children) {

                    if (!(idNode instanceof ASTLeaf)) continue;

                    String name = ((ASTLeaf) idNode).token;

                    Identifier found = null;
                    for (Identifier id : Tables.TI) {
                        if (id.getName().equals(name)) {
                            found = id;
                            break;
                        }
                    }

                    if (found == null) {
                        found = new Identifier(name);
                        Tables.TI.add(found);
                    } else {
                        if (found.isDefined()) {
                            if (found.getType() != null && !found.getType().equals(type)) {
                                errors.add(
                                        "Семантическая ошибка: повторное объявление идентификатора '" +
                                                name + "' с другим типом данных (" +
                                                found.getType() + " и " + type + ")."
                                );
                            } else {
                                errors.add(
                                        "Семантическая ошибка: повторное объявление идентификатора '" +
                                                name + "'."
                                );
                            }
                        }
                    }

                    found.setType(type);
                    found.setDefined(true);
                }
            }
            return;
        }

        for (ASTNode ch : node.children) collectDeclarations(ch);
    }

    private void process(ASTNode node) {
        if (node == null) return;

        switch (node.name) {

            case "program":
            case "description_block":
            case "statements":
            case "compound":
                for (ASTNode ch : node.children) process(ch);
                return;

            case "enter": {
                for (ASTNode idNode : node.children) {
                    if (!(idNode instanceof ASTLeaf)) continue;
                    String name = ((ASTLeaf) idNode).token;
                    Identifier id = find(name);

                    if (id == null) {
                        errors.add("Семантическая ошибка: идентификатор '" + name +
                                "' в операторе enter не объявлен.");
                        continue;
                    }
                    if (!id.isDefined()) {
                        errors.add("Семантическая ошибка: идентификатор '" + name +
                                "' в операторе enter не описан в разделе описаний.");
                        continue;
                    }

                    initialized.add(name);
                }
                return;
            }


            case "displ": {
                for (ASTNode expr : node.children) {
                    String t = evalType(expr);
                    if (t == null) {
                        errors.add("Семантическая ошибка: не удалось определить тип выражения в операторе displ.");
                    }
                }
                return;
            }

            case "assignment": {
                if (node.children.size() < 2) return;

                String idName = ((ASTLeaf) node.children.get(0)).token;
                Identifier id = find(idName);

                if (id == null) {
                    errors.add("Семантическая ошибка: идентификатор '" + idName + "' не объявлен.");
                    return;
                }
                if (!id.isDefined()) {
                    errors.add("Семантическая ошибка: идентификатор '" + idName +
                            "' не описан в разделе описаний.");
                    return;
                }

                ASTNode expr = node.children.get(1);
                String exprType = evalType(expr);
                String varType  = id.getType();

                if (exprType == null) {
                    errors.add("Семантическая ошибка: невозможно определить тип выражения при присваивании '" + idName + "'.");
                } else {

                    if ("bool".equals(varType) && !"bool".equals(exprType)) {
                        errors.add("Ошибка типов: переменная '" + idName +
                                "' имеет тип bool, а выражение имеет тип " + exprType + ".");
                    }

                    if ("int".equals(varType) && "float".equals(exprType)) {
                        errors.add("Ошибка типов: присваивание значения типа float переменной '" +
                                idName + "' типа int.");
                    }

                    if (("int".equals(varType) || "float".equals(varType)) &&
                            "bool".equals(exprType)) {
                        errors.add("Ошибка типов: присваивание логического значения переменной '" +
                                idName + "' числового типа " + varType + ".");
                    }

                }

                initialized.add(idName);
                return;
            }
            case "if": {
                if (node.children.size() < 2) return;

                ASTNode cond       = node.children.get(0);
                ASTNode thenBranch = node.children.get(1);
                ASTNode elseBranch = node.children.size() == 3 ? node.children.get(2) : null;

                String ct = evalType(cond);
                if (ct != null && !"bool".equals(ct)) {
                    errors.add("Семантическая ошибка: условие оператора if имеет тип " +
                            ct + ", требуется bool.");
                }

                process(thenBranch);
                if (elseBranch != null) process(elseBranch);
                return;
            }
            case "for": {
                if (node.children.size() < 3) return;

                ASTNode initAssign = node.children.get(0);
                ASTNode limitExpr  = node.children.get(1);
                ASTNode body       = node.children.get(2);

                process(initAssign);

                if (initAssign.children.isEmpty() ||
                        !(initAssign.children.get(0) instanceof ASTLeaf)) {
                    errors.add("Семантическая ошибка: некорректный заголовок цикла for (нет счётчика).");
                    return;
                }

                String varName = ((ASTLeaf) initAssign.children.get(0)).token;
                Identifier id  = find(varName);

                if (id == null) {
                    errors.add("Семантическая ошибка: счётчик цикла for '" + varName + "' не объявлен.");
                } else {
                    if (!id.isDefined()) {
                        errors.add("Семантическая ошибка: счётчик цикла for '" + varName +
                                "' не описан в разделе описаний.");
                    }
                    if (!"int".equals(id.getType())) {
                        errors.add("Семантическая ошибка: счётчик цикла for '" + varName +
                                "' должен иметь тип int.");
                    }
                }

                if (initAssign.children.size() >= 2) {
                    ASTNode initExpr = initAssign.children.get(1);
                    String initType = evalType(initExpr);
                    if (initType != null && !"int".equals(initType)) {
                        errors.add("Семантическая ошибка: начальное значение цикла for для счётчика '" +
                                varName + "' должно иметь тип int, найдено: " + initType + ".");
                    }
                }

                String limitType = evalType(limitExpr);
                if (limitType != null && !"int".equals(limitType)) {
                    errors.add("Семантическая ошибка: верхняя граница цикла for имеет тип " +
                            limitType + ", требуется int.");
                }

                process(body);
                return;
            }

            case "while": {
                if (node.children.size() < 2) return;

                ASTNode cond = node.children.get(0);
                ASTNode body = node.children.get(1);

                String ct = evalType(cond);
                if (ct != null && !"bool".equals(ct)) {
                    errors.add("Семантическая ошибка: условие оператора while имеет тип " +
                            ct + ", требуется bool.");
                }

                process(body);
                return;
            }
        }

        for (ASTNode ch : node.children) process(ch);
    }

    private Identifier find(String n) {
        for (Identifier i : Tables.TI) {
            if (i.getName().equals(n)) return i;
        }
        return null;
    }

    private String evalType(ASTNode e) {
        if (e == null) return null;

        if (e instanceof ASTLeaf) {
            ASTLeaf lf = (ASTLeaf)e;


            if ("num".equals(lf.name)) {
                String lit = lf.token;
                if (lf.tnIndex >= 0 && lf.tnIndex < Tables.TN.size()) {
                    NumberLiteral nl = Tables.TN.get(lf.tnIndex);
                    lit = nl.raw;
                }
                return isReal(lit) ? "float" : "int";
            }


            if ("id".equals(lf.name)) {
                Identifier id = find(lf.token);
                if (id == null) {
                    errors.add("Семантическая ошибка: идентификатор '" + lf.token + "' не объявлен.");
                    return null;
                }
                if (!id.isDefined()) {
                    errors.add("Семантическая ошибка: идентификатор '" + lf.token +
                            "' не описан в разделе описаний.");
                    return null;
                }

                if (!initialized.contains(lf.token)) {
                    errors.add("Семантическая ошибка: идентификатор '" + lf.token +
                            "' используется до присваивания значения.");
                }

                return id.getType();
            }


            if ("bool".equals(lf.name)) {
                return "bool";
            }
        }

        if ("binexpr".equals(e.name)) {
            if (e.children.size() < 3) return null;

            ASTLeaf opLeaf = (ASTLeaf)e.children.get(0);
            String op = opLeaf.token;

            ASTNode leftNode  = e.children.get(1);
            ASTNode rightNode = e.children.get(2);

            String lt = evalType(leftNode);
            String rt = evalType(rightNode);
            if (lt == null || rt == null) return null;


            if (isRelOp(op)) {
                if ("=".equals(op) || "<>".equals(op)) {
                    if (sameType(lt, rt) || (isNumeric(lt) && isNumeric(rt))) {
                        return "bool";
                    }
                    errors.add("Семантическая ошибка: операция '" + op +
                            "' применяется к несовместимым типам " + lt + " и " + rt + ".");
                    return "bool";
                }

                if (!isNumeric(lt) || !isNumeric(rt)) {
                    errors.add("Семантическая ошибка: операция '" + op +
                            "' (сравнение) допускается только для числовых типов, найдено: " +
                            lt + " и " + rt + ".");
                }
                return "bool";
            }

            if ("and".equalsIgnoreCase(op) || "or".equalsIgnoreCase(op)) {
                if (!"bool".equals(lt) || !"bool".equals(rt)) {
                    errors.add("Семантическая ошибка: логическая операция '" + op +
                            "' применяется к типам " + lt + " и " + rt + ".");
                }
                return "bool";
            }

            if (isAddOp(op) || isMulOp(op)) {

                if (!isNumeric(lt) || !isNumeric(rt)) {
                    errors.add("Семантическая ошибка: арифметическая операция '" + op +
                            "' применяется к нечисловым типам " + lt + " и " + rt + ".");

                }
                if ("/".equals(op)) {
                    if (isZeroConstant(rightNode)) {
                        errors.add("Семантическая ошибка: деление на ноль.");
                    }
                    return "float";
                }

                if ("float".equals(lt) || "float".equals(rt)) return "float";
                return "int";
            }

            return null;
        }

        if ("unary".equals(e.name)) {
            if (e.children.size() < 2) return null;

            ASTLeaf opLeaf = (ASTLeaf)e.children.get(0);
            String op = opLeaf.token;
            String t  = evalType(e.children.get(1));
            if (t == null) return null;

            if ("not".equalsIgnoreCase(op)) {
                if (!"bool".equals(t)) {
                    errors.add("Семантическая ошибка: унарная операция 'not' применяется к типу " +
                            t + ", а не к bool.");
                }
                return "bool";
            }

            return t;
        }
        String last = null;
        for (ASTNode ch : e.children) {
            String t = evalType(ch);
            if (t != null) last = t;
        }
        return last;
    }

    private boolean isReal(String lit) {
        return lit.indexOf('.') >= 0 ||
                lit.indexOf('E') >= 0 ||
                lit.indexOf('e') >= 0;
    }

    private boolean isNumeric(String t) {
        return "int".equals(t) || "float".equals(t);
    }

    private boolean sameType(String a, String b) {
        return a != null && a.equals(b);
    }

    private boolean isZeroConstant(ASTNode node) {
        if (!(node instanceof ASTLeaf)) return false;
        ASTLeaf lf = (ASTLeaf) node;
        if (!"num".equals(lf.name)) return false;

        String raw = lf.token;
        if (lf.tnIndex >= 0 && lf.tnIndex < Tables.TN.size()) {
            raw = Tables.TN.get(lf.tnIndex).raw;
        }

        try {
            double v = Double.parseDouble(raw);
            return v == 0.0;
        } catch (Exception ex) {

            try {
                if (lf.tnIndex >= 0 && lf.tnIndex < Tables.TN.size()) {
                    NumberLiteral nl = Tables.TN.get(lf.tnIndex);
                    if (!isReal(nl.raw)) {
                        long vv = Long.parseLong(nl.raw, nl.base);
                        return vv == 0L;
                    } else {
                        return Double.parseDouble(nl.raw) == 0.0;
                    }
                }
            } catch (Exception ignore) {}
        }
        return false;
    }

    private boolean isRelOp(String op) {
        return "<>".equals(op) ||
                "=".equals(op)  ||
                "<".equals(op)  ||
                "<=".equals(op) ||
                ">".equals(op)  ||
                ">=".equals(op);
    }

    private boolean isAddOp(String op) {
        return "+".equals(op) ||
                "-".equals(op) ||
                "or".equalsIgnoreCase(op);
    }

    private boolean isMulOp(String op) {
        return "*".equals(op) ||
                "/".equals(op) ||
                "and".equalsIgnoreCase(op);
    }
}
