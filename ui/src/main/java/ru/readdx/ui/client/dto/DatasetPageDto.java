package ru.readdx.ui.client.dto;

import java.util.ArrayList;
import java.util.List;

/**
 * Страница списка наборов данных.
 *
 * @since 1.0
 */
public class DatasetPageDto {

    private List<DatasetDto> items = new ArrayList<DatasetDto>();
    private int total;
    private int limit;
    private int offset;

    /** @return номер текущей страницы, начиная с 0 */
    public int getPage() {
        return limit == 0 ? 0 : offset / limit;
    }

    public int getPageCount() {
        return limit == 0 ? 1 : Math.max(1, (total + limit - 1) / limit);
    }

    public boolean isHasPrevious() {
        return offset > 0;
    }

    public boolean isHasNext() {
        return offset + limit < total;
    }

    public List<DatasetDto> getItems() {
        return items;
    }

    public void setItems(List<DatasetDto> items) {
        this.items = items;
    }

    public int getTotal() {
        return total;
    }

    public void setTotal(int total) {
        this.total = total;
    }

    public int getLimit() {
        return limit;
    }

    public void setLimit(int limit) {
        this.limit = limit;
    }

    public int getOffset() {
        return offset;
    }

    public void setOffset(int offset) {
        this.offset = offset;
    }
}
