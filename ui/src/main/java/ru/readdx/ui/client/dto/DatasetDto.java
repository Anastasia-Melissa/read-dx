package ru.readdx.ui.client.dto;

import java.util.Collections;
import java.time.OffsetDateTime;
import java.util.Map;

/**
 * Набор данных в ответе API ({@code DatasetOut}).
 *
 * @since 1.0
 */
public class DatasetDto {

    public static final String STATUS_PENDING = "pending";
    public static final String STATUS_SPLITTING = "splitting";
    public static final String STATUS_PROFILING = "profiling";
    public static final String STATUS_COMPLETED = "completed";
    public static final String STATUS_FAILED = "failed";

    private String id;
    private String originalName;
    private long sizeBytes;
    private String status;
    private String error;
    private int chunkSizeMb;
    private Map<String, Object> options = Collections.emptyMap();
    private DialectDto dialect;
    private Integer columnCount;
    private Long rowCount;
    private Long irregularRowCount;
    private Integer chunkCount;
    private Long splitMillis;
    private Long profileMillis;
    private OffsetDateTime createdAt;
    private OffsetDateTime startedAt;
    private OffsetDateTime finishedAt;

    /** @return {@code true}, если набор ещё обрабатывается */
    public boolean isActive() {
        return STATUS_PENDING.equals(status) || STATUS_SPLITTING.equals(status) || STATUS_PROFILING.equals(status);
    }

    public boolean isCompleted() {
        return STATUS_COMPLETED.equals(status);
    }

    public boolean isFailed() {
        return STATUS_FAILED.equals(status);
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getOriginalName() {
        return originalName;
    }

    public void setOriginalName(String originalName) {
        this.originalName = originalName;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    public void setSizeBytes(long sizeBytes) {
        this.sizeBytes = sizeBytes;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getError() {
        return error;
    }

    public void setError(String error) {
        this.error = error;
    }

    public int getChunkSizeMb() {
        return chunkSizeMb;
    }

    public void setChunkSizeMb(int chunkSizeMb) {
        this.chunkSizeMb = chunkSizeMb;
    }

    public Map<String, Object> getOptions() {
        return options;
    }

    public void setOptions(Map<String, Object> options) {
        this.options = options;
    }

    public DialectDto getDialect() {
        return dialect;
    }

    public void setDialect(DialectDto dialect) {
        this.dialect = dialect;
    }

    public Integer getColumnCount() {
        return columnCount;
    }

    public void setColumnCount(Integer columnCount) {
        this.columnCount = columnCount;
    }

    public Long getRowCount() {
        return rowCount;
    }

    public void setRowCount(Long rowCount) {
        this.rowCount = rowCount;
    }

    public Long getIrregularRowCount() {
        return irregularRowCount;
    }

    public void setIrregularRowCount(Long irregularRowCount) {
        this.irregularRowCount = irregularRowCount;
    }

    public Integer getChunkCount() {
        return chunkCount;
    }

    public void setChunkCount(Integer chunkCount) {
        this.chunkCount = chunkCount;
    }

    public Long getSplitMillis() {
        return splitMillis;
    }

    public void setSplitMillis(Long splitMillis) {
        this.splitMillis = splitMillis;
    }

    public Long getProfileMillis() {
        return profileMillis;
    }

    public void setProfileMillis(Long profileMillis) {
        this.profileMillis = profileMillis;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(OffsetDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public OffsetDateTime getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(OffsetDateTime startedAt) {
        this.startedAt = startedAt;
    }

    public OffsetDateTime getFinishedAt() {
        return finishedAt;
    }

    public void setFinishedAt(OffsetDateTime finishedAt) {
        this.finishedAt = finishedAt;
    }
}
