package com.tieba.common;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.util.Collections;
import java.util.List;

/**
 * 统一分页封装（技术项 T05）。
 *
 * <p>结构与 docs/03-接口规范与接口清单.md 1.5 节一致。
 * <b>约定：</b>{@code page} 从 1 开始；{@code size} 默认 10、上限 50；
 * 空结果 {@code records} 返回空集合，<b>绝不返回 {@code null}</b>。
 *
 * @param <T> 列表元素类型
 */
@Data
@Schema(description = "分页结果")
public class PageResult<T> implements Serializable {

    /** 每页条数上限（docs/00 第 4 节） */
    public static final int MAX_SIZE = 50;
    /** 默认每页条数 */
    public static final int DEFAULT_SIZE = 10;

    @Schema(description = "总记录数")
    private long total;

    @Schema(description = "总页数")
    private long pages;

    @Schema(description = "当前页，从 1 开始")
    private long current;

    @Schema(description = "每页条数")
    private long size;

    @Schema(description = "数据数组，空结果为 []")
    private List<T> records;

    public PageResult() {
    }

    public PageResult(long total, long current, long size, List<T> records) {
        this.total = total;
        this.current = current;
        this.size = size;
        this.records = records == null ? Collections.emptyList() : records;
        this.pages = size <= 0 ? 0 : (total + size - 1) / size;
    }

    public static <T> PageResult<T> of(long total, long current, long size, List<T> records) {
        return new PageResult<>(total, current, size, records);
    }

    public static <T> PageResult<T> empty(long current, long size) {
        return new PageResult<>(0, current, size, Collections.emptyList());
    }

    /** 规范化页码：小于 1 一律按 1 处理 */
    public static int normalizePage(Integer page) {
        return (page == null || page < 1) ? 1 : page;
    }

    /** 规范化每页条数：null 取默认，超出上限按上限处理，不报错 */
    public static int normalizeSize(Integer size) {
        if (size == null || size < 1) {
            return DEFAULT_SIZE;
        }
        return Math.min(size, MAX_SIZE);
    }

    /** 计算 SQL OFFSET */
    public static int offset(int page, int size) {
        return (page - 1) * size;
    }
}
