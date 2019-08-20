package ru.readdx.splitter.dialect;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;

/**
 * Эвристическое определение кодировки по образцу байтов из начала файла.
 * <p>
 * Порядок проверок:
 * <ol>
 *     <li>метка порядка байтов (BOM) UTF-8 / UTF-16;</li>
 *     <li>UTF-16 без BOM — по доле нулевых байтов на чётных/нечётных позициях;</li>
 *     <li>строгая проверка корректности UTF-8 (чистый ASCII тоже считается UTF-8);</li>
 *     <li>выбор между windows-1251 и windows-1252 по плотности байтов старшей половины.</li>
 * </ol>
 * Последний шаг — чистая эвристика: для кириллических текстов почти все буквы
 * лежат в диапазоне 0xC0–0xFF, а в западноевропейских текстах такие байты редки.
 *
 * @since 1.0
 */
public class EncodingDetector {

    private static final Logger LOG = LoggerFactory.getLogger(EncodingDetector.class);

    public static final String UTF_8 = "UTF-8";
    public static final String UTF_16LE = "UTF-16LE";
    public static final String UTF_16BE = "UTF-16BE";
    public static final String WINDOWS_1251 = "windows-1251";
    public static final String WINDOWS_1252 = "windows-1252";

    /** Порог доли нулевых байтов для признания UTF-16 без BOM. */
    private static final double UTF16_ZERO_RATIO = 0.3d;

    /** Порог доли «кириллических» байтов среди букв для выбора windows-1251. */
    private static final double CYRILLIC_LETTER_RATIO = 0.3d;

    /**
     * Результат определения кодировки.
     */
    public static final class Result {

        private final String encoding;
        private final int bomLength;

        public Result(String encoding, int bomLength) {
            this.encoding = encoding;
            this.bomLength = bomLength;
        }

        public String getEncoding() {
            return encoding;
        }

        public int getBomLength() {
            return bomLength;
        }

        @Override
        public String toString() {
            return encoding + (bomLength > 0 ? " (BOM " + bomLength + " байт)" : "");
        }
    }

    /**
     * Определяет кодировку образца.
     *
     * @param sample байты из начала файла
     * @param length сколько байт массива реально заполнено
     * @return результат, никогда не {@code null}
     */
    public Result detect(byte[] sample, int length) {
        Result bom = detectBom(sample, length);
        if (bom != null) {
            LOG.debug("Кодировка определена по BOM: {}", bom);
            return bom;
        }
        if (length == 0) {
            return new Result(UTF_8, 0);
        }

        String utf16 = detectUtf16WithoutBom(sample, length);
        if (utf16 != null) {
            LOG.debug("Кодировка определена как {} без BOM", utf16);
            return new Result(utf16, 0);
        }

        if (isValidUtf8(sample, length)) {
            return new Result(UTF_8, 0);
        }

        String singleByte = guessSingleByte(sample, length);
        LOG.debug("Образец не является корректным UTF-8, выбрана однобайтовая кодировка {}", singleByte);
        return new Result(singleByte, 0);
    }

    /**
     * Проверяет метку порядка байтов.
     *
     * @return результат или {@code null}, если BOM отсутствует
     */
    public Result detectBom(byte[] sample, int length) {
        if (length >= 3
                && (sample[0] & 0xFF) == 0xEF
                && (sample[1] & 0xFF) == 0xBB
                && (sample[2] & 0xFF) == 0xBF) {
            return new Result(UTF_8, 3);
        }
        if (length >= 2 && (sample[0] & 0xFF) == 0xFF && (sample[1] & 0xFF) == 0xFE) {
            return new Result(UTF_16LE, 2);
        }
        if (length >= 2 && (sample[0] & 0xFF) == 0xFE && (sample[1] & 0xFF) == 0xFF) {
            return new Result(UTF_16BE, 2);
        }
        return null;
    }

    private String detectUtf16WithoutBom(byte[] sample, int length) {
        int evenZeros = 0;
        int oddZeros = 0;
        int pairs = length / 2;
        if (pairs < 2) {
            return null;
        }
        for (int i = 0; i + 1 < length; i += 2) {
            if (sample[i] == 0) {
                evenZeros++;
            }
            if (sample[i + 1] == 0) {
                oddZeros++;
            }
        }
        double evenRatio = (double) evenZeros / pairs;
        double oddRatio = (double) oddZeros / pairs;
        // Для латиницы в UTF-16LE старший (нечётный) байт почти всегда нулевой
        if (oddRatio > UTF16_ZERO_RATIO && evenRatio < UTF16_ZERO_RATIO / 3) {
            return UTF_16LE;
        }
        if (evenRatio > UTF16_ZERO_RATIO && oddRatio < UTF16_ZERO_RATIO / 3) {
            return UTF_16BE;
        }
        return null;
    }

    /**
     * Строгая проверка UTF-8. Незавершённая многобайтовая последовательность
     * в самом конце образца не считается ошибкой — образец мог оборваться
     * посреди символа.
     */
    boolean isValidUtf8(byte[] sample, int length) {
        int end = trimIncompleteUtf8Tail(sample, length);
        CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        try {
            decoder.decode(ByteBuffer.wrap(sample, 0, end));
            return true;
        } catch (CharacterCodingException e) {
            return false;
        }
    }

    /**
     * Отбрасывает с конца образца начатую, но не завершённую последовательность UTF-8.
     *
     * @return новая длина образца
     */
    static int trimIncompleteUtf8Tail(byte[] sample, int length) {
        // Ищем начальный байт последовательности не дальше 3 позиций от конца
        int lookBack = Math.min(3, length);
        for (int i = 1; i <= lookBack; i++) {
            int b = sample[length - i] & 0xFF;
            if ((b & 0xC0) == 0x80) {
                // байт продолжения — смотрим дальше назад
                continue;
            }
            int expected;
            if ((b & 0x80) == 0) {
                expected = 1;
            } else if ((b & 0xE0) == 0xC0) {
                expected = 2;
            } else if ((b & 0xF0) == 0xE0) {
                expected = 3;
            } else if ((b & 0xF8) == 0xF0) {
                expected = 4;
            } else {
                return length;
            }
            return expected > i ? length - i : length;
        }
        return length;
    }

    private String guessSingleByte(byte[] sample, int length) {
        int asciiLetters = 0;
        int highLetters = 0;
        for (int i = 0; i < length; i++) {
            int b = sample[i] & 0xFF;
            if ((b >= 'A' && b <= 'Z') || (b >= 'a' && b <= 'z')) {
                asciiLetters++;
            } else if (b >= 0xC0 || b == 0xA8 || b == 0xB8) {
                // 0xC0-0xFF — А..я, 0xA8/0xB8 — Ё/ё в windows-1251
                highLetters++;
            }
        }
        int letters = asciiLetters + highLetters;
        if (letters == 0) {
            return WINDOWS_1252;
        }
        double ratio = (double) highLetters / letters;
        return ratio >= CYRILLIC_LETTER_RATIO ? WINDOWS_1251 : WINDOWS_1252;
    }
}
