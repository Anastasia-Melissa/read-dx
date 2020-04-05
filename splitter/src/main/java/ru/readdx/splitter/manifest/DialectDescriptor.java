package ru.readdx.splitter.manifest;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import ru.readdx.splitter.dialect.CsvDialect;

/**
 * Представление {@link CsvDialect} для сериализации в JSON.
 * Символы хранятся строками, чтобы табуляция и прочие спецсимволы
 * корректно читались любым JSON-парсером.
 *
 * @since 1.0
 */
@JsonPropertyOrder({"encoding", "bomLength", "delimiter", "quoteChar", "escapeChar", "hasHeader"})
public class DialectDescriptor {

    private String encoding;
    private int bomLength;
    private String delimiter;
    private String quoteChar;
    private String escapeChar;
    private boolean hasHeader;

    public DialectDescriptor() {
        // для Jackson
    }

    public static DialectDescriptor from(CsvDialect dialect) {
        DialectDescriptor descriptor = new DialectDescriptor();
        descriptor.setEncoding(dialect.getEncoding());
        descriptor.setBomLength(dialect.getBomLength());
        descriptor.setDelimiter(String.valueOf(dialect.getDelimiter()));
        descriptor.setQuoteChar(String.valueOf(dialect.getQuoteChar()));
        descriptor.setEscapeChar(String.valueOf(dialect.getEscapeChar()));
        descriptor.setHasHeader(dialect.isHasHeader());
        return descriptor;
    }

    public String getEncoding() {
        return encoding;
    }

    public void setEncoding(String encoding) {
        this.encoding = encoding;
    }

    public int getBomLength() {
        return bomLength;
    }

    public void setBomLength(int bomLength) {
        this.bomLength = bomLength;
    }

    public String getDelimiter() {
        return delimiter;
    }

    public void setDelimiter(String delimiter) {
        this.delimiter = delimiter;
    }

    public String getQuoteChar() {
        return quoteChar;
    }

    public void setQuoteChar(String quoteChar) {
        this.quoteChar = quoteChar;
    }

    public String getEscapeChar() {
        return escapeChar;
    }

    public void setEscapeChar(String escapeChar) {
        this.escapeChar = escapeChar;
    }

    public boolean isHasHeader() {
        return hasHeader;
    }

    public void setHasHeader(boolean hasHeader) {
        this.hasHeader = hasHeader;
    }
}
