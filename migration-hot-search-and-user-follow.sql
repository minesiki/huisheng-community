-- =============================================================================
--  增量迁移：热搜改为真实搜索计数 + 新增人物关注
--  （不重跑 01-schema.sql，避免 DROP DATABASE 清掉已有账号与数据）
--  用法：mysql -u root -p --default-character-set=utf8mb4 < 本文件
-- =============================================================================

USE tieba;

-- 1) 热度表已失去意义：热搜改为统计真实搜索次数
DROP TABLE IF EXISTS tb_hot_search;

-- 2) 人物关注表（UC84–UC86）
CREATE TABLE IF NOT EXISTS tb_user_follow (
  id             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT            COMMENT '主键',
  user_id        BIGINT UNSIGNED NOT NULL                           COMMENT '关注者（取自 Token，不接受客户端传）',
  target_user_id BIGINT UNSIGNED NOT NULL                           COMMENT '被关注者',
  create_time    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '关注时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_user_target (user_id, target_user_id),
  KEY idx_target (target_user_id),
  KEY idx_user_time (user_id, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户关注表';

-- 3) 搜索记录表（UC83 热搜榜的数据来源）
CREATE TABLE IF NOT EXISTS tb_search_log (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT               COMMENT '主键',
  keyword     VARCHAR(100)    NOT NULL                              COMMENT '搜索词（已去首尾空格）',
  user_id     BIGINT UNSIGNED NULL                                  COMMENT '登录用户ID；匿名为 NULL',
  ip          VARCHAR(64)     NULL                                  COMMENT '来源 IP，用于匿名用户去重',
  create_time DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP    COMMENT '搜索时间',
  PRIMARY KEY (id),
  KEY idx_keyword_time (keyword, create_time),
  KEY idx_time (create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='搜索记录表';

-- 4) 热搜演示种子：灌的是"搜索记录"，榜单由真实聚合算出
INSERT INTO tb_search_log (keyword, user_id, ip, create_time)
SELECT k.keyword, NULL, '127.0.0.1', NOW() - INTERVAL (k.base - n.n + 1) * 17 MINUTE
FROM (
            SELECT '算法'   AS keyword, 26 AS base
  UNION ALL SELECT 'Java',   22
  UNION ALL SELECT '考研',   18
  UNION ALL SELECT '面试',   15
  UNION ALL SELECT '游戏',   12
  UNION ALL SELECT '美食',    9
  UNION ALL SELECT '摄影',    7
  UNION ALL SELECT '校园',    5
  UNION ALL SELECT '开源',    4
  UNION ALL SELECT '数据库',  3
) k
JOIN (
            SELECT 1  AS n UNION ALL SELECT 2  UNION ALL SELECT 3  UNION ALL SELECT 4
  UNION ALL SELECT 5  UNION ALL SELECT 6  UNION ALL SELECT 7  UNION ALL SELECT 8
  UNION ALL SELECT 9  UNION ALL SELECT 10 UNION ALL SELECT 11 UNION ALL SELECT 12
  UNION ALL SELECT 13 UNION ALL SELECT 14 UNION ALL SELECT 15 UNION ALL SELECT 16
  UNION ALL SELECT 17 UNION ALL SELECT 18 UNION ALL SELECT 19 UNION ALL SELECT 20
  UNION ALL SELECT 21 UNION ALL SELECT 22 UNION ALL SELECT 23 UNION ALL SELECT 24
  UNION ALL SELECT 25 UNION ALL SELECT 26
) n ON n.n <= k.base;

-- 5) 核对
SELECT TABLE_NAME FROM information_schema.TABLES
WHERE TABLE_SCHEMA='tieba' AND TABLE_NAME IN ('tb_hot_search','tb_user_follow','tb_search_log');
SELECT keyword, COUNT(*) AS searchCount FROM tb_search_log
GROUP BY keyword ORDER BY searchCount DESC LIMIT 5;
