-- AI1 沙箱：管理员登记沙箱配置（首版只接入 Docker），Agent 绑定配置；实例记录容器与最后活跃时间，会话关联实例
-- 实例分配由会话决定：配置关闭复用时一会话一实例；开启复用时同一用户、同一 Agent、同一配置的会话复用实例，各用实例目录下的会话子目录。
-- 实例表不存 Agent、用户、会话，也没有唯一约束：复用是业务查找，不承诺并发首次使用只创建一个实例
-- 说明：ai1 模块的建表脚本不在 ruoyi-vue-pro.sql 中（可选模块全新安装的建表脚本在仓库外维护）；本文件用于已有库升级，
-- 菜单、字典、定时任务同时写入了 ruoyi-vue-pro.sql。可重复执行：已存在的表、行跳过；ALTER 语句不可重复执行，执行前请确认列不存在

-- 1. 沙箱配置表
CREATE TABLE IF NOT EXISTS `ai1_sandbox_config` (
    `id`                   bigint        NOT NULL AUTO_INCREMENT COMMENT '编号',
    `name`                 varchar(64)   NOT NULL COMMENT '配置名称',
    `backend_type`         tinyint       NOT NULL COMMENT '执行后端：1 Runner、2 Docker',
    `image`                varchar(255)  NULL     DEFAULT NULL COMMENT '容器镜像',
    `backend_config`       json          NULL     COMMENT '后端参数：CPU、内存、进程数上限、是否允许外网',
    `workspace_root`       varchar(512)  NULL     DEFAULT NULL COMMENT '会话工作区的根目录',
    `idle_timeout_seconds` int           NULL     DEFAULT NULL COMMENT '闲置回收时间，单位：秒',
    `reuse_enabled`        bit(1)        NOT NULL DEFAULT b'0' COMMENT '是否复用容器：同一用户、同一 Agent 的会话共用实例',
    `user_ids`             json          NULL     COMMENT '允许使用的用户编号',
    `status`               tinyint       NOT NULL DEFAULT 1 COMMENT '状态：0 开启、1 关闭',
    `creator`              varchar(64)   NULL     DEFAULT '' COMMENT '创建者',
    `create_time`          datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater`              varchar(64)   NULL     DEFAULT '' COMMENT '更新者',
    `update_time`          datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`              bit(1)        NOT NULL DEFAULT b'0' COMMENT '是否删除',
    `tenant_id`            bigint        NOT NULL DEFAULT 0 COMMENT '租户编号',
    PRIMARY KEY (`id`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'AI 沙箱配置表';

-- 2. 沙箱实例表：一行是一个容器槽位；回收只清空容器编号、标为已回收，行保留，之后在同一行恢复。
--    workspace_path 为「根/租户/实例」时是独立实例，为「根/租户/shared/实例」时是共享实例
CREATE TABLE IF NOT EXISTS `ai1_sandbox_instance` (
    `id`                bigint        NOT NULL AUTO_INCREMENT COMMENT '编号',
    `sandbox_config_id` bigint        NOT NULL COMMENT '沙箱配置编号',
    `workspace_path`    varchar(1024) NULL     DEFAULT NULL COMMENT '挂载到 /workspace 的宿主目录快照',
    `container_id`      varchar(128)  NULL     DEFAULT NULL COMMENT '容器编号',
    `status`            tinyint       NOT NULL COMMENT '状态：1 初始化、2 使用中、3 已回收',
    `last_active_time`  datetime      NOT NULL COMMENT '最后活跃时间',
    `creator`           varchar(64)   NULL     DEFAULT '' COMMENT '创建者',
    `create_time`       datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater`           varchar(64)   NULL     DEFAULT '' COMMENT '更新者',
    `update_time`       datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`           bit(1)        NOT NULL DEFAULT b'0' COMMENT '是否删除',
    `tenant_id`         bigint        NOT NULL DEFAULT 0 COMMENT '租户编号',
    PRIMARY KEY (`id`) USING BTREE,
    INDEX `idx_status_idle` (`status`, `last_active_time`) USING BTREE,
    INDEX `idx_config_status` (`sandbox_config_id`, `status`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'AI 沙箱实例表';

-- 3. Agent 绑定沙箱配置；会话记录沙箱配置与实例
ALTER TABLE `ai1_agent`
    ADD COLUMN `sandbox_config_id` bigint NULL DEFAULT NULL COMMENT '沙箱配置编号' AFTER `sub_agent_ids`;

ALTER TABLE `ai1_session`
    ADD COLUMN `sandbox_config_id` bigint NULL DEFAULT NULL COMMENT '沙箱配置编号' AFTER `notice_status`,
    ADD COLUMN `sandbox_instance_id` bigint NULL DEFAULT NULL COMMENT '沙箱实例编号' AFTER `sandbox_config_id`,
    ADD INDEX `idx_sandbox_instance` (`sandbox_instance_id`),
    ADD INDEX `idx_user_agent_sandbox` (`user_id`, `agent_id`, `sandbox_config_id`);

-- 4. 菜单：Agent 控制台 → 沙箱配置；按钮权限 ai1:sandbox:query/create/update/delete
INSERT INTO `system_menu` (`name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT '沙箱配置', '', 2, 55, 793, 'sandbox', 'ep:box', 'ai1/sandbox/index', 'AiSandbox', 0, b'1', b'1', b'1', '1', '2026-12-01 10:00:00', '1', '2026-12-01 10:00:00', b'0'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `system_menu` WHERE `component` = 'ai1/sandbox/index' AND `deleted` = b'0');

SET @sandbox_menu_id = (SELECT `id` FROM `system_menu` WHERE `component` = 'ai1/sandbox/index' AND `deleted` = b'0' ORDER BY `id` LIMIT 1);

INSERT INTO `system_menu` (`name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT t.`name`, t.`permission`, 3, t.`sort`, @sandbox_menu_id, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '2026-12-01 10:00:00', '1', '2026-12-01 10:00:00', b'0'
FROM (SELECT '沙箱配置查询' AS `name`, 'ai1:sandbox:query' AS `permission`, 1 AS `sort`
      UNION ALL SELECT '沙箱配置创建', 'ai1:sandbox:create', 2
      UNION ALL SELECT '沙箱配置更新', 'ai1:sandbox:update', 3
      UNION ALL SELECT '沙箱配置删除', 'ai1:sandbox:delete', 4) t
WHERE @sandbox_menu_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `system_menu` m WHERE m.`permission` = t.`permission` AND m.`deleted` = b'0');

-- 5. 字典：执行后端、实例状态
INSERT INTO `system_dict_type` (`name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`)
SELECT t.`name`, t.`type`, 0, t.`remark`, '1', '2026-12-01 10:00:00', '1', '2026-12-01 10:00:00', b'0', NULL
FROM (SELECT 'AI 沙箱执行后端' AS `name`, 'ai1_sandbox_backend_type' AS `type`, '对齐后端 AiSandboxBackendTypeEnum；首版只接入 Docker' AS `remark`
      UNION ALL SELECT 'AI 沙箱实例状态', 'ai1_sandbox_instance_status', '对齐后端 AiSandboxInstanceStatusEnum') t
WHERE NOT EXISTS (SELECT 1 FROM `system_dict_type` d WHERE d.`type` = t.`type` AND d.`deleted` = b'0');

INSERT INTO `system_dict_data` (`sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT t.`sort`, t.`label`, t.`value`, t.`dict_type`, 0, t.`color_type`, '', t.`remark`, '1', '2026-12-01 10:00:00', '1', '2026-12-01 10:00:00', b'0'
FROM (SELECT 1 AS `sort`, 'Runner' AS `label`, '1' AS `value`, 'ai1_sandbox_backend_type' AS `dict_type`, 'info' AS `color_type`, '在宿主上直接执行；需由部署显式启用' AS `remark`
      UNION ALL SELECT 2, 'Docker', '2', 'ai1_sandbox_backend_type', 'primary', 'Linux 容器'
      UNION ALL SELECT 1, '初始化', '1', 'ai1_sandbox_instance_status', 'warning', '首次启动，或在原实例上重建'
      UNION ALL SELECT 2, '使用中', '2', 'ai1_sandbox_instance_status', 'success', '已有容器，含执行结束后等待复用'
      UNION ALL SELECT 3, '已回收', '3', 'ai1_sandbox_instance_status', 'info', '容器已回收，会话与目录保留') t
WHERE NOT EXISTS (SELECT 1 FROM `system_dict_data` d WHERE d.`dict_type` = t.`dict_type` AND d.`value` = t.`value` AND d.`deleted` = b'0');

-- 6. 定时任务：沙箱回收（闲置容器、已删除会话的目录），每 5 分钟；默认暂停，需要在「定时任务」中开启
INSERT INTO `infra_job` (`name`, `status`, `handler_name`, `handler_param`, `cron_expression`, `retry_count`, `retry_interval`, `monitor_timeout`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT 'AI 沙箱回收 Job', 2, 'aiSandboxRecycleJob', NULL, '0 */5 * * * ?', 0, 0, 0, '1', '2026-12-01 10:00:00', '1', '2026-12-01 10:00:00', b'0'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `infra_job` WHERE `handler_name` = 'aiSandboxRecycleJob' AND `deleted` = b'0');
