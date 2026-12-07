-- AI1 子 Agent：Agent 配置可委派的子 Agent；call_agent 创建只读子会话，按父链三字段关联 TODO @AI：执行后，可以删除掉了；
ALTER TABLE `ai1_agent`
    ADD COLUMN `sub_agent_enabled` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否启用子 Agent' AFTER `memory_enabled`,
    ADD COLUMN `sub_agent_ids` varchar(1024) NULL DEFAULT NULL COMMENT '子 Agent 编号集合' AFTER `sub_agent_enabled`;

ALTER TABLE `ai1_session`
    ADD COLUMN `parent_session_id` bigint NULL DEFAULT NULL COMMENT '父会话编号' AFTER `pinned_time`,
    ADD COLUMN `parent_message_id` bigint NULL DEFAULT NULL COMMENT '父消息编号' AFTER `parent_session_id`,
    ADD COLUMN `parent_tool_call_id` varchar(128) NULL DEFAULT NULL COMMENT '父工具调用编号' AFTER `parent_message_id`,
    ADD COLUMN `notice_status` tinyint NULL DEFAULT NULL COMMENT '后台通知状态' AFTER `parent_tool_call_id`,
    ADD INDEX `idx_parent_session_id` (`parent_session_id`);

-- 字典数据：编号自增；同一字典类型下已有未删除的 notice 时跳过，重复执行不报主键或唯一键冲突
INSERT INTO `system_dict_data` (`sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT 5, '子 Agent 通知', 'notice', 'ai1_session_message_part_type', 0, '', '', '后台子 Agent 结束后，父会话读到的结果', '1', '2026-11-30 21:00:00', '1', '2026-11-30 21:00:00', b'0'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `system_dict_data` WHERE `dict_type` = 'ai1_session_message_part_type' AND `value` = 'notice' AND `deleted` = b'0');
