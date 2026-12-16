-- AI1 Agent 远端 A2A：Agent 类型、远端 A2A 的连接配置；远端 A2A 的 Agent 没有本地模型，默认供应商、默认模型改为可空
ALTER TABLE `ai1_agent`
    MODIFY COLUMN `provider_id` bigint NULL DEFAULT NULL COMMENT '默认供应商编号；远端 A2A 的 Agent 可为空',
    MODIFY COLUMN `model_id` bigint NULL DEFAULT NULL COMMENT '默认模型编号；远端 A2A 的 Agent 可为空',
    ADD COLUMN `agent_mode` tinyint NOT NULL DEFAULT 1 COMMENT 'Agent 类型：1 本地 ReAct、2 远端 A2A' AFTER `compaction_config`,
    ADD COLUMN `a2a_config` text NULL COMMENT '远端 A2A 的连接配置（JSON），Agent 类型为远端 A2A 时使用' AFTER `agent_mode`;

-- 字典类型、字典数据：编号自增；已存在时跳过
INSERT INTO `system_dict_type` (`name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`)
SELECT t.* FROM (
    SELECT 'AI Agent 类型' AS `name`, 'ai1_agent_mode' AS `type`, 0 AS `status`, '' AS `remark`, '1' AS `creator`, '2026-12-13 12:00:00' AS `create_time`, '1' AS `updater`, '2026-12-13 12:00:00' AS `update_time`, b'0' AS `deleted`, '1970-01-01 00:00:00' AS `deleted_time`
    UNION ALL SELECT 'AI A2A 连接方式', 'ai1_a2a_type', 0, '', '1', '2026-12-13 12:00:00', '1', '2026-12-13 12:00:00', b'0', '1970-01-01 00:00:00'
) t
WHERE NOT EXISTS (SELECT 1 FROM `system_dict_type` WHERE `type` = t.`type` AND `deleted` = b'0');

INSERT INTO `system_dict_data` (`sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT d.* FROM (
    SELECT 1 AS `sort`, '本地 ReAct' AS `label`, '1' AS `value`, 'ai1_agent_mode' AS `dict_type`, 0 AS `status`, 'primary' AS `color_type`, '' AS `css_class`, '使用本地的模型、系统指令与挂载的资源' AS `remark`, '1' AS `creator`, '2026-12-13 12:00:00' AS `create_time`, '1' AS `updater`, '2026-12-13 12:00:00' AS `update_time`, b'0' AS `deleted`
    UNION ALL SELECT 2, '远端 A2A', '2', 'ai1_agent_mode', 0, 'success', '', '把提问转发给远端的 A2A 智能体', '1', '2026-12-13 12:00:00', '1', '2026-12-13 12:00:00', b'0'
    UNION ALL SELECT 1, 'Well-Known 地址', '1', 'ai1_a2a_type', 0, 'primary', '', '按服务地址 + Agent Card 路径读取 Agent Card', '1', '2026-12-13 12:00:00', '1', '2026-12-13 12:00:00', b'0'
    UNION ALL SELECT 2, 'Nacos 注册中心', '2', 'ai1_a2a_type', 0, 'success', '', '按 Agent 名称从 Nacos 的 A2A 注册中心读取 Agent Card', '1', '2026-12-13 12:00:00', '1', '2026-12-13 12:00:00', b'0'
) d
WHERE NOT EXISTS (SELECT 1 FROM `system_dict_data` WHERE `dict_type` = d.`dict_type` AND `value` = d.`value` AND `deleted` = b'0');
