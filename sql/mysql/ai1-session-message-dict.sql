-- ----------------------------
-- AI 会话消息字典：ai1_session_message_status、ai1_session_message_part_type、ai1_session_message_role
--
-- 可重复执行：只插入缺失的字典类型、字典数据，已存在（未删除）的行不修改，包括已停用或改过名称、颜色的自定义数据；
-- 字典表没有数据库唯一索引，唯一性由后台按未删除的行校验（类型按 type，数据按 dict_type + value），这里按同样口径判断是否缺失，
-- 已逻辑删除的行不算存在。主键由自增生成，不指定固定 ID。
-- 派生表的字面量显式指定与字典表一致的 utf8mb4_unicode_ci，避免连接默认排序规则不同时报 Illegal mix of collations
-- ----------------------------
BEGIN;

-- 1. 字典类型：deleted_time 为 NULL，与已删除行（deleted_time 为删除时间）不冲突
INSERT INTO `system_dict_type` (`name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`)
SELECT 'AI 会话消息状态', 'ai1_session_message_status', 0, '对齐后端 AiSessionMessageStatusEnum', '1', NOW(), '1', NOW(), b'0', NULL
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `system_dict_type` WHERE `type` = 'ai1_session_message_status' AND `deleted` = b'0');

INSERT INTO `system_dict_type` (`name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`)
SELECT 'AI 会话消息片段类型', 'ai1_session_message_part_type', 0, '对齐后端 AiSessionMessagePartTypeEnum', '1', NOW(), '1', NOW(), b'0', NULL
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `system_dict_type` WHERE `type` = 'ai1_session_message_part_type' AND `deleted` = b'0');

INSERT INTO `system_dict_type` (`name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`)
SELECT 'AI 会话消息角色', 'ai1_session_message_role', 0, '对齐后端 AiSessionMessageRoleEnum', '1', NOW(), '1', NOW(), b'0', NULL
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `system_dict_type` WHERE `type` = 'ai1_session_message_role' AND `deleted` = b'0');

-- 2.1 字典数据：AI 会话消息状态
INSERT INTO `system_dict_data` (`sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT t.`sort`, t.`label`, t.`value`, 'ai1_session_message_status', 0, t.`color_type`, '', t.`remark`, '1', NOW(), '1', NOW(), b'0'
FROM (
    SELECT 1 AS `sort`, '生成中' AS `label`, '0' AS `value`, 'primary' AS `color_type`, '助手消息占位，可按消息编号续传' AS `remark`
    UNION ALL SELECT 2, '完成', '1', 'success', ''
    UNION ALL SELECT 3, '失败', '2', 'danger', '模型报错、节点中断、任务丢失'
    UNION ALL SELECT 4, '已停止', '3', 'info', '用户主动停止，保留已生成的内容'
) t
WHERE NOT EXISTS (SELECT 1 FROM `system_dict_data` d
                  WHERE d.`dict_type` = 'ai1_session_message_status' AND d.`value` = t.`value` COLLATE utf8mb4_unicode_ci
                    AND d.`deleted` = b'0');

-- 2.2 字典数据：AI 会话消息片段类型
INSERT INTO `system_dict_data` (`sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT t.`sort`, t.`label`, t.`value`, 'ai1_session_message_part_type', 0, '', '', '', '1', NOW(), '1', NOW(), b'0'
FROM (
    SELECT 1 AS `sort`, '正文' AS `label`, 'text' AS `value`
    UNION ALL SELECT 2, '思考', 'reasoning'
    UNION ALL SELECT 3, '工具调用', 'tool'
) t
WHERE NOT EXISTS (SELECT 1 FROM `system_dict_data` d
                  WHERE d.`dict_type` = 'ai1_session_message_part_type' AND d.`value` = t.`value` COLLATE utf8mb4_unicode_ci
                    AND d.`deleted` = b'0');

-- 2.3 字典数据：AI 会话消息角色
INSERT INTO `system_dict_data` (`sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT t.`sort`, t.`label`, t.`value`, 'ai1_session_message_role', 0, t.`color_type`, '', '', '1', NOW(), '1', NOW(), b'0'
FROM (
    SELECT 1 AS `sort`, '用户' AS `label`, 'user' AS `value`, 'info' AS `color_type`
    UNION ALL SELECT 2, '助手', 'assistant', 'primary'
) t
WHERE NOT EXISTS (SELECT 1 FROM `system_dict_data` d
                  WHERE d.`dict_type` = 'ai1_session_message_role' AND d.`value` = t.`value` COLLATE utf8mb4_unicode_ci
                    AND d.`deleted` = b'0');

COMMIT;
