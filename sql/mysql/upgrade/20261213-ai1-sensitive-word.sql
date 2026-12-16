-- AI1 内容安全：新增敏感词配置表 ai1_sensitive_word_config；Agent 选用敏感词配置
CREATE TABLE IF NOT EXISTS `ai1_sensitive_word_config` (
    `id` bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
    `category` tinyint NOT NULL COMMENT '分类：字典 ai1_sensitive_word_category',
    `name` varchar(100) NOT NULL COMMENT '配置名称',
    `description` varchar(512) NULL DEFAULT NULL COMMENT '描述',
    `words` mediumtext NOT NULL COMMENT '敏感词，JSON 数组',
    `action` tinyint NOT NULL DEFAULT 1 COMMENT '命中动作：1 阻断、2 替换、3 仅告警',
    `replacement` varchar(64) NULL DEFAULT NULL COMMENT '替换文本：命中动作为替换时必填',
    `status` tinyint NOT NULL DEFAULT 0 COMMENT '状态',
    `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
    `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
    `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
    `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
    PRIMARY KEY (`id`) USING BTREE
) ENGINE = InnoDB COMMENT = 'AI 敏感词配置表';

ALTER TABLE `ai1_agent`
    ADD COLUMN `sensitive_filter_enabled` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否开启敏感词过滤' AFTER `sandbox_config_id`,
    ADD COLUMN `sensitive_word_config_id` bigint NULL DEFAULT NULL COMMENT '敏感词配置编号' AFTER `sensitive_filter_enabled`;

-- 菜单：编号固定；已存在时跳过，重复执行不报主键冲突
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT m.* FROM (
    SELECT 25620 AS `id`, '内容安全' AS `name`, '' AS `permission`, 2 AS `type`, 27 AS `sort`, 793 AS `parent_id`, 'safety' AS `path`, 'ep:lock' AS `icon`, 'ai1/safety/index' AS `component`, 'AiSafety' AS `component_name`, 0 AS `status`, b'1' AS `visible`, b'1' AS `keep_alive`, b'1' AS `always_show`, '1' AS `creator`, '2026-12-13 10:00:00' AS `create_time`, '1' AS `updater`, '2026-12-13 10:00:00' AS `update_time`, b'0' AS `deleted`
    UNION ALL SELECT 25621, '敏感词配置查询', 'ai1:sensitive-word-config:query', 3, 1, 25620, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '2026-12-13 10:00:00', '1', '2026-12-13 10:00:00', b'0'
    UNION ALL SELECT 25622, '敏感词配置创建', 'ai1:sensitive-word-config:create', 3, 2, 25620, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '2026-12-13 10:00:00', '1', '2026-12-13 10:00:00', b'0'
    UNION ALL SELECT 25623, '敏感词配置更新', 'ai1:sensitive-word-config:update', 3, 3, 25620, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '2026-12-13 10:00:00', '1', '2026-12-13 10:00:00', b'0'
    UNION ALL SELECT 25624, '敏感词配置删除', 'ai1:sensitive-word-config:delete', 3, 4, 25620, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '2026-12-13 10:00:00', '1', '2026-12-13 10:00:00', b'0'
) m
WHERE NOT EXISTS (SELECT 1 FROM `system_menu` WHERE `id` = m.`id`);

-- 字典类型、字典数据：编号自增；已存在时跳过
INSERT INTO `system_dict_type` (`name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`)
SELECT t.* FROM (
    SELECT 'AI 敏感词命中动作' AS `name`, 'ai1_sensitive_word_action' AS `type`, 0 AS `status`, '' AS `remark`, '1' AS `creator`, '2026-12-13 10:00:00' AS `create_time`, '1' AS `updater`, '2026-12-13 10:00:00' AS `update_time`, b'0' AS `deleted`, '1970-01-01 00:00:00' AS `deleted_time`
    UNION ALL SELECT 'AI 敏感词配置分类', 'ai1_sensitive_word_category', 0, '', '1', '2026-12-13 10:00:00', '1', '2026-12-13 10:00:00', b'0', '1970-01-01 00:00:00'
) t
WHERE NOT EXISTS (SELECT 1 FROM `system_dict_type` WHERE `type` = t.`type` AND `deleted` = b'0');

INSERT INTO `system_dict_data` (`sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT d.* FROM (
    SELECT 1 AS `sort`, '阻断' AS `label`, '1' AS `value`, 'ai1_sensitive_word_action' AS `dict_type`, 0 AS `status`, 'danger' AS `color_type`, '' AS `css_class`, '用户输入命中时拒绝发送，并要求模型拒答相关话题' AS `remark`, '1' AS `creator`, '2026-12-13 10:00:00' AS `create_time`, '1' AS `updater`, '2026-12-13 10:00:00' AS `update_time`, b'0' AS `deleted`
    UNION ALL SELECT 2, '替换', '2', 'ai1_sensitive_word_action', 0, 'warning', '', '用户输入里命中的词替换后再发送，并要求模型回复时用替换文本代替', '1', '2026-12-13 10:00:00', '1', '2026-12-13 10:00:00', b'0'
    UNION ALL SELECT 3, '仅告警', '3', 'ai1_sensitive_word_action', 0, 'info', '', '只记录日志，照常发送', '1', '2026-12-13 10:00:00', '1', '2026-12-13 10:00:00', b'0'
    UNION ALL SELECT 1, '涉政合规', '1', 'ai1_sensitive_word_category', 0, 'danger', '', '', '1', '2026-12-13 10:00:00', '1', '2026-12-13 10:00:00', b'0'
    UNION ALL SELECT 2, '违法违规', '2', 'ai1_sensitive_word_category', 0, 'danger', '', '', '1', '2026-12-13 10:00:00', '1', '2026-12-13 10:00:00', b'0'
    UNION ALL SELECT 3, '色情低俗', '3', 'ai1_sensitive_word_category', 0, 'warning', '', '', '1', '2026-12-13 10:00:00', '1', '2026-12-13 10:00:00', b'0'
    UNION ALL SELECT 4, '辱骂攻击', '4', 'ai1_sensitive_word_category', 0, 'warning', '', '', '1', '2026-12-13 10:00:00', '1', '2026-12-13 10:00:00', b'0'
    UNION ALL SELECT 5, '商业机密', '5', 'ai1_sensitive_word_category', 0, 'primary', '', '', '1', '2026-12-13 10:00:00', '1', '2026-12-13 10:00:00', b'0'
    UNION ALL SELECT 6, '竞品词', '6', 'ai1_sensitive_word_category', 0, 'info', '', '', '1', '2026-12-13 10:00:00', '1', '2026-12-13 10:00:00', b'0'
    UNION ALL SELECT 7, '其他', '7', 'ai1_sensitive_word_category', 0, '', '', '', '1', '2026-12-13 10:00:00', '1', '2026-12-13 10:00:00', b'0'
) d
WHERE NOT EXISTS (SELECT 1 FROM `system_dict_data` WHERE `dict_type` = d.`dict_type` AND `value` = d.`value` AND `deleted` = b'0');

-- ========== 存量库迁移（不随本脚本自动执行） ==========
-- 适用：旧版本脚本已经执行过，ai1_sensitive_word_config.category 仍是 varchar 自由文本。
-- 这种库不要整份重跑本脚本（CREATE TABLE IF NOT EXISTS 会跳过建表，ALTER TABLE ai1_agent 会因列已存在而报错），
-- 只执行上面的「字典类型、字典数据」两段，再先备份 ai1_sensitive_word_config，按下面的步骤手工执行：
--
-- 1. 预览：分类文本与字典标签对得上的取字典值，对不上的（d.value 为 NULL）迁移后归为 7「其他」
-- SELECT c.`id`, c.`name`, c.`category`, d.`value`
-- FROM `ai1_sensitive_word_config` c
-- LEFT JOIN `system_dict_data` d ON d.`dict_type` = 'ai1_sensitive_word_category' AND d.`label` = TRIM(c.`category`) AND d.`deleted` = b'0';
--
-- 2. 新增数字列并回填，旧列先保留，可随时核对或回退
-- ALTER TABLE `ai1_sensitive_word_config` ADD COLUMN `category_new` tinyint NOT NULL DEFAULT 7 COMMENT '分类：字典 ai1_sensitive_word_category' AFTER `id`;
-- UPDATE `ai1_sensitive_word_config` c
-- JOIN `system_dict_data` d ON d.`dict_type` = 'ai1_sensitive_word_category' AND d.`label` = TRIM(c.`category`) AND d.`deleted` = b'0'
-- SET c.`category_new` = CAST(d.`value` AS UNSIGNED);
--
-- 3. 核对 category_new 无误、并且新版后端已准备上线后，删除旧列并改名（这一步才会丢弃原分类文本）
-- ALTER TABLE `ai1_sensitive_word_config` DROP COLUMN `category`,
--     CHANGE COLUMN `category_new` `category` tinyint NOT NULL COMMENT '分类：字典 ai1_sensitive_word_category';
--
-- 4. 替换文本去掉默认值；命中动作为替换（2）的行保留原值，其它动作不使用替换文本，可选清空
-- ALTER TABLE `ai1_sensitive_word_config` MODIFY COLUMN `replacement` varchar(64) NULL DEFAULT NULL COMMENT '替换文本：命中动作为替换时必填';
-- UPDATE `ai1_sensitive_word_config` SET `replacement` = NULL WHERE `action` <> 2;
