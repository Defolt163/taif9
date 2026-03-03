import java.util.ArrayList;
import java.util.Arrays;

public class Tables {
    public static final String[] TW = {
            // структура программы
            "begin", "var", "end",

            // типы
            "#", "@", "&",

            // управляющие слова
            "if", "then", "else",
            "for", "val", "do",
            "while", "next",

            // ввод/вывод
            "enter", "displ",

            // логические константы
            "true", "false",



    };

    public static final String[] TL = {
            // отношения
            "<>", "=", "<", "<=", ">", ">=",

            // сложение
            "+", "-", "or", "and",

            // умножение
            "*", "/",

            // унарный оператор
            "not",

            // разделители
            ";", ":", ",", "[", "]", "(", ")",

            // оператор присваивания
            "assign"
    };

    public static ArrayList<NumberLiteral> TN = new ArrayList<>();
    public static ArrayList<Identifier> TI = new ArrayList<>();

    // Двоичный поиск ключевых слов
    public static int findTW(String s) {
        int pos = Arrays.binarySearch(TW, s);
        return pos >= 0 ? pos : -1;
    }

    // Двоичный поиск разделителей
    public static int findTL(String s) {
        int pos = Arrays.binarySearch(TL, s);
        return pos >= 0 ? pos : -1;
    }

    static {
        Arrays.sort(TW);
        Arrays.sort(TL);
    }
}