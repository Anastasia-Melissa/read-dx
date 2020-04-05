package ru.readdx.splitter.manifest;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;

/**
 * Описание одного фрагмента в манифесте.
 *
 * @since 1.0
 */
@JsonPropertyOrder({"index", "file", "firstRow", "rowCount", "byteSize"})
public class ChunkDescriptor {

    /** Порядковый номер фрагмента, начиная с 0. */
    private int index;

    /** Имя файла фрагмента относительно каталога манифеста. */
    private String file;

    /** Номер первой записи данных фрагмента в исходном файле (с 0, без учёта заголовка). */
    private long firstRow;

    /** Количество записей данных во фрагменте (без строки заголовка). */
    private long rowCount;

    /** Размер файла фрагмента в байтах. */
    private long byteSize;

    public ChunkDescriptor() {
        // для Jackson
    }

    public ChunkDescriptor(int index, String file, long firstRow, long rowCount, long byteSize) {
        this.index = index;
        this.file = file;
        this.firstRow = firstRow;
        this.rowCount = rowCount;
        this.byteSize = byteSize;
    }

    public int getIndex() {
        return index;
    }

    public void setIndex(int index) {
        this.index = index;
    }

    public String getFile() {
        return file;
    }

    public void setFile(String file) {
        this.file = file;
    }

    public long getFirstRow() {
        return firstRow;
    }

    public void setFirstRow(long firstRow) {
        this.firstRow = firstRow;
    }

    public long getRowCount() {
        return rowCount;
    }

    public void setRowCount(long rowCount) {
        this.rowCount = rowCount;
    }

    public long getByteSize() {
        return byteSize;
    }

    public void setByteSize(long byteSize) {
        this.byteSize = byteSize;
    }
}
