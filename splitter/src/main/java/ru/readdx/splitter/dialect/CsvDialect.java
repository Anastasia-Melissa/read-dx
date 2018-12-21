package ru.readdx.splitter.dialect;

import org.apache.commons.lang3.builder.EqualsBuilder;
import org.apache.commons.lang3.builder.HashCodeBuilder;

/**
 * Параметры формата («диалект») CSV-файла.
 * <p>
 * Если {@link #getEscapeChar()} совпадает с {@link #getQuoteChar()},
 * экранирование выполняется удвоением кавычки (как в RFC 4180).
 * Иначе символ экранирования отменяет специальный смысл следующего символа
 * внутри поля в кавычках.
 *
 * @since 1.0
 */
public final class CsvDialect {

    private final String encoding;
    private final int bomLength;
    private final char delimiter;
    private final char quoteChar;
    private final char escapeChar;
    private final boolean hasHeader;

    private CsvDialect(Builder builder) {
        this.encoding = builder.encoding;
        this.bomLength = builder.bomLength;
        this.delimiter = builder.delimiter;
        this.quoteChar = builder.quoteChar;
        this.escapeChar = builder.escapeChar;
        this.hasHeader = builder.hasHeader;
    }

    public static Builder builder() {
        return new Builder();
    }

    /** @return каноническое имя кодировки в терминах {@link java.nio.charset.Charset} */
    public String getEncoding() {
        return encoding;
    }

    /** @return длина метки порядка байтов (BOM) в начале файла, которую нужно пропустить */
    public int getBomLength() {
        return bomLength;
    }

    public char getDelimiter() {
        return delimiter;
    }

    public char getQuoteChar() {
        return quoteChar;
    }

    public char getEscapeChar() {
        return escapeChar;
    }

    /** @return {@code true}, если экранирование кавычек выполняется их удвоением */
    public boolean isDoubleQuoteEscaping() {
        return escapeChar == quoteChar;
    }

    public boolean isHasHeader() {
        return hasHeader;
    }

    /**
     * Создаёт построитель, заполненный значениями текущего диалекта.
     * Удобно, когда нужно поменять одно поле.
     */
    public Builder toBuilder() {
        return new Builder()
                .encoding(encoding)
                .bomLength(bomLength)
                .delimiter(delimiter)
                .quoteChar(quoteChar)
                .escapeChar(escapeChar)
                .hasHeader(hasHeader);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        CsvDialect that = (CsvDialect) o;
        return new EqualsBuilder()
                .append(bomLength, that.bomLength)
                .append(delimiter, that.delimiter)
                .append(quoteChar, that.quoteChar)
                .append(escapeChar, that.escapeChar)
                .append(hasHeader, that.hasHeader)
                .append(encoding, that.encoding)
                .isEquals();
    }

    @Override
    public int hashCode() {
        return new HashCodeBuilder(17, 37)
                .append(encoding)
                .append(bomLength)
                .append(delimiter)
                .append(quoteChar)
                .append(escapeChar)
                .append(hasHeader)
                .toHashCode();
    }

    @Override
    public String toString() {
        return "CsvDialect{"
                + "encoding='" + encoding + '\''
                + ", bomLength=" + bomLength
                + ", delimiter=" + printable(delimiter)
                + ", quoteChar=" + printable(quoteChar)
                + ", escapeChar=" + printable(escapeChar)
                + ", hasHeader=" + hasHeader
                + '}';
    }

    private static String printable(char c) {
        if (c == '\t') {
            return "'\\t'";
        }
        return "'" + c + "'";
    }

    /**
     * Построитель {@link CsvDialect}. Значения по умолчанию соответствуют RFC 4180.
     */
    public static final class Builder {

        private String encoding = "UTF-8";
        private int bomLength;
        private char delimiter = ',';
        private char quoteChar = '"';
        private char escapeChar = '"';
        private boolean hasHeader = true;

        private Builder() {
        }

        public Builder encoding(String encoding) {
            this.encoding = encoding;
            return this;
        }

        public Builder bomLength(int bomLength) {
            this.bomLength = bomLength;
            return this;
        }

        public Builder delimiter(char delimiter) {
            this.delimiter = delimiter;
            return this;
        }

        public Builder quoteChar(char quoteChar) {
            this.quoteChar = quoteChar;
            return this;
        }

        public Builder escapeChar(char escapeChar) {
            this.escapeChar = escapeChar;
            return this;
        }

        public Builder hasHeader(boolean hasHeader) {
            this.hasHeader = hasHeader;
            return this;
        }

        public CsvDialect build() {
            if (encoding == null) {
                throw new IllegalStateException("Кодировка не задана");
            }
            if (delimiter == quoteChar) {
                throw new IllegalStateException("Разделитель не может совпадать с символом кавычки");
            }
            return new CsvDialect(this);
        }
    }
}
