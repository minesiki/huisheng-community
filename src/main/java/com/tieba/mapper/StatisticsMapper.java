package com.tieba.mapper;

import com.tieba.dto.vo.DashboardVO;
import com.tieba.entity.Statistics;
import org.apache.ibatis.annotations.*;

import java.time.LocalDate;
import java.util.List;

/**
 * 每日统计表 Mapper（docs/01 第 4.16 节）。
 *
 * <p>由定时任务（技术项 T13）每天凌晨写入一行，数据看板（UC82）只查这张小表，
 * 避免每次打开看板都全表 COUNT。
 *
 * <p>写入用"先查后插/改"两步而不是 {@code ON DUPLICATE KEY UPDATE}，
 * 因为 MySQL 8.0.20 起 {@code VALUES()} 写法已被废弃，两步写法语义更明确也更好调试。
 */
@Mapper
public interface StatisticsMapper {

    @Select("SELECT * FROM tb_statistics WHERE stat_date = #{date}")
    Statistics selectByDate(@Param("date") LocalDate date);

    /** 取最新一行（UC82 的累计值来源） */
    @Select("SELECT * FROM tb_statistics ORDER BY stat_date DESC LIMIT 1")
    Statistics selectLatest();

    @Insert("INSERT INTO tb_statistics (stat_date, user_count, board_count, post_count, reply_count, "
            + "new_user_count, new_post_count, new_reply_count, active_user_count) "
            + "VALUES (#{statDate}, #{userCount}, #{boardCount}, #{postCount}, #{replyCount}, "
            + "#{newUserCount}, #{newPostCount}, #{newReplyCount}, #{activeUserCount})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(Statistics statistics);

    @Update("UPDATE tb_statistics SET user_count = #{userCount}, board_count = #{boardCount}, "
            + "post_count = #{postCount}, reply_count = #{replyCount}, new_user_count = #{newUserCount}, "
            + "new_post_count = #{newPostCount}, new_reply_count = #{newReplyCount}, "
            + "active_user_count = #{activeUserCount} WHERE stat_date = #{statDate}")
    int update(Statistics statistics);

    /** 最近 N 天趋势（UC82），字段名与 docs/03 第 3.9 节映射表一致 */
    @Select("SELECT DATE_FORMAT(stat_date, '%Y-%m-%d') AS date, new_user_count AS newUser, "
            + "       new_post_count AS newPost, new_reply_count AS newReply "
            + "FROM tb_statistics ORDER BY stat_date DESC LIMIT #{limit}")
    List<DashboardVO.TrendItem> selectTrend(@Param("limit") int limit);
}
