package ru.readdx.ui.client.dto;

/**
 * Фрагмент набора данных.
 *
 * @since 1.0
 */
public class ChunkDto {

    private int index;
    private long firstRow;
    private long rowCount;
    private long byteSize;

    public int getIndex() {
        return index;
    }

    public void setIndex(int index) {
        this.index = index;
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
