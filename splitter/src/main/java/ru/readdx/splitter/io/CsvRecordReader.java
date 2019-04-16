package ru.readdx.splitter.io;

import ru.readdx.splitter.Constants;
import ru.readdx.splitter.dialect.CsvDialect;

import java.io.Closeable;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;

/**
 * Потоковое чтение CSV-записей с учётом кавычек и экранирования.
 * <p>
 * Реализован конечный автомат на четыре состояния. Разбор «снисходительный»:
 * <ul>
 *     <li>кавычка в середине поля без кавычек считается обычным символом;</li>
 *     <li>символы между закрывающей кавычкой и разделителем добавляются к полю;</li>
 *     <li>незакрытая кавычка в конце файла не прерывает чтение, а учитывается
 *         в счётчике {@link #getUnterminatedQuoteCount()};</li>
 *     <li>пустые строки между записями пропускаются.</li>
 * </ul>
 * Перевод строки внутри поля в кавычках является частью значения, поэтому
 * одна запись может занимать несколько физических строк файла.
 * <p>
 * Класс не потокобезопасен.
 *
 * @since 1.0
 */
public final class CsvRecordReader implements Closeable {

    private static final int STATE_FIELD_START = 0;
    private static final int STATE_UNQUOTED = 1;
    private static final int STATE_QUOTED = 2;
    private static final int STATE_AFTER_QUOTE = 3;

    private static final int EOF = -1;

    private final Reader reader;
    private final char delimiter;
    private final char quote;
    private final char escape;
    private final boolean doubleQuoteEscaping;

    private final char[] buffer = new char[Constants.IO_BUFFER_SIZE];
    private int position;
    private int limit;

    private final StringBuilder field = new StringBuilder(128);

    private long recordCount;
    private long unterminatedQuoteCount;

    public CsvRecordReader(Reader reader, CsvDialect dialect) {
        this(reader, dialect.getDelimiter(), dialect.getQuoteChar(), dialect.getEscapeChar());
    }

    public CsvRecordReader(Reader reader, char delimiter, char quote, char escape) {
        if (reader == null) {
            throw new IllegalArgumentException("reader не может быть null");
        }
        this.reader = reader;
        this.delimiter = delimiter;
        this.quote = quote;
        this.escape = escape;
        this.doubleQuoteEscaping = escape == quote;
    }

    /**
     * Читает следующую запись.
     *
     * @return список значений полей или {@code null}, если достигнут конец файла
     * @throws IOException при ошибке чтения
     */
    public List<String> readRecord() throws IOException {
        int c = read();
        // Пропускаем пустые строки между записями
        while (c == '\n' || c == '\r') {
            if (c == '\r' && peek() == '\n') {
                read();
            }
            c = read();
        }
        if (c == EOF) {
            return null;
        }

        List<String> fields = new ArrayList<String>();
        field.setLength(0);
        int state = STATE_FIELD_START;

        while (true) {
            if (c == EOF) {
                if (state == STATE_QUOTED) {
                    unterminatedQuoteCount++;
                }
                fields.add(field.toString());
                recordCount++;
                return fields;
            }

            switch (state) {
                case STATE_FIELD_START:
                    if (c == quote) {
                        state = STATE_QUOTED;
                    } else if (c == delimiter) {
                        fields.add("");
                    } else if (c == '\n' || c == '\r') {
                        consumeLineBreak(c);
                        fields.add("");
                        recordCount++;
                        return fields;
                    } else {
                        field.append((char) c);
                        state = STATE_UNQUOTED;
                    }
                    break;

                case STATE_UNQUOTED:
                    if (c == delimiter) {
                        fields.add(field.toString());
                        field.setLength(0);
                        state = STATE_FIELD_START;
                    } else if (c == '\n' || c == '\r') {
                        consumeLineBreak(c);
                        fields.add(field.toString());
                        recordCount++;
                        return fields;
                    } else {
                        field.append((char) c);
                    }
                    break;

                case STATE_QUOTED:
                    if (doubleQuoteEscaping) {
                        if (c == quote) {
                            if (peek() == quote) {
                                read();
                                field.append(quote);
                            } else {
                                state = STATE_AFTER_QUOTE;
                            }
                        } else {
                            field.append((char) c);
                        }
                    } else {
                        if (c == escape) {
                            int next = read();
                            if (next == EOF) {
                                field.append(escape);
                                c = EOF;
                                continue;
                            }
                            field.append((char) next);
                        } else if (c == quote) {
                            state = STATE_AFTER_QUOTE;
                        } else {
                            field.append((char) c);
                        }
                    }
                    break;

                case STATE_AFTER_QUOTE:
                    if (c == delimiter) {
                        fields.add(field.toString());
                        field.setLength(0);
                        state = STATE_FIELD_START;
                    } else if (c == '\n' || c == '\r') {
                        consumeLineBreak(c);
                        fields.add(field.toString());
                        recordCount++;
                        return fields;
                    } else {
                        // Мусор после закрывающей кавычки: сохраняем как есть
                        field.append((char) c);
                    }
                    break;

                default:
                    throw new IllegalStateException("Неизвестное состояние автомата: " + state);
            }
            c = read();
        }
    }

    /** @return сколько записей прочитано на текущий момент */
    public long getRecordCount() {
        return recordCount;
    }

    /** @return сколько раз файл (фактически — последняя запись) закончился внутри кавычек */
    public long getUnterminatedQuoteCount() {
        return unterminatedQuoteCount;
    }

    @Override
    public void close() throws IOException {
        reader.close();
    }

    private void consumeLineBreak(int c) throws IOException {
        if (c == '\r' && peek() == '\n') {
            read();
        }
    }

    private int read() throws IOException {
        if (position >= limit && !fill()) {
            return EOF;
        }
        return buffer[position++];
    }

    private int peek() throws IOException {
        if (position >= limit && !fill()) {
            return EOF;
        }
        return buffer[position];
    }

    private boolean fill() throws IOException {
        int n;
        do {
            n = reader.read(buffer, 0, buffer.length);
        } while (n == 0);
        if (n < 0) {
            position = 0;
            limit = 0;
            return false;
        }
        position = 0;
        limit = n;
        return true;
    }
}
