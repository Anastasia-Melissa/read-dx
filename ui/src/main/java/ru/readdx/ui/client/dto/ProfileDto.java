package ru.readdx.ui.client.dto;

import java.util.ArrayList;
import java.util.List;

/**
 * Профиль набора данных: характеристики всех столбцов.
 *
 * @since 1.0
 */
public class ProfileDto {

    private String datasetId;
    private long rowCount;
    private int columnCount;
    private List<String> keyCandidates = new ArrayList<String>();
    private List<ColumnProfileDto> columns = new ArrayList<ColumnProfileDto>();

    public String getDatasetId() {
        return datasetId;
    }

    public void setDatasetId(String datasetId) {
        this.datasetId = datasetId;
    }

    public long getRowCount() {
        return rowCount;
    }

    public void setRowCount(long rowCount) {
        this.rowCount = rowCount;
    }

    public int getColumnCount() {
        return columnCount;
    }

    public void setColumnCount(int columnCount) {
        this.columnCount = columnCount;
    }

    public List<String> getKeyCandidates() {
        return keyCandidates;
    }

    public void setKeyCandidates(List<String> keyCandidates) {
        this.keyCandidates = keyCandidates;
    }

    public List<ColumnProfileDto> getColumns() {
        return columns;
    }

    public void setColumns(List<ColumnProfileDto> columns) {
        this.columns = columns;
    }
}
