import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;

public class Lexer {


    public final ArrayList<Lexeme> lexemes = new ArrayList<>();

    private enum State {DEFAULT, IN_COMMENT}

    private boolean fatalError = false;

    private boolean inVarDecl = false;
    private String currentDeclType = null;

    public void analyzeFromFile(String filename, CompilerUI ui) throws IOException {
        lexemes.clear();
        Tables.TN.clear();
        Tables.TI.clear();
        ui.clearLexLine();
        fatalError = false;


        inVarDecl = false;
        currentDeclType = null;

        File file = new File(filename);
        if (!file.exists()) {
            throw new FileNotFoundException("Файл " + filename + " не найден.");
        }

        String content = Files.readString(file.toPath(), StandardCharsets.UTF_8);

        StringBuilder wordBuf = new StringBuilder();
        State state = State.DEFAULT;
        int pos = 0;

        ui.log("=== Лексический анализ: старт ===");

        for (int i = 0; i < content.length(); i++) {
            if (fatalError) break;

            char ch = content.charAt(i);
            pos++;


            if (state == State.IN_COMMENT) {

                if (ch == '*' && i + 1 < content.length() && content.charAt(i + 1) == ')') {
                    ui.log("Конец комментария на позиции " + (pos + 1));
                    state = State.DEFAULT;
                    i++;
                    pos++;
                }
                continue;
            }


            if (state == State.DEFAULT &&
                    ch == '(' &&
                    i + 1 < content.length() &&
                    content.charAt(i + 1) == '*') {

                if (wordBuf.length() > 0) {
                    flushWord(wordBuf.toString(), ui);
                    wordBuf.setLength(0);
                }

                ui.log("Начало комментария на позиции " + pos);

                state = State.IN_COMMENT;

                i++;
                pos++;
                continue;
            }


            if (Character.isWhitespace(ch)) {
                if (wordBuf.length() > 0) {
                    flushWord(wordBuf.toString(), ui);
                    wordBuf.setLength(0);
                }
                continue;
            }

            if (Character.isDigit(ch)) {
                if (wordBuf.length() > 0 && Character.isLetter(wordBuf.charAt(0))) {
                    wordBuf.append(ch);
                    continue;
                }

                if (wordBuf.length() > 0) {
                    flushWord(wordBuf.toString(), ui);
                    wordBuf.setLength(0);
                }
                i = scanNumber(content, i, ui);
                pos = i + 1;
                continue;
            }


            if (ch == '.') {
                if (wordBuf.length() > 0) {
                    flushWord(wordBuf.toString(), ui);
                    wordBuf.setLength(0);
                }
                i = scanRealFromDot(content, i, ui);
                pos = i + 1;
                continue;
            }


            if ((ch == '<' || ch == '>') && i + 1 < content.length()) {
                char next = content.charAt(i + 1);
                String two = "" + ch + next;

                if (two.equals("<=") || two.equals(">=") || two.equals("<>")) {
                    if (wordBuf.length() > 0) {
                        flushWord(wordBuf.toString(), ui);
                        wordBuf.setLength(0);
                    }
                    emitTL(two, ui);
                    i++;
                    pos++;
                    continue;
                }
            }


            if (ch == '<' || ch == '>' || ch == '=') {
                if (wordBuf.length() > 0) {
                    flushWord(wordBuf.toString(), ui);
                    wordBuf.setLength(0);
                }
                emitTL(String.valueOf(ch), ui);
                continue;
            }


            if (ch == '#' || ch == '@' || ch == '&') {
                if (wordBuf.length() > 0) {
                    flushWord(wordBuf.toString(), ui);
                    wordBuf.setLength(0);
                }
                flushWord(String.valueOf(ch), ui);
                continue;
            }


            if (";:,[]()*/+-".indexOf(ch) >= 0) {
                if (wordBuf.length() > 0) {
                    flushWord(wordBuf.toString(), ui);
                    wordBuf.setLength(0);
                }
                emitTL(String.valueOf(ch), ui);
                continue;
            }


            if ((ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z')) {
                wordBuf.append(ch);
                continue;
            }

            if (wordBuf.length() > 0) {
                flushWord(wordBuf.toString(), ui);
                wordBuf.setLength(0);
            }

            ui.log("Ошибка: недопустимый символ '" + ch + "' на позиции " + pos);
            lexemes.add(new Lexeme(0, -1, String.valueOf(ch)));
            fatalError = true;
        }

        if (!fatalError && wordBuf.length() > 0) {
            flushWord(wordBuf.toString(), ui);
        }

        if (state == State.IN_COMMENT && !fatalError) {
            ui.log("Ошибка комментирования. Закройте комментарий.");
            fatalError = true;
        }

        try (PrintWriter pw = new PrintWriter("lexeme.txt")) {
            boolean first = true;
            StringBuilder line = new StringBuilder();
            for (Lexeme lx : lexemes) {
                if (!first) {
                    pw.print(" ");
                    line.append(" ");
                }
                pw.print(lx.posString());
                line.append(lx.posString());
                first = false;
            }
            pw.println();
            ui.appendLexLine(line.toString());
            ui.log("lexeme.txt записан, лексемы: " + line);
        }

        ui.log("Лексический анализ завершён. Токенов: " + lexemes.size());
    }

    private void flushWord(String tok, CompilerUI ui) {
        if (tok == null || tok.isEmpty()) return;

        ui.log("Флеш токен: '" + tok + "'");

        int kw = Tables.findTW(tok);
        if (kw >= 0) {

            lexemes.add(new Lexeme(1, kw, tok));


            if (tok.equalsIgnoreCase("var")) {
                inVarDecl = true;
                currentDeclType = null;
            } else if (inVarDecl && (tok.equals("#") || tok.equals("@") || tok.equals("&"))) {
                currentDeclType = tok;
            }

            return;
        }

        int tl = Tables.findTL(tok);
        if (tl >= 0) {

            lexemes.add(new Lexeme(2, tl, tok));
            return;
        }


        int idx = findIdentifier(tok);
        if (idx < 0) {
            Tables.TI.add(new Identifier(tok));
            idx = Tables.TI.size() - 1;
        }

        if (inVarDecl && currentDeclType != null) {
            Tables.TI.get(idx).setType(currentDeclType);
        }

        lexemes.add(new Lexeme(4, idx, tok));
    }


    private int scanNumber(String text, int i, CompilerUI ui) {
        int len = text.length();
        int start = i;
        int k = i;
        while (k < len && isHexDigit(text.charAt(k))) k++;

        if (k < len && (text.charAt(k) == 'H' || text.charAt(k) == 'h')) {
            String digits = text.substring(start, k);
            String full   = text.substring(start, k + 1);
            if (!digits.matches("[0-9A-Fa-f]+")) {
                ui.log("Ошибка шестнадцатеричного числа: " + full);
                lexemes.add(new Lexeme(0, -1, full));
                fatalError = true;
            } else {
                addNumberToken(digits.toUpperCase(), 16, ui);
            }
            return k;
        }

        int j = i;
        while (j < len && Character.isDigit(text.charAt(j))) j++;

        if (j >= len) {
            addNumberToken(text.substring(start, j), 10, ui);
            return j - 1;
        }

        char c = text.charAt(j);

        if (c == '.' || c == 'E' || c == 'e') {
            return scanRealFromDigits(text, start, j, ui);
        }

        if (c == 'B' || c == 'b') {
            String digits = text.substring(start, j);
            String full   = text.substring(start, j + 1);
            if (!digits.matches("[01]+")) {
                ui.log("Ошибка двоичного числа: " + full);
                lexemes.add(new Lexeme(0, -1, full));
                fatalError = true;
            } else {
                addNumberToken(digits, 2, ui);
            }
            return j;
        }

        if (c == 'O' || c == 'o') {
            String digits = text.substring(start, j);
            String full   = text.substring(start, j + 1);
            if (!digits.matches("[0-7]+")) {
                ui.log("Ошибка восьмеричного числа: " + full);
                lexemes.add(new Lexeme(0, -1, full));
                fatalError = true;
            } else {
                addNumberToken(digits, 8, ui);
            }
            return j;
        }

        if (c == 'D' || c == 'd') {
            String digits = text.substring(start, j);
            String full   = text.substring(start, j + 1);
            if (!digits.matches("[0-9]+")) {
                ui.log("Ошибка десятичного числа: " + full);
                lexemes.add(new Lexeme(0, -1, full));
                fatalError = true;
            } else {
                addNumberToken(digits, 10, ui);
            }
            return j;
        }

        if (isHexLetterAF(c)) {
            return scanHexCandidate(text, start, j, ui);
        }

        if (Character.isLetter(c)) {
            String full = text.substring(start, j + 1);
            ui.log("Ошибка ввода числа: Использован недопустимый символ '" + c + "' в \"" + full + "\".");
            lexemes.add(new Lexeme(0, -1, full));
            fatalError = true;
            return j;
        }

        addNumberToken(text.substring(start, j), 10, ui);
        return j - 1;
    }

    private int scanHexCandidate(String text, int start, int j, CompilerUI ui) {
        int len = text.length();
        int k = j;
        StringBuilder buf = new StringBuilder(text.substring(start, j));
        boolean hasHexLetter = false;

        while (k < len) {
            char ch = text.charAt(k);

            if (Character.isDigit(ch)) {
                buf.append(ch); k++; continue;
            }

            if (isHexLetterAF(ch)) {
                buf.append(ch);
                hasHexLetter = true;
                k++;
                continue;
            }
            break;
        }

        if (k < len && (text.charAt(k) == 'H' || text.charAt(k) == 'h')) {
            if (buf.length() == 0) {
                String full = text.substring(start, k + 1);
                ui.log("Ошибка шестнадцатеричного числа: " + full);
                lexemes.add(new Lexeme(0, -1, full));
                fatalError = true;
                return k;
            }
            addNumberToken(buf.toString().toUpperCase(), 16, ui);
            return k;
        }

        if (hasHexLetter) {
            String token = buf.toString();
            ui.log("Ошибка шестнадцатеричного числа: " + token + " (отсутствует суффикс H)");
            lexemes.add(new Lexeme(0, -1, token));
            fatalError = true;
            return k - 1;
        }

        addNumberToken(buf.toString(), 10, ui);
        return j - 1;
    }

    private int scanRealFromDigits(String text, int start, int j, CompilerUI ui) {
        int len = text.length();
        StringBuilder buf = new StringBuilder(text.substring(start, j));
        int k = j;
        char c = text.charAt(j);

        if (c == '.') {
            buf.append('.');
            k++;

            if (k >= len || !Character.isDigit(text.charAt(k))) {
                ui.log("Ошибка: после " + buf + " ожидалась <числовая строка>");
                lexemes.add(new Lexeme(0, -1, buf.toString()));
                fatalError = true;
                return k - 1;
            }

            while (k < len && Character.isDigit(text.charAt(k)))
                buf.append(text.charAt(k++));

            if (k < len && (text.charAt(k) == 'E' || text.charAt(k) == 'e')) {
                buf.append(text.charAt(k++));
                if (k < len && "+-".indexOf(text.charAt(k)) >= 0)
                    buf.append(text.charAt(k++));
                if (k >= len || !Character.isDigit(text.charAt(k))) {
                    ui.log("Ошибка: после " + buf + " ожидалась <числовая строка>");
                    lexemes.add(new Lexeme(0, -1, buf.toString()));
                    fatalError = true;
                    return k - 1;
                }
                while (k < len && Character.isDigit(text.charAt(k)))
                    buf.append(text.charAt(k++));
            }

            addNumberToken(buf.toString(), 10, ui);
            return k - 1;
        }

        if (c == 'E' || c == 'e') {
            buf.append(c);
            k++;

            if (k < len && "+-".indexOf(text.charAt(k)) >= 0)
                buf.append(text.charAt(k++));

            if (k >= len || !Character.isDigit(text.charAt(k))) {
                ui.log("Ошибка: после " + buf + " ожидалась <числовая строка>");
                lexemes.add(new Lexeme(0, -1, buf.toString()));
                fatalError = true;
                return k - 1;
            }

            while (k < len && Character.isDigit(text.charAt(k)))
                buf.append(text.charAt(k++));

            addNumberToken(buf.toString(), 10, ui);
            return k - 1;
        }

        String tok = buf.toString();
        ui.log("Ошибка в записи действительного числа: " + tok);
        lexemes.add(new Lexeme(0, -1, tok));
        fatalError = true;
        return k - 1;
    }

    private int scanRealFromDot(String text, int i, CompilerUI ui) {
        int len = text.length();
        int k = i + 1;

        if (k >= len || !Character.isDigit(text.charAt(k))) {
            ui.log("Ошибка: после '.' ожидалась <числовая строка>");
            lexemes.add(new Lexeme(0, -1, "."));
            fatalError = true;
            return i;
        }

        StringBuilder buf = new StringBuilder("0.");

        while (k < len && Character.isDigit(text.charAt(k)))
            buf.append(text.charAt(k++));

        if (k < len && (text.charAt(k) == 'E' || text.charAt(k) == 'e')) {
            buf.append(text.charAt(k++));
            if (k < len && "+-".indexOf(text.charAt(k)) >= 0)
                buf.append(text.charAt(k++));
            if (k >= len || !Character.isDigit(text.charAt(k))) {
                ui.log("Ошибка: после " + buf + " ожидалась <числовая строка>");
                lexemes.add(new Lexeme(0, -1, buf.toString()));
                fatalError = true;
                return k - 1;
            }
            while (k < len && Character.isDigit(text.charAt(k)))
                buf.append(text.charAt(k++));
        }

        addNumberToken(buf.toString(), 10, ui);
        return k - 1;
    }

    private void addNumberToken(String tok, int base, CompilerUI ui) {
        int idx = -1;

        for (int i = 0; i < Tables.TN.size(); i++) {
            NumberLiteral nl = Tables.TN.get(i);
            if (nl.base == base && nl.raw.equals(tok)) {
                idx = i;
                break;
            }
        }

        if (idx < 0) {
            Tables.TN.add(new NumberLiteral(tok, base));
            idx = Tables.TN.size() - 1;
            ui.log("Добавлено число '" + tok + "' (base " + base + ") в TN[" + (idx + 1) + "]");
        }

        ui.log("Число '" + tok + "' -> [3." + (idx + 1) + "]");
        lexemes.add(new Lexeme(3, idx, tok));
    }

    private void emitTL(String t, CompilerUI ui) {
        int idx = Tables.findTL(t);
        if (idx >= 0) {
            ui.log("Разделитель '" + t + "' -> [2." + (idx + 1) + "]");
            lexemes.add(new Lexeme(2, idx, t));

            // ===== ВАЖНОЕ ИСПРАВЛЕНИЕ =====
            // ';' после описаний (var) закрывает секцию описаний
            // потому что ';' приходит через emitTL, а не через flushWord.
            if (inVarDecl && ";".equals(t)) {
                inVarDecl = false;
                currentDeclType = null;
            }

        } else {
            ui.log("Ошибка: неизвестный разделитель '" + t + "'");
            lexemes.add(new Lexeme(0, -1, t));
            fatalError = true;
        }
    }

    private int findIdentifier(String name) {
        for (int i = 0; i < Tables.TI.size(); i++) {
            if (Tables.TI.get(i).getName().equals(name))
                return i;
        }
        return -1;
    }

    private boolean isHexDigit(char c) {
        return Character.isDigit(c)
                || (c >= 'A' && c <= 'F')
                || (c >= 'a' && c <= 'f');
    }

    private boolean isHexLetterAF(char c) {
        return (c >= 'A' && c <= 'F')
                || (c >= 'a' && c <= 'f');
    }
}
