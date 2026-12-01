-- AJ 打印模板（HiPrint）：建表 + 菜单与按钮权限。可重复执行：已存在的表、菜单行跳过
SET NAMES utf8mb4;

-- 1. 打印模板表
CREATE TABLE IF NOT EXISTS `report_aj_print`
(
    `id`          bigint       NOT NULL AUTO_INCREMENT COMMENT '编号',
    `code`        varchar(50)  NOT NULL COMMENT '模板编码',
    `name`        varchar(100) NOT NULL COMMENT '模板名称',
    `content`     mediumtext   NOT NULL COMMENT '模板内容 JSON（只含纸张 paper、版式 template）',
    `version`     int          NOT NULL DEFAULT 0 COMMENT '版本号，乐观锁',
    `remark`      varchar(255)          DEFAULT '' COMMENT '备注',
    `creator`     varchar(64)           DEFAULT '' COMMENT '创建者',
    `create_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater`     varchar(64)           DEFAULT '' COMMENT '更新者',
    `update_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`     bit(1)       NOT NULL DEFAULT b'0' COMMENT '是否删除',
    `tenant_id`   bigint       NOT NULL DEFAULT 0 COMMENT '租户编号',
    PRIMARY KEY (`id`) USING BTREE,
    KEY `idx_tenant_code` (`tenant_id`, `code`) USING BTREE
) ENGINE = InnoDB
  CHARACTER SET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = 'AJ 打印模板表';

-- 2. 菜单：报表管理 → AJ 报表 → 打印模板；按钮权限 report:aj:print:query、design。设计器、预览是前端隐藏路由，不建菜单行。
--    父菜单按 AJ「报表管理」菜单所在的分组查找，各环境的菜单编号不同也能定位；找不到时不插入
SET @aj_menu_id = (SELECT `parent_id` FROM `system_menu` WHERE `component` = 'report/ajreport/report/index' AND `deleted` = b'0' ORDER BY `id` LIMIT 1);

INSERT INTO `system_menu` (`name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT '打印模板', '', 2, 80, @aj_menu_id, 'print', 'ep:printer', 'report/ajreport/print/index', 'ReportAjPrint', 0, b'1', b'1', b'1', '1', '2026-12-01 18:00:00', '1', '2026-12-01 18:00:00', b'0'
FROM DUAL
WHERE @aj_menu_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `system_menu` WHERE `component` = 'report/ajreport/print/index' AND `deleted` = b'0');

SET @print_menu_id = (SELECT `id` FROM `system_menu` WHERE `component` = 'report/ajreport/print/index' AND `deleted` = b'0' ORDER BY `id` LIMIT 1);

INSERT INTO `system_menu` (`name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT t.`name`, t.`permission`, 3, t.`sort`, @print_menu_id, '', '', '', NULL, 0, b'1', b'1', b'1', '1', '2026-12-01 18:00:00', '1', '2026-12-01 18:00:00', b'0'
FROM (SELECT 'AJ 打印模板查询' AS `name`, 'report:aj:print:query' AS `permission`, 1 AS `sort`
      UNION ALL SELECT 'AJ 打印模板设计', 'report:aj:print:design', 2) t
WHERE @print_menu_id IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM `system_menu` m WHERE m.`permission` = t.`permission` AND m.`deleted` = b'0');
