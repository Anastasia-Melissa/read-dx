package ru.readdx.splitter.config;

import org.apache.commons.lang3.builder.ToStringBuilder;
import org.apache.commons.lang3.builder.ToStringStyle;
import ru.readdx.splitter.Constants;

import java.io.File;

/**
 * Параметры запуска сегментации.
 * <p>
 * Поля {@code encoding}, {@code delimiter} и {@code hasHeader} могут быть
 * {@code null} — это означает «определить автоматически».
 * Экземпляры неизменяемы, создаются через {@link Builder}.
 *
 * @since 1.0
 */
public final class SplitterConfig {

    private final File inputFile;
    private final File outputDirectory;
    private final long chunkSizeBytes;
    private final int sampleSizeBytes;
    private final String encoding;
    private final Character delimiter;
    private final Boolean hasHeader;
    private final boolean writeChunkHeader;
    private final boolean detectOnly;

    private SplitterConfig(Builder builder) {
        this.inputFile = builder.inputFile;
        this.outputDirectory = builder.outputDirectory;
        this.chunkSizeBytes = builder.chunkSizeBytes;
        this.sampleSizeBytes = builder.sampleSizeBytes;
        this.encoding = builder.encoding;
        this.delimiter = builder.delimiter;
        this.hasHeader = builder.hasHeader;
        this.writeChunkHeader = builder.writeChunkHeader;
        this.detectOnly = builder.detectOnly;
    }

    public static Builder builder() {
        return new Builder();
    }

    public File getInputFile() {
        return inputFile;
    }

    public File getOutputDirectory() {
        return outputDirectory;
    }

    public long getChunkSizeBytes() {
        return chunkSizeBytes;
    }

    public int getSampleSizeBytes() {
        return sampleSizeBytes;
    }

    /** @return принудительно заданная кодировка или {@code null} */
    public String getEncoding() {
        return encoding;
    }

    /** @return принудительно заданный разделитель или {@code null} */
    public Character getDelimiter() {
        return delimiter;
    }

    /** @return принудительно заданный признак заголовка или {@code null} */
    public Boolean getHasHeader() {
        return hasHeader;
    }

    public boolean isWriteChunkHeader() {
        return writeChunkHeader;
    }

    public boolean isDetectOnly() {
        return detectOnly;
    }

    @Override
    public String toString() {
        return ToStringBuilder.reflectionToString(this, ToStringStyle.SHORT_PREFIX_STYLE);
    }

    /**
     * Построитель {@link SplitterConfig}.
     */
    public static final class Builder {

        private File inputFile;
        private File outputDirectory;
        private long chunkSizeBytes = Constants.DEFAULT_CHUNK_SIZE_MB * 1024L * 1024L;
        private int sampleSizeBytes = Constants.DEFAULT_SAMPLE_SIZE_BYTES;
        private String encoding;
        private Character delimiter;
        private Boolean hasHeader;
        private boolean writeChunkHeader = true;
        private boolean detectOnly;

        private Builder() {
        }

        public Builder inputFile(File inputFile) {
            this.inputFile = inputFile;
            return this;
        }

        public Builder outputDirectory(File outputDirectory) {
            this.outputDirectory = outputDirectory;
            return this;
        }

        public Builder chunkSizeBytes(long chunkSizeBytes) {
            this.chunkSizeBytes = chunkSizeBytes;
            return this;
        }

        public Builder sampleSizeBytes(int sampleSizeBytes) {
            this.sampleSizeBytes = sampleSizeBytes;
            return this;
        }

        public Builder encoding(String encoding) {
            this.encoding = encoding;
            return this;
        }

        public Builder delimiter(Character delimiter) {
            this.delimiter = delimiter;
            return this;
        }

        public Builder hasHeader(Boolean hasHeader) {
            this.hasHeader = hasHeader;
            return this;
        }

        public Builder writeChunkHeader(boolean writeChunkHeader) {
            this.writeChunkHeader = writeChunkHeader;
            return this;
        }

        public Builder detectOnly(boolean detectOnly) {
            this.detectOnly = detectOnly;
            return this;
        }

        public SplitterConfig build() {
            if (inputFile == null) {
                throw new IllegalStateException("Не задан входной файл");
            }
            if (!detectOnly && outputDirectory == null) {
                throw new IllegalStateException("Не задан выходной каталог");
            }
            if (chunkSizeBytes <= 0) {
                throw new IllegalStateException("Размер фрагмента должен быть положительным");
            }
            if (sampleSizeBytes <= 0) {
                throw new IllegalStateException("Размер образца должен быть положительным");
            }
            return new SplitterConfig(this);
        }
    }
}
