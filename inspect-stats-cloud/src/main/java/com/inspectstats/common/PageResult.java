package com.inspectstats.common;

import com.fasterxml.jackson.annotation.JsonProperty;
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

    /**
     * Page size.
     *
     * <p>显式声明 {@code @JsonProperty}：运行时 Jackson 使用 SNAKE_CASE，但单元测试的
     * standalone MockMvc 不加载该配置，缺注解会导致两侧字段名不一致。</p>
     */
    @JsonProperty("page_size")
    private int pageSize;

    /** Data list */
    private List<T> records;

    /**
     * Creates a page of records.
     *
     * <p>Paging is applied in memory (see {@code InspectItemService}) so that a single code
     * path serves both SQLite and PostgreSQL, whose LIMIT/OFFSET dialects differ.</p>
     *
     * @param total    total number of matching records before paging
     * @param page     current page number, 1-based
     * @param pageSize number of records per page
     * @param records  records of the current page; empty when the page is out of range
     * @param <T>      record type
     * @return the page result
     */
    public static <T> PageResult<T> of(long total, int page, int pageSize, List<T> records) {
        return new PageResult<>(total, page, pageSize, records);
    }
}
