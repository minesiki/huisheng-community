package com.tieba.common.constant;

/**
 * 全局常量。
 *
 * <p><b>取值全部来自 docs/00-跨文档统一约定.md，本类只是 Java 侧的落地，不自行定义新值。</b>
 * 修改取值时只改 00 文档 + 本类，不要在其他地方硬编码字符串。
 */
public final class Constants {

    private Constants() {
    }

    /** 全局角色（tb_user.role）—— 见 00 文档第 1 节 */
    public static final class Role {
        public static final String USER = "user";
        public static final String ADMIN = "admin";

        private Role() {
        }
    }

    /** 吧内角色（tb_board_member.role）—— 见 00 文档第 1 节。注意与全局角色是两套独立枚举 */
    public static final class BoardRole {
        public static final String OWNER = "owner";
        public static final String MEMBER = "member";

        private BoardRole() {
        }
    }

    /** 账号状态（tb_user.status） */
    public static final class UserStatus {
        public static final int NORMAL = 1;
        public static final int BANNED = 0;

        private UserStatus() {
        }
    }

    /** 通知类型（tb_notification.type，WebSocket 推送同值）—— 见 00 文档第 2 节 */
    public static final class NotificationType {
        public static final int REPLY = 1;              // 被回复
        public static final int MENTION = 2;            // 被 @
        public static final int ESSENCE = 3;            // 加精
        public static final int TOP = 4;                // 置顶
        public static final int BOARD_NOTICE = 5;       // 吧公告
        public static final int REPORT_RESULT = 6;      // 举报处理结果
        public static final int BOARD_APPLY_RESULT = 7; // 建吧申请结果
        public static final int SYSTEM = 8;             // 系统通知

        private NotificationType() {
        }
    }

    /** 通知跳转目标类型（tb_notification.target_type） */
    public static final class TargetType {
        public static final int POST = 1;
        public static final int REPLY = 2;
        public static final int BOARD = 3;
        public static final int BOARD_APPLY = 4;

        private TargetType() {
        }
    }

    /** 建吧申请状态（tb_board_apply.status）—— 1 = 已通过 */
    public static final class BoardApplyStatus {
        public static final int PENDING = 0;
        public static final int APPROVED = 1;
        public static final int REJECTED = 2;

        private BoardApplyStatus() {
        }
    }

    /**
     * 举报状态（tb_report.status）—— <b>注意 1 = 举报成立，与建吧申请的 1 = 已通过语义相反</b>
     * （见 docs/01 第 4.4 节警告）。
     */
    public static final class ReportStatus {
        public static final int PENDING = 0;
        public static final int ACCEPTED = 1;
        public static final int REJECTED = 2;

        private ReportStatus() {
        }
    }

    /** 举报对象类型 */
    public static final class ReportTargetType {
        public static final int POST = 1;
        public static final int REPLY = 2;

        private ReportTargetType() {
        }
    }

    /** 点赞类型（tb_post_like.type / tb_reply_like.type） */
    public static final class LikeType {
        public static final int LIKE = 1;
        public static final int DISLIKE = 2;

        private LikeType() {
        }
    }

    /** 通用布尔值（本项目布尔语义统一用 0/1 数字，见 00 文档第 3 节） */
    public static final class Bool {
        public static final int FALSE = 0;
        public static final int TRUE = 1;

        private Bool() {
        }
    }
}
