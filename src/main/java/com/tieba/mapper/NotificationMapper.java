package com.tieba.mapper;

import com.tieba.dto.vo.NotificationVO;
import com.tieba.entity.Notification;
import org.apache.ibatis.annotations.*;

import java.util.List;

/**
 * 通知表 Mapper（docs/01 第 4.11 节）。
 *
 * <p><b>核心机制：先落库、再推送。</b>推送（WebSocket）只发生在事务提交之后，
 * 落库失败则整个事务回滚、不会推送；推送失败消息也已在库中，用户重连后拉未读即可补全。
 *
 * <p>本表不做删除，只做已读标记，因此没有 is_deleted 条件。
 */
@Mapper
public interface NotificationMapper {

    @Insert("INSERT INTO tb_notification (user_id, sender_id, type, title, content, target_type, target_id, is_read) "
            + "VALUES (#{userId}, #{senderId}, #{type}, #{title}, #{content}, #{targetType}, #{targetId}, 0)")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(Notification notification);

    @Select("SELECT n.id, n.type, n.title, n.content, n.sender_id, n.target_type, n.target_id, "
            + "       n.is_read, n.create_time, u.nickname AS senderName "
            + "FROM tb_notification n "
            + "LEFT JOIN tb_user u ON u.id = n.sender_id "
            + "WHERE n.user_id = #{userId} "
            + "ORDER BY n.create_time DESC, n.id DESC LIMIT #{offset}, #{size}")
    List<NotificationVO> selectPage(@Param("userId") Long userId,
                                    @Param("offset") int offset,
                                    @Param("size") int size);

    @Select("SELECT COUNT(*) FROM tb_notification WHERE user_id = #{userId}")
    long countPage(@Param("userId") Long userId);

    /** 未读数（UC37）：走 idx_user_read_time 索引 */
    @Select("SELECT COUNT(*) FROM tb_notification WHERE user_id = #{userId} AND is_read = 0")
    int countUnread(@Param("userId") Long userId);

    @Select("SELECT * FROM tb_notification WHERE id = #{id}")
    Notification selectById(@Param("id") Long id);

    /** 标记单条已读（UC38）：限定 user_id 防止越权操作他人通知 */
    @Update("UPDATE tb_notification SET is_read = 1 WHERE id = #{id} AND user_id = #{userId}")
    int markRead(@Param("id") Long id, @Param("userId") Long userId);

    /** 全部标记已读（UC39） */
    @Update("UPDATE tb_notification SET is_read = 1 WHERE user_id = #{userId} AND is_read = 0")
    int markAllRead(@Param("userId") Long userId);
}
