package ru.readdx.splitter.util;

import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Приведение имён столбцов к виду, пригодному для дальнейшей обработки:
 * пустые имена заменяются на {@code column_N}, повторяющиеся получают суффикс {@code _2}, {@code _3} и т.д.
 *
 * @since 1.0
 */
public final class ColumnNameNormalizer {

    private ColumnNameNormalizer() {
    }

    /**
     * Нормализует заголовок.
     *
     * @param header исходные значения первой строки
     * @return новый список уникальных непустых имён той же длины
     */
    public static List<String> normalize(List<String> header) {
        List<String> result = new ArrayList<String>(header.size());
        Set<String> used = new HashSet<String>();
        for (int i = 0; i < header.size(); i++) {
            String name = StringUtils.trimToEmpty(header.get(i));
            if (name.isEmpty()) {
                name = generatedName(i);
            }
            String candidate = name;
            int suffix = 2;
            while (!used.add(candidate.toLowerCase())) {
                candidate = name + "_" + suffix++;
            }
            result.add(candidate);
        }
        return result;
    }

    /**
     * Генерирует имена для файла без заголовка.
     */
    public static List<String> generate(int count) {
        List<String> result = new ArrayList<String>(count);
        for (int i = 0; i < count; i++) {
            result.add(generatedName(i));
        }
        return result;
    }

    private static String generatedName(int index) {
        return "column_" + (index + 1);
    }
}
