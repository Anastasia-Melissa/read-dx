package ru.readdx.splitter.dialect;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Определение символа кавычки и способа экранирования по текстовому образцу.
 *
 * @since 1.0
 */
public class QuoteGuesser {

    /** Символы, которые рассматриваются как возможные разделители при поиске границ полей. */
    private static final String BOUNDARY_CHARS = ",;\t|";

    private static final Pattern DOUBLE_QUOTE_AT_BOUNDARY = boundaryPattern('"');
    private static final Pattern SINGLE_QUOTE_AT_BOUNDARY = boundaryPattern('\'');

    /**
     * Выбирает символ кавычки. Одинарная кавычка выбирается только если она
     * встречается на границах полей заметно чаще двойной: апострофы внутри
     * обычного текста на границах полей почти не стоят.
     */
    public char guessQuote(String sample) {
        int doubleCount = count(DOUBLE_QUOTE_AT_BOUNDARY, sample);
        int singleCount = count(SINGLE_QUOTE_AT_BOUNDARY, sample);
        if (singleCount > 0 && singleCount > doubleCount * 2) {
            return '\'';
        }
        return '"';
    }

    /**
     * Определяет символ экранирования для выбранной кавычки.
     * Если встречаются конструкции вида {@code \"}, но не встречается удвоенная
     * кавычка внутри значения, считаем, что используется обратная косая черта.
     *
     * @return символ экранирования; совпадает с {@code quote} при экранировании удвоением
     */
    public char guessEscape(String sample, char quote) {
        int backslashEscapes = 0;
        int doubledQuotes = 0;
        int length = sample.length();
        int lastEscapedQuote = -1;
        for (int i = 1; i < length; i++) {
            char c = sample.charAt(i);
            if (c != quote) {
                continue;
            }
            char prev = sample.charAt(i - 1);
            if (prev == '\\' && (i < 2 || sample.charAt(i - 2) != '\\')) {
                backslashEscapes++;
                lastEscapedQuote = i;
            } else if (prev == quote && i - 1 != lastEscapedQuote && !isEmptyQuotedField(sample, i - 1)) {
                doubledQuotes++;
                // пропускаем вторую кавычку пары, чтобы """" не считалось дважды
                i++;
            }
        }
        if (backslashEscapes > 0 && doubledQuotes == 0) {
            return '\\';
        }
        return quote;
    }

    /**
     * Проверяет, что пара кавычек, начинающаяся в {@code start}, — это пустое поле
     * вида {@code ,"",}, а не экранированная кавычка.
     */
    private static boolean isEmptyQuotedField(String sample, int start) {
        boolean leftBoundary = start == 0 || isBoundary(sample.charAt(start - 1));
        int after = start + 2;
        boolean rightBoundary = after >= sample.length() || isBoundary(sample.charAt(after));
        return leftBoundary && rightBoundary;
    }

    private static boolean isBoundary(char c) {
        return BOUNDARY_CHARS.indexOf(c) >= 0 || c == '\n' || c == '\r';
    }

    private static Pattern boundaryPattern(char quote) {
        String q = Pattern.quote(String.valueOf(quote));
        return Pattern.compile("(?m)(?:^|[,;\\t|])" + q + "|" + q + "(?:$|[,;\\t|])");
    }

    private static int count(Pattern pattern, String sample) {
        Matcher matcher = pattern.matcher(sample);
        int count = 0;
        while (matcher.find()) {
            count++;
        }
        return count;
    }
}
