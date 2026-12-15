import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ParserApp {

    // базовая валюта, в которую переводим все суммы
    static final String BASE_CURRENCY = "KGS";

    // словарь с курсами валют к сому
    Map<String, Double> rates = new HashMap<>();
    // список готовых строк для отчёта
    List<String> results = new ArrayList<>();
    // шаблон пользователя, если он задан в начале файла
    String userTemplate = null;

    // счётчики для итоговой сводки
    double totalIncome = 0.0;
    double totalExpense = 0.0;
    int flaggedCount = 0;

    // 1. Главная функция: читает входной файл, запускает разбор и сохраняет отчёт
    public static void main(String[] args) throws IOException {
        String inputPath = args.length > 0 ? args[0] : "tests/inputs/input_1.txt";
        String outputPath = args.length > 1 ? args[1] : "tests/outputs/output_1.txt";

        ParserApp app = new ParserApp();
        app.initRates();

        List<String> lines = Files.readAllLines(Path.of(inputPath), StandardCharsets.UTF_8);
        app.processAllLines(lines);

        String report = app.buildReport();
        Files.writeString(Path.of(outputPath), report, StandardCharsets.UTF_8);
        System.out.println("Done! Report saved to: " + outputPath);
    }

    // 2. Задаём курсы валют (сколько сомов в 1 единице валюты)
    public void initRates() {
        rates.put("KGS", 1.0);
        rates.put("USD", 87.0);
        rates.put("EUR", 95.0);
        rates.put("RUB", 1.0);
    }

    // 3. Проходим по всем строкам файла по очереди
    public void processAllLines(List<String> lines) {
        for (String rawLine : lines) {
            if (rawLine == null) {
                continue;
            }
            String line = rawLine.trim();

            // пустые строки и комментарии пропускаем
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }

            // если строка начинается с TEMPLATE:, сохраняем шаблон
            if (line.toUpperCase(Locale.ROOT).startsWith("TEMPLATE:")) {
                userTemplate = line.substring("TEMPLATE:".length()).trim();
                continue;
            }

            processLine(line);
        }
    }

    // 4. Разбираем одну строку с транзакцией и добавляем её в список results
    public void processLine(String line) {
        String cleanLine = applyCustomTemplate(line);

        String type = detectType(cleanLine);
        String currency = detectCurrency(cleanLine);
        Double amount = extractAmount(cleanLine);
        String note = extractNote(cleanLine);

        // если сумму не нашли или она сломана/равна 0
        if (amount == null) {
            flaggedCount++;
            String typeTag = type.equals("INCOME") ? "[INCOME] " : "[" + type + "]";
            String row = String.format(Locale.US,
                    "%s | Amount:    0.00 ??? (   INVALID    ) | Note: %s [Warning: Missing or invalid amount]",
                    typeTag, note);
            results.add(row);
            return;
        }

        // если нет валюты или непонятно доход это или расход
        if (currency == null || type.equals("UNKNOWN")) {
            flaggedCount++;
            String curText = (currency == null) ? "???" : currency;
            String warning = buildWarning(type, currency);
            String typeTag = type.equals("INCOME") ? "[INCOME] " : "[" + type + "]";
            String row = String.format(Locale.US,
                    "%s | Amount: %7.2f %s (   INVALID    ) | Note: %s %s",
                    typeTag, amount, curText, note, warning);
            results.add(row);
            return;
        }

        // всё ок: переводим в KGS, прибавляем к итогам и красиво оформляем строку
        double amountInKgs = convertToKgs(amount, currency);
        addToSummary(type, amountInKgs);

        String typeTag = type.equals("INCOME") ? "[INCOME] " : "[EXPENSE]";
        String row = String.format(Locale.US,
                "%s | Amount: %7.2f %s (%,10.2f %s) | Note: %s",
                typeTag, amount, currency, amountInKgs, BASE_CURRENCY, note);
        results.add(row);
    }

    // 5. Если задан свой шаблон, аккуратно убираем разделители вроде "-" или "|"
    public String applyCustomTemplate(String line) {
        if (userTemplate == null || userTemplate.isEmpty()) {
            return line;
        }
        return line.replace(" - ", " ").replace("|", " ").trim();
    }

    // 6. Определяем тип операции: INCOME (доход), EXPENSE (расход) или UNKNOWN
    public String detectType(String line) {
        String lower = line.toLowerCase(Locale.ROOT);

        // сначала проверяем знак минус или слова для расходов
        if (hasSignBeforeNumber(line, '-')
                || lower.contains("paid")
                || lower.contains("spent")
                || lower.contains("bought")
                || lower.contains("expense")
                || lower.contains("outcome")) {
            return "EXPENSE";
        }

        // потом проверяем знак плюс или слова для доходов
        if (hasSignBeforeNumber(line, '+')
                || lower.contains("received")
                || lower.contains("salary")
                || lower.contains("bonus")
                || lower.contains("income")
                || lower.contains("freelance")) {
            return "INCOME";
        }

        return "UNKNOWN";
    }

    // 7. Проверяем, стоит ли нужный знак (+ или -) прямо перед цифрой
    public boolean hasSignBeforeNumber(String text, char sign) {
        for (int i = 0; i < text.length() - 1; i++) {
            if (text.charAt(i) == sign && Character.isDigit(text.charAt(i + 1))) {
                // защита от двойных знаков вроде "--50"
                if (i > 0 && (text.charAt(i - 1) == '-' || text.charAt(i - 1) == '+')) {
                    continue;
                }
                return true;
            }
        }
        return false;
    }

    // 8. Ищем валюту в строке (поддерживаем и символы, и коды)
    public String detectCurrency(String line) {
        String upper = line.toUpperCase(Locale.ROOT);

        if (upper.contains("USD") || line.contains("$")) {
            return "USD";
        }
        if (upper.contains("EUR") || line.contains("€")) {
            return "EUR";
        }
        if (upper.contains("RUB") || line.contains("₽")) {
            return "RUB";
        }
        if (upper.contains("KGS") || upper.contains("SOM")
                || upper.contains("СОМ") || line.toLowerCase(Locale.ROOT).contains("с.")) {
            return "KGS";
        }

        return null;
    }

    // 9. Находим число (сумму) в любом месте строки
    public Double extractAmount(String line) {
        String[] words = line.split("\\s+");

        for (String word : words) {
            String cleaned = cleanNumber(word);
            if (isNumber(cleaned)) {
                double value = Double.parseDouble(cleaned);
                if (value > 0) {
                    return value;
                }
            }
        }

        return null;
    }

    // 10. Чистим слово от знаков валюты и одного знака +/- в начале
    public String cleanNumber(String word) {
        String s = word.trim().replace(",", ".");

        // убираем символы валют
        s = s.replace("$", "").replace("€", "").replace("₽", "");

        // убираем приклеенную валюту в конце (например 8500с. или 50USD)
        String lower = s.toLowerCase(Locale.ROOT);
        if (lower.endsWith("с.")) {
            s = s.substring(0, s.length() - 2);
        } else if (lower.endsWith("сом") || lower.endsWith("som")
                || lower.endsWith("usd") || lower.endsWith("eur")
                || lower.endsWith("rub") || lower.endsWith("kgs")) {
            s = s.substring(0, s.length() - 3);
        }

        // убираем только один знак + или - в начале (чтобы --50 считалось ошибкой)
        if (s.startsWith("+") || s.startsWith("-")) {
            s = s.substring(1);
        }

        return s.trim();
    }

    // 11. Проверяем, можно ли превратить строку в нормальное число
    public boolean isNumber(String text) {
        if (text == null || text.isEmpty() || text.equals(".")) {
            return false;
        }
        try {
            Double.parseDouble(text);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    // 12. Вытаскиваем описание (заметку), отбрасывая числа, валюту и служебные слова
    public String extractNote(String line) {
        String[] words = line.split("\\s+");
        StringBuilder note = new StringBuilder();

        for (String word : words) {
            String lower = word.toLowerCase(Locale.ROOT);

            // пропускаем служебные слова, которые не нужны в заметке
            if (lower.equals("received") || lower.equals("paid") || lower.equals("spent")
                    || lower.equals("bought") || lower.equals("for")
                    || lower.equals("income") || lower.equals("expense") || lower.equals("outcome")
                    || lower.equals("-") || lower.equals("|")) {
                continue;
            }

            // пропускаем отдельные слова с валютой
            if (lower.equals("usd") || lower.equals("eur") || lower.equals("rub")
                    || lower.equals("kgs") || lower.equals("som") || lower.equals("сом")
                    || lower.equals("с.") || lower.equals("$") || lower.equals("€") || lower.equals("₽")) {
                continue;
            }

            // пропускаем само число (даже если к нему приклеена валюта)
            if (isNumber(cleanNumber(word))) {
                continue;
            }

            if (note.length() > 0) {
                note.append(" ");
            }
            note.append(word);
        }

        if (note.length() == 0) {
            return "Uncategorized";
        }
        return note.toString();
    }

    // 13. Переводим сумму в базовую валюту KGS
    public double convertToKgs(double amount, String currency) {
        double rate = rates.getOrDefault(currency, 1.0);
        return amount * rate;
    }

    // 14. Прибавляем сумму к общему доходу или расходу
    public void addToSummary(String type, double amountInKgs) {
        if (type.equals("INCOME")) {
            totalIncome += amountInKgs;
        } else if (type.equals("EXPENSE")) {
            totalExpense += amountInKgs;
        }
    }

    // 15. Формируем текст предупреждения, если не хватает валюты или типа
    public String buildWarning(String type, String currency) {
        boolean noType = type.equals("UNKNOWN");
        boolean noCur = (currency == null);

        if (noType && noCur) {
            return "[Warning: Missing currency & type]";
        }
        if (noType) {
            return "[Warning: Missing transaction type]";
        }
        return "[Warning: Missing currency]";
    }

    // 16. Собираем итоговый отчёт в одну строку
    public String buildReport() {
        StringBuilder sb = new StringBuilder();
        sb.append("=== PARSED TRANSACTIONS ===\n");

        if (results.isEmpty()) {
            sb.append("(No transactions found)\n");
        } else {
            for (int i = 0; i < results.size(); i++) {
                sb.append(i + 1).append(". ").append(results.get(i)).append("\n");
            }
        }

        double balance = totalIncome - totalExpense;
        String sign = balance >= 0 ? "+" : "-";

        sb.append("\n=== FINANCIAL SUMMARY (Base: ").append(BASE_CURRENCY).append(") ===\n");
        sb.append(String.format(Locale.US, "Total Income:   %,10.2f %s\n", totalIncome, BASE_CURRENCY));
        sb.append(String.format(Locale.US, "Total Outcome:  %,10.2f %s\n", totalExpense, BASE_CURRENCY));
        String netText = String.format(Locale.US, "%s%,.2f", sign, Math.abs(balance));
        sb.append(String.format(Locale.US, "Net Balance:   %11s %s\n", netText, BASE_CURRENCY));
        sb.append("Skipped/Flagged Entries: ").append(flaggedCount).append("\n");

        return sb.toString();
    }
}
