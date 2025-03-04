package ru.readdx.ui.client;

/**
 * Параметры обработки, передаваемые в API при регистрации набора.
 * {@code null} означает «определить автоматически» / «значение по умолчанию».
 *
 * @since 1.0
 */
public class ProcessingOptions {

    private Integer chunkSizeMb;
    private String encoding;
    private String delimiter;
    private Boolean hasHeader;

    public Integer getChunkSizeMb() {
        return chunkSizeMb;
    }

    public void setChunkSizeMb(Integer chunkSizeMb) {
        this.chunkSizeMb = chunkSizeMb;
    }

    public String getEncoding() {
        return encoding;
    }

    public void setEncoding(String encoding) {
        this.encoding = encoding;
    }

    public String getDelimiter() {
        return delimiter;
    }

    public void setDelimiter(String delimiter) {
        this.delimiter = delimiter;
    }

    public Boolean getHasHeader() {
        return hasHeader;
    }

    public void setHasHeader(Boolean hasHeader) {
        this.hasHeader = hasHeader;
    }
}
