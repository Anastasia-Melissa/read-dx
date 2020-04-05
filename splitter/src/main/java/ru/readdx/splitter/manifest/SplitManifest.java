package ru.readdx.splitter.manifest;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;

import java.util.ArrayList;
import java.util.List;

/**
 * Манифест результата сегментации. Сохраняется в {@code manifest.json}
 * рядом с фрагментами и служит входными данными для этапа профилирования.
 * <p>
 * Все фрагменты записываются в UTF-8 в нормализованном виде RFC 4180
 * (разделитель — запятая, кавычка — {@code "}, перевод строки — {@code \n}),
 * независимо от диалекта исходного файла.
 *
 * @since 1.0
 */
@JsonPropertyOrder({"formatVersion", "createdAt", "sourceFile", "sourceSizeBytes", "dialect",
        "columns", "chunkEncoding", "chunkHasHeader", "totalRows", "irregularRows",
        "unterminatedQuotes", "elapsedMillis", "chunks"})
public class SplitManifest {

    private int formatVersion;
    private String createdAt;
    private String sourceFile;
    private long sourceSizeBytes;
    private DialectDescriptor dialect;
    private List<String> columns = new ArrayList<String>();
    private String chunkEncoding;
    private boolean chunkHasHeader;
    private long totalRows;

    /** Записи, у которых число полей не совпадает с числом столбцов. */
    private long irregularRows;

    /** Сколько раз файл закончился внутри незакрытой кавычки. */
    private long unterminatedQuotes;

    private long elapsedMillis;
    private List<ChunkDescriptor> chunks = new ArrayList<ChunkDescriptor>();

    public int getFormatVersion() {
        return formatVersion;
    }

    public void setFormatVersion(int formatVersion) {
        this.formatVersion = formatVersion;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }

    public String getSourceFile() {
        return sourceFile;
    }

    public void setSourceFile(String sourceFile) {
        this.sourceFile = sourceFile;
    }

    public long getSourceSizeBytes() {
        return sourceSizeBytes;
    }

    public void setSourceSizeBytes(long sourceSizeBytes) {
        this.sourceSizeBytes = sourceSizeBytes;
    }

    public DialectDescriptor getDialect() {
        return dialect;
    }

    public void setDialect(DialectDescriptor dialect) {
        this.dialect = dialect;
    }

    public List<String> getColumns() {
        return columns;
    }

    public void setColumns(List<String> columns) {
        this.columns = columns;
    }

    public String getChunkEncoding() {
        return chunkEncoding;
    }

    public void setChunkEncoding(String chunkEncoding) {
        this.chunkEncoding = chunkEncoding;
    }

    public boolean isChunkHasHeader() {
        return chunkHasHeader;
    }

    public void setChunkHasHeader(boolean chunkHasHeader) {
        this.chunkHasHeader = chunkHasHeader;
    }

    public long getTotalRows() {
        return totalRows;
    }

    public void setTotalRows(long totalRows) {
        this.totalRows = totalRows;
    }

    public long getIrregularRows() {
        return irregularRows;
    }

    public void setIrregularRows(long irregularRows) {
        this.irregularRows = irregularRows;
    }

    public long getUnterminatedQuotes() {
        return unterminatedQuotes;
    }

    public void setUnterminatedQuotes(long unterminatedQuotes) {
        this.unterminatedQuotes = unterminatedQuotes;
    }

    public long getElapsedMillis() {
        return elapsedMillis;
    }

    public void setElapsedMillis(long elapsedMillis) {
        this.elapsedMillis = elapsedMillis;
    }

    public List<ChunkDescriptor> getChunks() {
        return chunks;
    }

    public void setChunks(List<ChunkDescriptor> chunks) {
        this.chunks = chunks;
    }
}
