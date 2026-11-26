package com.tieba.mapper;

import com.tieba.dto.vo.HotSearchVO;
import com.tieba.entity.SearchLog;
import org.apache.ibatis.annotations.*;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 搜索记录 Mapper（UC83 热搜榜）。
 *
 * <p>榜单查询把"按次数聚合"和"只保留有可见帖子匹配的词"合成一条 SQL，
 * 避免先查出 10 个词再逐个查有没有帖子（N+1 查询）。
 */
@Mapper
public interface SearchLogMapper {

    @Insert("INSERT INTO tb_search_log (keyword, user_id, ip) VALUES (#{keyword}, #{userId}, #{ip})")
    int insert(SearchLog searchLog);

    /** 去重（登录用户）：同一关键词 + 同一用户在窗口内是否已记过 */
    @Select("SELECT COUNT(*) FROM tb_search_log "
            + "WHERE keyword = #{keyword} AND user_id = #{userId} AND create_time >= #{since}")
    int countByUserSince(@Param("keyword") String keyword,
                         @Param("userId") Long userId,
                         @Param("since") LocalDateTime since);

    /** 去重（游客）：按 IP */
    @Select("SELECT COUNT(*) FROM tb_search_log "
            + "WHERE keyword = #{keyword} AND user_id IS NULL AND ip = #{ip} AND create_time >= #{since}")
    int countByIpSince(@Param("keyword") String keyword,
                       @Param("ip") String ip,
                       @Param("since") LocalDateTime since);

    /**
     * 热搜榜：近窗口内按搜索次数倒序取前 N。
     *
     * <p>两处刻意的写法：
     * <ul>
     *   <li>{@code requireVisiblePosts}（可配置）控制是否只保留"有可见帖子匹配"的关键词。
     *       契约（docs/EXTENSIONS.md）建议过滤掉无结果的词，避免用户点进去看到空页；
     *       但**本项目冷启动时库里 0 帖子**，开着会把整个榜单过滤空，
     *       所以默认关闭，需要时把 {@code tieba.hot-search.require-visible-posts} 设为 true</li>
     *   <li>{@code ORDER BY searchCount DESC, l.keyword ASC}：次数相同时按词排序，
     *       名次在有并发写入时也不会来回跳</li>
     * </ul>
     *
     * <p>★ 动态 SQL 必须包在 {@code <script>} 里，否则 {@code <if>} 会被当成普通 SQL 发给 MySQL
     * （这个坑本项目踩过，见 dist/README.md 第六节踩坑 4）。
     */
    @Select("<script>"
            + "SELECT l.keyword AS keyword, COUNT(*) AS searchCount "
            + "FROM tb_search_log l "
            + "WHERE l.create_time >= #{since} "
            + "<if test='requireVisiblePosts'>"
            + "  AND EXISTS (SELECT 1 FROM tb_post p "
            + "              WHERE p.is_deleted = 0 "
            + "                AND (p.title LIKE CONCAT('%', l.keyword, '%') "
            + "                  OR p.content LIKE CONCAT('%', l.keyword, '%'))) "
            + "</if>"
            + "GROUP BY l.keyword "
            + "ORDER BY searchCount DESC, l.keyword ASC "
            + "LIMIT #{limit}"
            + "</script>")
    List<HotSearchVO> selectHotKeywords(@Param("since") LocalDateTime since,
                                        @Param("limit") int limit,
                                        @Param("requireVisiblePosts") boolean requireVisiblePosts);

    /** 清理过期流水，避免这张只增表无限膨胀 */
    @Delete("DELETE FROM tb_search_log WHERE create_time < #{before}")
    int deleteBefore(@Param("before") LocalDateTime before);
}
