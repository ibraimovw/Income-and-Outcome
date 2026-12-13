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

    private static final String BASE_CURRENCY = "KGS";

    private final Map<String, Double> ratesToKgs = new HashMap<>();
    private final List<String> parsedLines = new ArrayList<>();
    private String customTemplate = null;

    private double totalIncomeKgs = 0.0;
    private double totalExpenseKgs = 0.0;
    private int flaggedCount = 0;

    // 1. Точка входа: читает входной файл, парсит строки и пишет отчёт в выходной файл
    public static void main(String[] args) throws IOException {
        String inputPath = args.length > 0 ? args[0] : "input.txt";
        String outputPath = args.length > 1 ? args[1] : "output_1.txt";

        ParserApp app = new ParserApp();
        app.initExchangeRates();
        List<String> lines = Files.readAllLines(Path.of(inputPath), StandardCharsets.UTF_8);
        app.processLines(lines);
        Files.writeString(Path.of(outputPath), app.buildReport(), StandardCharsets.UTF_8);
    }

    // 2. Заполняем словарь курсов валют относительно KGS
    public void initExchangeRates() {
        ratesToKgs.put("KGS", 1.0);
        ratesToKgs.put("USD", 87.0);
        ratesToKgs.put("EUR", 95.0);
        ratesToKgs.put("RUB", 1.0);
    }

    // 3. Обрабатываем все строки файла по очереди
    public void processLines(List<String> lines) {
        for (String rawLine : lines) {
            String line = rawLine == null ? "" : rawLine.trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            if (line.toUpperCase(Locale.ROOT).startsWith("TEMPLATE:")) {
                customTemplate = line.substring("TEMPLATE:".length()).trim();
                continue;
            }
            processTransactionLine(line);
        }
    }

    // 4. Разбираем одну строку транзакции и добавляем готовую строку в отчёт
    public void processTransactionLine(String line) {
        String working = applyTemplateOrder(line, customTemplate);

        String type = detectType(working);
        String currency = detectCurrency(working);
        Double amount = extractAmount(working);
        String note = extractNote(working, amount, currency);

        if (amount == null) {
            flaggedCount++;
            parsedLines.add(formatInvalidAmount(type, note));
            return;
        }

        if (currency == null || "UNKNOWN".equals(type)) {
            flaggedCount++;
            parsedLines.add(formatFlaggedEntry(type, amount, currency, note));
            return;
        }

        double convertedKgs = convertToBase(amount, currency);
        addToTotals(type, convertedKgs);
        parsedLines.add(formatValidEntry(type, amount, currency, convertedKgs, note));
    }

    // 5. Поддержка пользовательского шаблона вида [TYPE] [AMOUNT] [CURRENCY] - [NOTE]
    public String applyTemplateOrder(String line, String template) {
        if (template == null || template.isBlank()) {
            return line;
        }
        String cleaned = line.replace("-", " ").trim();
        return cleaned;
    }

    // 6. Определяем тип операции: INCOME, EXPENSE или UNKNOWN
    public String detectType(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        if (hasMinusSign(text) || containsAny(lower, "paid", "spent", "bought", "expense", "outcome", "coffee", "bill", "groceries")) {
            return "EXPENSE";
        }
        if (hasPlusSign(text) || containsAny(lower, "received", "salary", "bonus", "income", "freelance", "payment")) {
            return "INCOME";
        }
        return "UNKNOWN";
    }

    // 7. Проверяем наличие минуса перед числом
    public boolean hasMinusSign(String text) {
        for (int i = 0; i < text.length() - 1; i++) {
            if (text.charAt(i) == '-' && Character.isDigit(text.charAt(i + 1))) {
                return true;
            }
        }
        return false;
    }

    // 8. Проверяем наличие плюса перед числом
    public boolean hasPlusSign(String text) {
        for (int i = 0; i < text.length() - 1; i++) {
            if (text.charAt(i) == '+' && Character.isDigit(text.charAt(i + 1))) {
                return true;
            }
        }
        return false;
    }

    // 9. Находим валюту по коду или символу (в том числе приклеенную к числу)
    public String detectCurrency(String text) {
        String upper = text.toUpperCase(Locale.ROOT);
        if (upper.contains("USD") || text.contains("$")) {
            return "USD";
        }
        if (upper.contains("EUR") || text.contains("€")) {
            return "EUR";
        }
        if (upper.contains("RUB") || text.contains("₽")) {
            return "RUB";
        }
        if (upper.contains("KGS") || upper.contains("SOM") || upper.contains("СОМ") || text.contains("с.")) {
            return "KGS";
        }
        return null;
    }

    // 10. Достаём числовое значение суммы из строки
    public Double extractAmount(String text) {
        String[] tokens = text.split("\\s+");
        for (String token : tokens) {
            String candidate = cleanNumberToken(token);
            if (isParsableDouble(candidate)) {
                return Math.abs(Double.parseDouble(candidate));
            }
        }
        return null;
    }

    // 11. Очищаем токен от знаков валют, плюса/минуса и запятой
    public String cleanNumberToken(String token) {
        String s = token.replace(",", ".")
                        .replace("$", "")
                        .replace("€", "")
                        .replace("₽", "")
                        .replace("+", "")
                        .replace("-", "");
        String lower = s.toLowerCase(Locale.ROOT);
        if (lower.endsWith("с.")) {
            s = s.substring(0, s.length() - 2);
        }
        return s.trim();
    }

    // 12. Проверяем, можно ли безопасно превратить строку в число
    public boolean isParsableDouble(String value) {
        if (value == null || value.isEmpty() || value.equals(".")) {
            return false;
        }
        try {
            Double.parseDouble(value);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    // 13. Выделяем описание/заметку или ставим Uncategorized, если описания нет
    public String extractNote(String line, Double amount, String currency) {
        String note = line;
        note = note.replaceAll("(?i)\\b(received|paid|spent|bought)\\b", " ");
        note = note.replaceAll("(?i)\\b(usd|eur|rub|kgs|som|сом)\\b", " ");
        note = note.replace("с.", " ");
        note = note.replaceAll("[$€₽+\\-]", " ");
        note = note.replaceAll("\\d+(?:[.,]\\d+)?", " ");
        note = note.trim().replaceAll("\\s+", " ");
        return note.isEmpty() ? "Uncategorized" : note;
    }

    // 14. Переводим сумму в базовую валюту (KGS)
    public double convertToBase(double amount, String currency) {
        double rate = ratesToKgs.getOrDefault(currency, 1.0);
        return amount * rate;
    }

    // 15. Обновляем общий доход или общий расход в базовой валюте
    public void addToTotals(String type, double amountKgs) {
        if ("INCOME".equals(type)) {
            totalIncomeKgs += amountKgs;
        } else if ("EXPENSE".equals(type)) {
            totalExpenseKgs += amountKgs;
        }
    }

    // 16. Собираем итоговый текстовый отчёт
    public String buildReport() {
        StringBuilder sb = new StringBuilder();
        sb.append("=== PARSED TRANSACTIONS ===\n");
        for (int i = 0; i < parsedLines.size(); i++) {
            sb.append(i + 1).append(". ").append(parsedLines.get(i)).append("\n");
        }

        double balance = totalIncomeKgs - totalExpenseKgs;
        String sign = balance >= 0 ? "+" : "-";

        sb.append("\n=== FINANCIAL SUMMARY (Base: ").append(BASE_CURRENCY).append(") ===\n");
        sb.append(String.format(Locale.US, "Total Income:    %,10.2f %s%n", totalIncomeKgs, BASE_CURRENCY));
        sb.append(String.format(Locale.US, "Total Outcome:   %,10.2f %s%n", totalExpenseKgs, BASE_CURRENCY));
        sb.append(String.format(Locale.US, "Net Balance:     %s%,10.2f %s%n", sign, Math.abs(balance), BASE_CURRENCY));
        sb.append("Skipped/Flagged Entries: ").append(flaggedCount);
        return sb.toString();
    }

    private boolean containsAny(String text, String... words) {
        for (String w : words) {
            if (text.contains(w)) {
                return true;
            }
        }
        return false;
    }

    private String formatValidEntry(String type, double amount, String currency, double kgs, String note) {
        String label = "INCOME".equals(type) ? "[INCOME] " : "[EXPENSE]";
        return String.format(Locale.US, "%s | Amount: %7.2f %s (%10.2f %s) | Note: %s",
                label, amount, currency, kgs, BASE_CURRENCY, note);
    }

    private String formatFlaggedEntry(String type, double amount, String currency, String note) {
        String curText = currency == null ? "???" : currency;
        String warning = buildWarning(type, currency);
        return String.format(Locale.US, "[%s] | Amount: %7.2f %s (  INVALID  ) | Note: %s %s",
                type, amount, curText, note, warning);
    }

    private String formatInvalidAmount(String type, String note) {
        return String.format(Locale.US, "[%s] | Amount:    0.00 ??? (  INVALID  ) | Note: %s [Warning: Missing or invalid amount]",
                type, note);
    }

    private String buildWarning(String type, String currency) {
        boolean missingType = "UNKNOWN".equals(type);
        boolean missingCur = currency == null;
        if (missingType && missingCur) {
            return "[Warning: Missing currency & type]";
        }
        if (missingType) {
            return "[Warning: Missing transaction type]";
        }
        return "[Warning: Missing currency]";
    }
}