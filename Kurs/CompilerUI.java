import javax.swing.*;
import javax.swing.table.*;
import java.awt.*;
import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.nio.file.Files;

public class CompilerUI extends JFrame {

    private JTable kwTable, tlTable, numsTable, idsTable;
    private DefaultTableModel numsModel, idsModel;

    private JTextArea sourceArea;
    private JTextArea lexLineArea;
    private JTextArea logArea;
    private JTextArea treeArea;
    private JTextArea derivArea;

    private Lexer lexer;
    private Parser parser;
    private SemanticAnalyzer sem;

    private static final Color BG_MAIN        = new Color(0xE5E7EB);
    private static final Color BG_PANEL       = new Color(0xE5E7EB);
    private static final Color BG_EDITOR      = Color.WHITE;
    private static final Color BG_TABS        = new Color(0xE5E7EB);
    private static final Color BG_TABLE       = Color.WHITE;
    private static final Color TEXT_PRIMARY   = new Color(0x111827);
    private static final Color TEXT_SECONDARY = new Color(0x4B5563);
    private static final Color ACCENT         = new Color(0x2563EB);
    private static final Color ACCENT_DARK    = new Color(0x1D4ED8);
    private static final Color BORDER_COLOR   = new Color(0xD1D5DB);

    public CompilerUI() {
        super("Компилятор — Модельный язык");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(1400, 900);
        setLocationRelativeTo(null);

        setLayout(new BorderLayout());
        getContentPane().setBackground(BG_MAIN);

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.setBackground(BG_PANEL);

        JButton lexBtn   = createPrimaryButton("Лексический анализ");
        JButton parseBtn = createPrimaryButton("Синтаксический анализ");
        JButton semBtn   = createPrimaryButton("Семантика");
        JButton clearBtn = createSecondaryButton("Очистить логи");

        lexBtn.addActionListener(e -> runLexical());
        parseBtn.addActionListener(e -> runParse());
        semBtn.addActionListener(e -> runSemantics());
        clearBtn.addActionListener(e -> logArea.setText(""));

        top.add(lexBtn);
        top.add(parseBtn);
        top.add(semBtn);
        top.add(clearBtn);

        add(top, BorderLayout.NORTH);

        sourceArea = new JTextArea(loadProgramFromFile());
        sourceArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 14));
        sourceArea.setForeground(TEXT_PRIMARY);
        sourceArea.setBackground(BG_EDITOR);
        sourceArea.setCaretColor(ACCENT);
        sourceArea.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        JScrollPane sourcePane = new JScrollPane(sourceArea);
        sourcePane.setBorder(
                BorderFactory.createTitledBorder(
                        BorderFactory.createLineBorder(BORDER_COLOR),
                        "Исходная программа (program.txt)"
                )
        );

        JPanel tablesPanel = new JPanel(new GridLayout(4, 1, 4, 4));
        tablesPanel.setBackground(BG_MAIN);

        kwTable   = new JTable(new DefaultTableModel(new Object[]{"#", "Ключевое слово"}, 0));
        tlTable   = new JTable(new DefaultTableModel(new Object[]{"#", "Разделитель/оператор"}, 0));
        numsModel = new DefaultTableModel(new Object[]{"#", "Число", "Система"}, 0);
        idsModel  = new DefaultTableModel(new Object[]{"#", "Идентификатор", "Тип"}, 0);
        numsTable = new JTable(numsModel);
        idsTable  = new JTable(idsModel);

        styleTable(kwTable);
        styleTable(tlTable);
        styleTable(numsTable);
        styleTable(idsTable);

        fillStaticTables();

        JScrollPane kwPane   = new JScrollPane(kwTable);
        JScrollPane tlPane   = new JScrollPane(tlTable);
        JScrollPane numsPane = new JScrollPane(numsTable);
        JScrollPane idsPane  = new JScrollPane(idsTable);

        kwPane.setBorder(BorderFactory.createTitledBorder("TW — ключевые слова"));
        tlPane.setBorder(BorderFactory.createTitledBorder("TL — разделители"));
        numsPane.setBorder(BorderFactory.createTitledBorder("TN — числа"));
        idsPane.setBorder(BorderFactory.createTitledBorder("TI — идентификаторы"));

        tablesPanel.add(kwPane);
        tablesPanel.add(tlPane);
        tablesPanel.add(numsPane);
        tablesPanel.add(idsPane);

        JSplitPane centerSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, sourcePane, tablesPanel);
        centerSplit.setResizeWeight(0.65);

        add(centerSplit, BorderLayout.CENTER);


        JTabbedPane bottomTabs = new JTabbedPane();
        bottomTabs.setBackground(BG_TABS);
        bottomTabs.setFont(new Font("Segoe UI", Font.PLAIN, 14));

        bottomTabs.setPreferredSize(new Dimension(0, 400));

        treeArea  = createOutputArea();
        derivArea = createOutputArea();
        lexLineArea = createOutputArea();
        logArea     = createOutputArea();

        JScrollPane treePane  = new JScrollPane(treeArea);
        JScrollPane derivPane = new JScrollPane(derivArea);

        JPanel lexLogPanel = new JPanel(new BorderLayout(4, 4));
        lexLogPanel.setBackground(BG_TABS);

        JScrollPane lexPane = new JScrollPane(lexLineArea);
        lexPane.setBorder(BorderFactory.createTitledBorder("Лексемы"));

        JScrollPane logPane = new JScrollPane(logArea);
        logPane.setBorder(BorderFactory.createTitledBorder("Логи компиляции"));

        JSplitPane lexLogSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, lexPane, logPane);
        lexLogSplit.setResizeWeight(0.45);

        lexLogPanel.add(lexLogSplit, BorderLayout.CENTER);

        bottomTabs.addTab("Лексемы / Логи", lexLogPanel);
        bottomTabs.addTab("Дерево разбора", treePane);
        bottomTabs.addTab("Цепочка вывода", derivPane);

        add(bottomTabs, BorderLayout.SOUTH);

        setVisible(true);
    }

    private JButton createPrimaryButton(String text) {
        JButton btn = new JButton(text);
        btn.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        btn.setBackground(ACCENT);
        btn.setForeground(Color.WHITE);
        btn.setFocusPainted(false);
        return btn;
    }

    private JButton createSecondaryButton(String text) {
        JButton btn = new JButton(text);
        btn.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        btn.setBackground(Color.WHITE);
        btn.setForeground(TEXT_SECONDARY);
        btn.setBorder(BorderFactory.createLineBorder(BORDER_COLOR));
        return btn;
    }

    private JTextArea createOutputArea() {
        JTextArea area = new JTextArea();
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        area.setEditable(false);
        area.setBackground(Color.WHITE);
        return area;
    }

    private void styleTable(JTable table) {
        table.setFillsViewportHeight(true);
        table.setRowHeight(20);
        table.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        table.setShowGrid(true);
    }

    private String loadProgramFromFile() {
        File file = new File("program.txt");
        try {
            if (!file.exists()) return "begin\nvar\n # x\n; x assign 5D\nend";
            return Files.readString(file.toPath());
        } catch (Exception e) {
            return "begin\nvar\n # x\n; x assign 5D\nend";
        }
    }

    private void fillStaticTables() {
        DefaultTableModel kwModel = (DefaultTableModel) kwTable.getModel();
        kwModel.setRowCount(0);
        for (int i = 0; i < Tables.TW.length; i++)
            kwModel.addRow(new Object[]{i + 1, Tables.TW[i]});

        DefaultTableModel tlModel = (DefaultTableModel) tlTable.getModel();
        tlModel.setRowCount(0);
        for (int i = 0; i < Tables.TL.length; i++)
            tlModel.addRow(new Object[]{i + 1, Tables.TL[i]});
    }

    private void updateTables() {
        numsModel.setRowCount(0);
        for (int i = 0; i < Tables.TN.size(); i++) {
            NumberLiteral nl = Tables.TN.get(i);
            numsModel.addRow(new Object[]{i + 1, nl.raw, nl.baseLabel()});
        }

        idsModel.setRowCount(0);
        for (int i = 0; i < Tables.TI.size(); i++) {
            Identifier id = Tables.TI.get(i);
            String type = id.getType();
            if (type == null || type.isEmpty()) type = "unknown";
            idsModel.addRow(new Object[]{i + 1, id.getName(), type});
        }
    }


    private void runLexical() {
        log("=== Лексический анализ ===");
        lexer = new Lexer();
        try {
            FileWriter fw = new FileWriter("program.txt");
            fw.write(sourceArea.getText());
            fw.close();

            lexer.analyzeFromFile("program.txt", this);
            updateTables();
        } catch (Exception ex) {
            log("Ошибка лексического анализа: " + ex.getMessage());
        }
    }

    private void runParse() {
        if (lexer == null) {
            log("Сначала выполните лексический анализ!");
            return;
        }

        parser = new Parser(lexer.lexemes);
        log("=== Синтаксический анализ ===");
        try {
            ASTNode root = parser.parseProgram();
            treeArea.setText(root.toStringTree(""));
            derivArea.setText(String.join("\n", parser.derivation));
            log("Синтаксический анализ успешно завершён.");
        } catch (Exception e) {
            log("Синтаксическая ошибка: " + e.getMessage());
        }
    }

    private void runSemantics() {
        if (lexer == null) {
            log("Сначала выполните лексический анализ!");
            return;
        }
        log("=== Семантический анализ ===");
        try {
            Parser semParser = new Parser(lexer.lexemes);
            ASTNode root = semParser.parseProgram();

            sem = new SemanticAnalyzer(semParser, lexer.lexemes);
            sem.analyze(root);

            if (sem.errors.isEmpty()) {
                log("Семантический анализ завершён успешно.");
            } else {
                for (String e : sem.errors)
                    log("Ошибка семантики: " + e);
            }
        } catch (Exception e) {
            log("Ошибка семантики: " + e.getMessage());
        }
    }

    public void log(String msg) {
        logArea.append(msg + "\n");
    }

    public void clearLexLine() {
        lexLineArea.setText("");
    }

    public void appendLexLine(String s) {
        lexLineArea.setText(s);
    }
}
