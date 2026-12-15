# Flexible Income & Expense Template Parser (Java Backend)

![Java](https://img.shields.io/badge/Java-17%2B-orange)
![Type](https://img.shields.io/badge/Project-Backend%20Only-blue)
![Tests](https://img.shields.io/badge/Tests-12%20Passed-brightgreen)

> **Presentation Slides:** [Link to Presentation (Google Slides / PDF)](https://example.com/presentation-link)  
> **Demo Video:** [Link to Video Walkthrough (YouTube / Google Drive)](https://example.com/demo-video-link)

---

## 1. Overview

### Problem Statement
Real-world financial transaction logs (bank SMS alerts, receipts, quick personal notes) rarely follow one strict format. Words appear in different orders (`"Paid $50 lunch"` vs. `"Lunch 50 USD paid"`), currency symbols are attached directly to numbers (`-4.50$`, `8500с.`), decimal separators vary (`.` vs. `,`), and important fields like currency or transaction type may be missing completely.

### Design
This project is a lightweight, pure Java backend application (zero external dependencies) built around a clean, modular class `ParserApp` with **16 focused methods**. It reads unstructured transaction lines from an input file, extracts transaction details independently of word order, normalizes all supported currencies to a single base currency (`KGS`), flags incomplete or corrupted entries without crashing, and writes a formatted financial report to an output file.

### Challenges Solved
1. **Order-Independent String Parsing:** Instead of relying on fixed column indices (like CSV), each line is scanned token-by-token to locate the numeric amount, currency code/symbol, transaction direction, and remaining description text.
2. **Attached Currency Symbols & Mixed Formats:** Numbers like `-4.50$`, `+100€`, `8500с.`, `1200сом`, and `12,50$` are cleaned and normalized before numeric parsing.
3. **Graceful Error Handling:** Missing currency, missing income/expense markers, zero amounts, or corrupted numbers (like `abc` or `--50$`) never crash the program — they are flagged with `[UNKNOWN]` and a clear `[Warning: ...]` message, and counted in `Skipped/Flagged Entries`.
4. **Custom User Templates:** Supports a `TEMPLATE:` header line (e.g., `TEMPLATE: [TYPE] [AMOUNT] [CURRENCY] - [NOTE]`) to normalize custom structured inputs alongside free-form lines.

### Possible Future Improvements
- Load exchange rates dynamically from a `.properties` file or external currency API.
- Export reports to JSON or CSV in addition to formatted `.txt`.
- Add category-level grouping and monthly date filtering.
- Switch from `double` to `BigDecimal` for large-scale banking precision.

---

## 2. Key Features

- **Order-Independent Extraction:** Works regardless of where the amount, currency, keyword, or note appears.
- **Multi-Currency Normalization:** Supports `USD` (`$`), `EUR` (`€`), `RUB` (`₽`), and `KGS` (`som`, `сом`, `с.`), converting everything to `KGS` using an exchange rate dictionary:
  - `1 USD = 87.00 KGS`
  - `1 EUR = 95.00 KGS`
  - `1 RUB = 1.00 KGS`
  - `1 KGS = 1.00 KGS`
- **Income vs. Expense Classification:** Detects direction from signs (`+` / `-` directly before a digit) and keyword lists (`received`, `salary`, `bonus`, `income`, `freelance` vs. `paid`, `spent`, `bought`, `expense`, `outcome`).
- **Missing Data Handling:**
  - Missing description -> automatically labeled `"Uncategorized"`.
  - Missing type -> flagged as `[UNKNOWN]`.
  - Missing currency or invalid/zero amount -> marked `(   INVALID    )` with an explicit `[Warning: ...]`.
- **Custom Templates:** Reads `TEMPLATE:` headers and strips template delimiters (`-`, `|`) cleanly.

---

## 3. Architecture & Modular Functions

![Architecture Diagram](docs/screenshots/architecture.png)

The codebase is organized into **16 clear, single-purpose methods** inside `src/ParserApp.java`:

| # | Method | Responsibility |
| :-: | :--- | :--- |
| 1 | `main(String[] args)` | Entry point: reads input file, runs parser, writes output report. |
| 2 | `initRates()` | Populates the `HashMap` of exchange rates to `KGS`. |
| 3 | `processAllLines(List<String>)` | Iterates over lines, skips empty/comment lines, captures `TEMPLATE:`. |
| 4 | `processLine(String)` | Orchestrates parsing, validation, conversion, and formatting for one line. |
| 5 | `applyCustomTemplate(String)` | Cleans custom template delimiters (`-`, `\|`) when a template is active. |
| 6 | `detectType(String)` | Classifies transaction as `INCOME`, `EXPENSE`, or `UNKNOWN`. |
| 7 | `hasSignBeforeNumber(String, char)` | Checks for a valid single `+` or `-` directly before a digit. |
| 8 | `detectCurrency(String)` | Detects currency from symbols (`$`, `€`, `₽`, `с.`) or codes (`USD`, `EUR`, `RUB`, `KGS`, `som`, `сом`). |
| 9 | `extractAmount(String)` | Scans tokens to find and parse a positive numeric amount. |
| 10 | `cleanNumber(String)` | Strips attached currency symbols/codes, converts `,` to `.`, and trims one leading sign. |
| 11 | `isNumber(String)` | Safely checks whether a cleaned token can be parsed as a `double`. |
| 12 | `extractNote(String)` | Builds the description by skipping keywords, currencies, and numbers; defaults to `"Uncategorized"`. |
| 13 | `convertToKgs(double, String)` | Converts the extracted amount to base currency `KGS`. |
| 14 | `addToSummary(String, double)` | Updates `totalIncome` or `totalExpense`. |
| 15 | `buildWarning(String, String)` | Generates a clear warning label for missing currency and/or type. |
| 16 | `buildReport()` | Builds the final formatted transaction table and financial summary. |

---

## 4. Algorithms & Data Structures

### Data Structures
- **`HashMap<String, Double> rates`**: Stores currency-to-KGS exchange rates for $O(1)$ average-time lookup during conversion.
- **`ArrayList<String> results`**: Stores formatted transaction lines in original input order with $O(1)$ amortized append time.
- **`StringBuilder`**: Used inside `extractNote()` and `buildReport()` to avoid creating unnecessary intermediate `String` objects in loops.

### Core Parsing Algorithm
For each non-empty, non-comment line:
1. **Tokenization:** Split by whitespace (`line.split("\\s+")`) in $O(L)$ time, where $L$ is the line length.
2. **Independent Field Extraction:**
   - Scan characters/substrings for type signs and keywords.
   - Scan for known currency codes and symbols.
   - Clean each token with `cleanNumber()` and parse the first valid positive number.
   - Reassemble all non-keyword, non-currency, non-numeric tokens into the note.
3. **Validation & Aggregation:** If amount is missing/non-positive, or currency/type is missing, increment `flaggedCount` and attach a warning; otherwise convert via `rates.getOrDefault()` and accumulate totals.

### Complexity
- **Time Complexity:** $O(N \cdot L)$, where $N$ is the number of lines in the file and $L$ is the average length of a line.
- **Space Complexity:** $O(N \cdot L)$ to store input lines and formatted output strings.

---

## 5. Project Structure

```text
income-expense-parser/
├── src/
│   └── ParserApp.java            # Main Java backend (16 modular methods)
├── tests/
│   ├── inputs/
│   │   ├── input_1.txt           # Test 1: Assignment example
│   │   ├── input_2.txt           # Test 2: Order-independent extraction
│   │   ├── ...
│   │   └── input_12.txt          # Test 12: Combined multi-currency batch
│   └── outputs/
│       ├── output_1.txt          # Expected output for Test 1
│       ├── output_2.txt          # Expected output for Test 2
│       ├── ...
│       └── output_12.txt         # Expected output for Test 12
├── docs/
│   └── screenshots/
│       ├── architecture.png      # System architecture diagram
│       ├── sample_output.png     # Sample CLI execution screenshot
│       └── test_results.png      # Test suite results overview
└── README.md                     # Full project documentation
```

---

## 6. How to Build and Run

### Requirements
- **Java 17+** (JDK installed)

### Option A: Quick Run (Java 11+ single-file launch)
```bash
java src/ParserApp.java tests/inputs/input_1.txt tests/outputs/output_1.txt
```

### Option B: Standard Compile & Run
```bash
javac -encoding UTF-8 src/ParserApp.java
java -cp src ParserApp tests/inputs/input_1.txt tests/outputs/output_1.txt
```

If no arguments are provided, `ParserApp` defaults to reading `tests/inputs/input_1.txt` and writing `tests/outputs/output_1.txt`.

---

## 7. Test Cases (12 Normal & Edge Cases)

All 12 test cases are stored in `tests/inputs/input_X.txt` with matching verified outputs in `tests/outputs/output_X.txt`.

| Test | Input File | Output File | Scenario Covered |
| :-: | :--- | :--- | :--- |
| 1 | `input_1.txt` | `output_1.txt` | Main assignment example (mixed currencies, signs, missing fields) |
| 2 | `input_2.txt` | `output_2.txt` | Order-independent parsing (`Paid $50 lunch` vs. `Lunch 50 USD paid`) |
| 3 | `input_3.txt` | `output_3.txt` | Attached currency symbols/codes (`+100€`, `-500₽`, `8500с.`, `1200сом`) |
| 4 | `input_4.txt` | `output_4.txt` | Missing descriptions -> assigned `"Uncategorized"` |
| 5 | `input_5.txt` | `output_5.txt` | Missing type, missing currency, and missing amount warnings |
| 6 | `input_6.txt` | `output_6.txt` | Custom template header (`TEMPLATE: [TYPE] [AMOUNT] [CURRENCY] - [NOTE]`) |
| 7 | `input_7.txt` | `output_7.txt` | Comma decimal separators (`12,50$`) and extra spaces |
| 8 | `input_8.txt` | `output_8.txt` | Comments (`#`) and blank lines ignored cleanly |
| 9 | `input_9.txt` | `output_9.txt` | Negative net balance (total expenses exceed total income) |
| 10 | `input_10.txt` | `output_10.txt` | Edge case: file with only comments and empty lines |
| 11 | `input_11.txt` | `output_11.txt` | Edge case: zero amount, non-numeric string (`abc`), double minus (`--50$`) |
| 12 | `input_12.txt` | `output_12.txt` | Full mixed batch with all 4 currencies and Russian/English notes |

---

## 8. Screenshots

### Sample Execution & Output (`input_1.txt` -> `output_1.txt`)
![Sample Output](docs/screenshots/sample_output.png)

### Test Suite Verification (12/12 Passed)
![Test Suite Results](docs/screenshots/test_results.png)
