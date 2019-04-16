package ru.readdx.splitter.io;

import java.io.Closeable;
import java.io.Flushable;
import java.io.IOException;
import java.io.Writer;
import java.util.List;

/**
 * Запись CSV в нормализованном виде (RFC 4180):
 * разделитель — запятая, кавычка — {@code "}, экранирование удвоением,
 * перевод строки — {@code \n}.
 * <p>
 * Поле берётся в кавычки только если содержит запятую, кавычку
 * или перевод строки, либо начинается/заканчивается пробелом.
 *
 * @since 1.0
 */
public final class CsvRecordWriter implements Closeable, Flushable {

    private static final char DELIMITER = ',';
    private static final char QUOTE = '"';
    private static final char LINE_SEPARATOR = '\n';

    private final Writer writer;

    public CsvRecordWriter(Writer writer) {
        if (writer == null) {
            throw new IllegalArgumentException("writer не может быть null");
        }
        this.writer = writer;
    }

    public void writeRecord(List<String> fields) throws IOException {
        if (fields.size() == 1 && (fields.get(0) == null || fields.get(0).isEmpty())) {
            // Запись из одного пустого поля нельзя писать пустой строкой:
            // при чтении пустые строки пропускаются и запись бы потерялась
            writer.write(QUOTE);
            writer.write(QUOTE);
            writer.write(LINE_SEPARATOR);
            return;
        }
        for (int i = 0, n = fields.size(); i < n; i++) {
            if (i > 0) {
                writer.write(DELIMITER);
            }
            writeField(fields.get(i));
        }
        writer.write(LINE_SEPARATOR);
    }

    private void writeField(String value) throws IOException {
        if (value == null || value.isEmpty()) {
            return;
        }
        if (!needsQuoting(value)) {
            writer.write(value);
            return;
        }
        writer.write(QUOTE);
        for (int i = 0, n = value.length(); i < n; i++) {
            char c = value.charAt(i);
            if (c == QUOTE) {
                writer.write(QUOTE);
            }
            writer.write(c);
        }
        writer.write(QUOTE);
    }

    static boolean needsQuoting(String value) {
        if (value.charAt(0) == ' ' || value.charAt(value.length() - 1) == ' ') {
            return true;
        }
        for (int i = 0, n = value.length(); i < n; i++) {
            char c = value.charAt(i);
            if (c == DELIMITER || c == QUOTE || c == '\n' || c == '\r') {
                return true;
            }
        }
        return false;
    }

    @Override
    public void flush() throws IOException {
        writer.flush();
    }

    @Override
    public void close() throws IOException {
        writer.close();
    }
}
