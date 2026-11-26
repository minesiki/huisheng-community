package com.tieba.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 搜索记录 tb_search_log（UC83 热搜榜的数据来源）。
 *
 * <p>热搜榜统计的是<b>真实搜索次数</b>，不是内容热度。写入规则见
 * {@code com.tieba.service.HotSearchService#record}：
 * <ul>
 *   <li>只在搜索成功且 {@code page = 1} 时记一条，翻页不重复计数</li>
 *   <li>关键词去首尾空格后非空、长度 ≤ 100、且不是敏感词</li>
 *   <li>同一关键词在同一用户 / 同一 IP 上去重窗口内只记一次</li>
 * </ul>
 *
 * <p>本表只增不改；过期历史由定时任务清理（技术项 T13）。
 */
@Data
public class SearchLog {

    private Long id;
    /** 搜索词（已去首尾空格） */
    private String keyword;
    /** 搜索人；游客为 null */
    private Long userId;
    /** 来源 IP（游客去重用） */
    private String ip;
    private LocalDateTime createTime;
}
