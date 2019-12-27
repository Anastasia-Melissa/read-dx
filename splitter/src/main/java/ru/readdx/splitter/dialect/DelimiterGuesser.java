package ru.readdx.splitter.dialect;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ru.readdx.splitter.io.CsvRecordReader;

import java.io.IOException;
import java.io.StringReader;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Определение разделителя полей.
 * <p>
 * Образец разбирается с каждым кандидатом в разделители. Для каждого кандидата
 * считается, сколько полей получилось в каждой записи. Правильный разделитель
 * даёт одинаковое (модальное) число полей больше одного в подавляющем
 * большинстве записей. Побеждает кандидат с наибольшей долей «модальных» записей,
 * при равенстве — с большим числом полей, далее — по порядку в {@link #CANDIDATES}.
 *
 * @since 1.0
 */
public class DelimiterGuesser {

    private static final Logger LOG = LoggerFactory.getLogger(DelimiterGuesser.class);

    /** Кандидаты в разделители в порядке предпочтения. */
    static final char[] CANDIDATES = {',', ';', '\t', '|'};

    /** Разделитель, если ни один кандидат не подошёл (файл из одного столбца). */
    static final char FALLBACK = ',';

    private static final int MAX_RECORDS = 100;

    /**
     * @param sample          декодированный образец текста
     * @param quote           символ кавычки
     * @param escape          символ экранирования
     * @param sampleTruncated {@code true}, если образец обрезан и последняя запись может быть неполной
     */
    public char guess(String sample, char quote, char escape, boolean sampleTruncated) {
        char best = FALLBACK;
        double bestConsistency = 0d;
        int bestFields = 1;

        for (char candidate : CANDIDATES) {
            if (candidate == quote) {
                continue;
            }
            Score score = score(sample, candidate, quote, escape, sampleTruncated);
            if (LOG.isDebugEnabled()) {
                LOG.debug("Кандидат {}: модальное число полей {}, согласованность {}",
                        printable(candidate), score.modalFields, score.consistency);
            }
            if (score.modalFields <= 1) {
                continue;
            }
            boolean better = score.consistency > bestConsistency + 1e-9
                    || (Math.abs(score.consistency - bestConsistency) <= 1e-9 && score.modalFields > bestFields);
            if (better) {
                best = candidate;
                bestConsistency = score.consistency;
                bestFields = score.modalFields;
            }
        }
        return best;
    }

    private Score score(String sample, char delimiter, char quote, char escape, boolean sampleTruncated) {
        Map<Integer, Integer> histogram = new HashMap<Integer, Integer>();
        int records = 0;
        CsvRecordReader reader = new CsvRecordReader(new StringReader(sample), delimiter, quote, escape);
        try {
            List<String> record;
            Integer pendingSize = null;
            while ((record = reader.readRecord()) != null && records < MAX_RECORDS + 1) {
                // Учитываем запись с задержкой на одну: последнюю запись обрезанного образца отбрасываем
                if (pendingSize != null) {
                    increment(histogram, pendingSize);
                    records++;
                }
                pendingSize = record.size();
            }
            if (pendingSize != null && (!sampleTruncated || records == 0)) {
                increment(histogram, pendingSize);
                records++;
            }
        } catch (IOException e) {
            // StringReader не бросает IOException, но сигнатура обязывает
            throw new IllegalStateException(e);
        }

        int modalFields = 0;
        int modalCount = 0;
        for (Map.Entry<Integer, Integer> entry : histogram.entrySet()) {
            int fields = entry.getKey();
            int count = entry.getValue();
            if (count > modalCount || (count == modalCount && fields > modalFields)) {
                modalFields = fields;
                modalCount = count;
            }
        }
        double consistency = records == 0 ? 0d : (double) modalCount / records;
        return new Score(modalFields, consistency);
    }

    private static void increment(Map<Integer, Integer> histogram, int key) {
        Integer current = histogram.get(key);
        histogram.put(key, current == null ? 1 : current + 1);
    }

    private static String printable(char c) {
        return c == '\t' ? "\\t" : String.valueOf(c);
    }

    private static final class Score {
        private final int modalFields;
        private final double consistency;

        private Score(int modalFields, double consistency) {
            this.modalFields = modalFields;
            this.consistency = consistency;
        }
    }
}
