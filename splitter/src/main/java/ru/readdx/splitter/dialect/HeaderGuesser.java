package ru.readdx.splitter.dialect;

import org.apache.commons.lang3.StringUtils;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Определение наличия строки заголовка.
 * <p>
 * Основной приём — «голосование» по столбцам (тот же подход, что в
 * {@code csv.Sniffer} из стандартной библиотеки Python):
 * <ul>
 *     <li>если все значения столбца в данных числовые, а первая строка — нет, это голос «за»;</li>
 *     <li>если все значения столбца одной длины, а значение первой строки — другой, это голос «за»;</li>
 *     <li>если числовой столбец и в первой строке число — голос «против».</li>
 * </ul>
 * Если голосование не дало перевеса (например, все столбцы текстовые),
 * используется запасное правило: первая строка считается заголовком, если
 * все её значения непустые, уникальные, похожи на идентификаторы
 * и не встречаются в данных того же столбца.
 *
 * @since 1.0
 */
public class HeaderGuesser {

    private static final int MAX_DATA_ROWS = 50;
    private static final int MAX_HEADER_NAME_LENGTH = 64;

    private static final Pattern NUMBER = Pattern.compile("[+-]?(\\d+([.,]\\d*)?|[.,]\\d+)([eE][+-]?\\d+)?");
    private static final Pattern IDENTIFIER_LIKE = Pattern.compile("[\\p{L}_#][\\p{L}\\p{N}_ .\\-()/#%]*");

    /**
     * @param records записи образца, первая — кандидат в заголовок
     * @return {@code true}, если первая запись похожа на заголовок
     */
    public boolean guess(List<List<String>> records) {
        if (records == null || records.isEmpty()) {
            return false;
        }
        List<String> header = records.get(0);
        int columns = header.size();
        int dataRows = Math.min(records.size() - 1, MAX_DATA_ROWS);

        if (dataRows == 0) {
            // Единственная строка: заголовок, если в ней нет чисел
            return looksLikeNames(header);
        }

        int votes = 0;
        for (int col = 0; col < columns; col++) {
            Integer columnLength = null;
            boolean allNumeric = true;
            boolean sameLength = true;
            int seen = 0;
            for (int row = 1; row <= dataRows; row++) {
                List<String> record = records.get(row);
                if (record.size() != columns) {
                    continue;
                }
                String value = StringUtils.trim(record.get(col));
                if (StringUtils.isEmpty(value)) {
                    continue;
                }
                seen++;
                if (!isNumber(value)) {
                    allNumeric = false;
                }
                if (columnLength == null) {
                    columnLength = value.length();
                } else if (columnLength != value.length()) {
                    sameLength = false;
                }
            }
            if (seen == 0) {
                continue;
            }
            String headerValue = StringUtils.trim(header.get(col));
            if (allNumeric) {
                votes += isNumber(headerValue) ? -1 : 1;
            } else if (sameLength && headerValue.length() != columnLength) {
                // Совпадение длины голосом «против» не считаем: короткие текстовые
                // столбцы (коды, имена) часто случайно совпадают по длине с заголовком
                votes++;
            }
        }

        if (votes != 0) {
            return votes > 0;
        }
        return looksLikeNames(header) && !appearsInData(records, dataRows);
    }

    private static boolean looksLikeNames(List<String> header) {
        Set<String> unique = new HashSet<String>();
        for (String raw : header) {
            String value = StringUtils.trim(raw);
            if (StringUtils.isEmpty(value)
                    || value.length() > MAX_HEADER_NAME_LENGTH
                    || isNumber(value)
                    || !IDENTIFIER_LIKE.matcher(value).matches()
                    || !unique.add(value.toLowerCase())) {
                return false;
            }
        }
        return true;
    }

    private static boolean appearsInData(List<List<String>> records, int dataRows) {
        List<String> header = records.get(0);
        for (int row = 1; row <= dataRows; row++) {
            List<String> record = records.get(row);
            for (int col = 0; col < Math.min(header.size(), record.size()); col++) {
                if (StringUtils.equals(StringUtils.trim(header.get(col)), StringUtils.trim(record.get(col)))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isNumber(String value) {
        return value != null && NUMBER.matcher(value).matches();
    }
}
