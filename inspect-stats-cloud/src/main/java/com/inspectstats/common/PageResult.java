package com.inspectstats.common;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Paginated query result.
 *
 * @param <T> data type
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PageResult<T> {

    /** Total record count */
    private long total;

    /** Current page number */
    private int page;

    /** Page size */
    private int pageSize;

    /** Data list */
    private List<T> records;

    public static <T> PageResult<T> of(long total, int page, int pageSize, List<T> records) {
        return new PageResult<>(total, page, pageSize, records);
    }
}
