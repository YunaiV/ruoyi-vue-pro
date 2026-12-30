-- ==============================================================================
-- yudao-module-lms V1.0 终审冻结版全量 DDL（21 张物理表 · 10 项 P0 全部闭环）
-- 规范基线：0 外键 / 0 CHECK / 0 生成列（100% 兼容 MySQL 5.7/8.0、PG、达梦、人大金仓）
-- 唯一性约定：所有表都不建业务唯一索引，由 Service 常规校验保证
-- 删除策略硬约定（严禁违背）：
--   1. 永不删除，只改状态 / 原行 UPDATE 复活（deleted 恒为 b'0'）：
--      lms_plan_user / lms_plan_attendance / lms_enrollment / lms_lesson_record /
--      lms_homework_record / lms_certificate（撤销置 revoked = 1，恢复置 revoked = 0） /
--      lms_credit_record（人工调整正负流水）
--   2. 常规逻辑删除：
--      lms_category / lms_course / lms_course_chapter / lms_course_lesson /
--      lms_lecturer / lms_plan / lms_plan_course / lms_plan_schedule / lms_course_qa /
--      lms_certificate_template / lms_favorite / lms_lesson_note / lms_plan_notice / lms_plan_discussion
-- ==============================================================================

-- ==================== 一、课程与讲师域（5 表） ====================

CREATE TABLE IF NOT EXISTS `lms_category` (
  `id`          bigint       NOT NULL AUTO_INCREMENT COMMENT '分类编号',
  `parent_id`   bigint       NOT NULL DEFAULT 0 COMMENT '父分类编号，0 表示根分类',
  `name`        varchar(64)  NOT NULL COMMENT '分类名称',
  `sort`        int          NOT NULL DEFAULT 0 COMMENT '显示顺序',
  `status`      tinyint      NOT NULL DEFAULT 0 COMMENT '状态：0 启用，1 停用',
  `creator`     varchar(64)  DEFAULT '' COMMENT '创建者',
  `create_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater`     varchar(64)  DEFAULT '' COMMENT '更新者',
  `update_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`     bit(1)       NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id`   bigint       NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  KEY `idx_tenant_parent_name` (`tenant_id`, `parent_id`, `name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='LMS 课程分类表';

CREATE TABLE IF NOT EXISTS `lms_course` (
  `id`                      bigint        NOT NULL AUTO_INCREMENT COMMENT '课程编号',
  `name`                    varchar(128)  NOT NULL COMMENT '课程名称',
  `category_ids`            varchar(500)  NOT NULL DEFAULT '' COMMENT '分类编号数组，逗号分隔',
  `lecturer_ids`            varchar(256)  NOT NULL DEFAULT '' COMMENT '讲师编号数组（首位为主讲）',
  `dept_ids`                varchar(1000) NOT NULL DEFAULT '' COMMENT '可见部门编号数组，逗号分隔；空表示全员可见（含子部门）',
  `cover_url`               varchar(512)  NOT NULL DEFAULT '' COMMENT '封面图路径/URL',
  `introduction`            varchar(512)  NOT NULL DEFAULT '' COMMENT '课程短简介',
  `description`             mediumtext    NULL COMMENT '课程详情（富文本）',
  `status`                  tinyint       NOT NULL DEFAULT 0 COMMENT '状态：0 草稿，1 已发布，2 已下架',
  `publish_time`            datetime      NULL COMMENT '上架时间（未来时间表示定时上架）',
  `upcoming`                bit(1)        NOT NULL DEFAULT b'0' COMMENT '是否即将上线预告',
  `disable_self_learning`   bit(1)        NOT NULL DEFAULT b'0' COMMENT '是否禁止自主选课：0 允许，1 仅计划指派',
  `sequential`              bit(1)        NOT NULL DEFAULT b'0' COMMENT '是否按顺序解锁课时',
  `allow_drag`              bit(1)        NOT NULL DEFAULT b'1' COMMENT '是否允许拖动进度（0 = 防快进）',
  `allow_speed`             bit(1)        NOT NULL DEFAULT b'1' COMMENT '是否允许倍速播放',
  `require_acknowledgement` bit(1)        NOT NULL DEFAULT b'0' COMMENT '是否需要学员完课合规承诺',
  `acknowledgement_text`    varchar(500)  NOT NULL DEFAULT '' COMMENT '合规承诺文案；空时使用默认承诺文案',
  `require_sign_off`        bit(1)        NOT NULL DEFAULT b'0' COMMENT '是否需要讲师当面签字核验',
  `credit`                  decimal(6,2)  NOT NULL DEFAULT 0.00 COMMENT '完课奖励学分（0 不奖分；每课每年最多计 1 次）',
  `certificate_template_id` bigint        NOT NULL DEFAULT 0 COMMENT '完课证书模板编号（0 不发证）',
  `certificate_valid_days`  int           NOT NULL DEFAULT 0 COMMENT '课程证书有效天数（0 永久有效）',
  `lesson_count`            int           NOT NULL DEFAULT 0 COMMENT '课时总数（冗余，服务端维护）',
  `total_duration`          int           NOT NULL DEFAULT 0 COMMENT '课程总时长，单位：秒（统计已发布音视频课时时长）',
  `student_count`           int           NOT NULL DEFAULT 0 COMMENT '学习人次（有效选课人次，不含试学与退课）',
  `attachments`             json          NULL COMMENT '附件数组：[{"name":"资料.pdf","fileSize":102400,"extension":"pdf","url":"..."}]',
  `sort`                    int           NOT NULL DEFAULT 0 COMMENT '显示顺序',
  `creator`                 varchar(64)   DEFAULT '' COMMENT '创建者',
  `create_time`             datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater`                 varchar(64)   DEFAULT '' COMMENT '更新者',
  `update_time`             datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`                 bit(1)        NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id`               bigint        NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  KEY `idx_tenant_status_sort` (`tenant_id`, `status`, `sort`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='LMS 课程表';

CREATE TABLE IF NOT EXISTS `lms_course_chapter` (
  `id`          bigint       NOT NULL AUTO_INCREMENT COMMENT '章节编号',
  `course_id`   bigint       NOT NULL COMMENT '课程编号',
  `name`        varchar(128) NOT NULL COMMENT '章节名称',
  `description` varchar(512) NOT NULL DEFAULT '' COMMENT '章节说明',
  `sort`        int          NOT NULL DEFAULT 0 COMMENT '显示顺序',
  `creator`     varchar(64)  DEFAULT '' COMMENT '创建者',
  `create_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater`     varchar(64)  DEFAULT '' COMMENT '更新者',
  `update_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`     bit(1)       NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id`   bigint       NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  KEY `idx_tenant_course_sort` (`tenant_id`, `course_id`, `sort`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='LMS 课程章节表';

CREATE TABLE IF NOT EXISTS `lms_course_lesson` (
  `id`               bigint        NOT NULL AUTO_INCREMENT COMMENT '课时编号',
  `course_id`        bigint        NOT NULL COMMENT '课程编号（冗余）',
  `chapter_id`       bigint        NOT NULL COMMENT '章节编号',
  `name`             varchar(128)  NOT NULL COMMENT '课时名称',
  `type`             tinyint       NOT NULL COMMENT '类型：1 视频，2 音频，3 PDF，4 图文，5 外链，6 作业',
  `url`              varchar(1024) NOT NULL DEFAULT '' COMMENT '原始对象路径或外链 URL（类型 1/2/3/5，禁止存短期签名）',
  `content`          mediumtext    NULL COMMENT '图文正文或作业要求（类型 4/6）',
  `duration`         int           NOT NULL DEFAULT 0 COMMENT '时长，单位：秒（音视频为时长；PDF/图文/外链为最低停留时长，0 不限制；作业固定 0）',
  `instructor_notes` mediumtext    NULL COMMENT '讲师备注（严禁进入学员端 VO）',
  `published`        bit(1)        NOT NULL DEFAULT b'1' COMMENT '是否发布（0 草稿仅管理端可见，1 已发布学员可见）',
  `preview`          bit(1)        NOT NULL DEFAULT b'0' COMMENT '是否允许未选课试看',
  `complete_on_submit` bit(1)       NOT NULL DEFAULT b'0' COMMENT '作业是否提交即完课（0 批改通过完课，1 提交即完课）',
  `sort`             int           NOT NULL DEFAULT 0 COMMENT '章内显示顺序',
  `creator`          varchar(64)   DEFAULT '' COMMENT '创建者',
  `create_time`      datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater`          varchar(64)   DEFAULT '' COMMENT '更新者',
  `update_time`      datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`          bit(1)        NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id`        bigint        NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  KEY `idx_tenant_course` (`tenant_id`, `course_id`),
  KEY `idx_tenant_chapter_sort` (`tenant_id`, `chapter_id`, `sort`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='LMS 课程课时表';

CREATE TABLE IF NOT EXISTS `lms_lecturer` (
  `id`           bigint        NOT NULL AUTO_INCREMENT COMMENT '讲师编号',
  `user_id`      bigint        NULL COMMENT '后台用户编号；为空表示外聘讲师，非空时唯一',
  `name`         varchar(64)   NOT NULL COMMENT '讲师姓名',
  `mobile`       varchar(20)   NOT NULL DEFAULT '' COMMENT '联系电话（仅管理端可见）',
  `position`     varchar(64)   NOT NULL DEFAULT '' COMMENT '职位/头衔',
  `avatar`       varchar(512)  NOT NULL DEFAULT '' COMMENT '头像 URL',
  `introduction` varchar(1024) NOT NULL DEFAULT '' COMMENT '讲师介绍',
  `sort`         int           NOT NULL DEFAULT 0 COMMENT '显示顺序',
  `status`       tinyint       NOT NULL DEFAULT 0 COMMENT '状态：0 启用，1 停用',
  `creator`      varchar(64)   DEFAULT '' COMMENT '创建者',
  `create_time`  datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater`      varchar(64)   DEFAULT '' COMMENT '更新者',
  `update_time`  datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`      bit(1)        NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id`    bigint        NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  KEY `idx_tenant_user` (`tenant_id`, `user_id`),
  KEY `idx_tenant_name` (`tenant_id`, `name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='LMS 讲师表（独立菜单）';

-- ==================== 二、培训实施域（7 表 · 方案 A 合一） ====================

CREATE TABLE IF NOT EXISTS `lms_plan` (
  `id`                      bigint       NOT NULL AUTO_INCREMENT COMMENT '计划编号',
  `name`                    varchar(100) NOT NULL COMMENT '计划名称',
  `category_id`             bigint       NOT NULL DEFAULT 0 COMMENT '分类编号（关联 lms_category.id，0 未分类）',
  `cover_url`               varchar(512) NOT NULL DEFAULT '' COMMENT '封面地址',
  `description`             varchar(500) NOT NULL DEFAULT '' COMMENT '简介',
  `content`                 mediumtext   NULL COMMENT '计划图文详情',
  `notice`                  text         NULL COMMENT '最新班务公告（单条覆盖展示）',
  `notice_time`             datetime     NULL COMMENT '班务公告发布时间',
  `train_mode`              tinyint      NOT NULL DEFAULT 1 COMMENT '培训方式：1 纯线上 2 纯面授 3 混合',
  `start_time`              datetime     NOT NULL COMMENT '开始时间',
  `end_time`                datetime     NOT NULL COMMENT '结束时间',
  `status`                  tinyint      NOT NULL DEFAULT 0 COMMENT '状态：0 草稿 1 已发布 2 已结束 3 已取消',
  `publish_time`            datetime     NULL COMMENT '发布时间',
  `remind_sent`             bit(1)       NOT NULL DEFAULT b'0' COMMENT '是否已发送开班前提醒',
  `join_mode`               tinyint      NOT NULL DEFAULT 1 COMMENT '入班方式：1 仅指派 2 仅自主报名 3 两者皆可',
  `enroll_end_time`         datetime     NULL COMMENT '报名截止时间（空取 end_time）',
  `allow_late_enroll`       bit(1)       NOT NULL DEFAULT b'1' COMMENT '开班后是否允许延迟报名',
  `max_count`               int          NOT NULL DEFAULT 0 COMMENT '名额上限（0 不限）',
  `enrolled_count`          int          NOT NULL DEFAULT 0 COMMENT '已占名额人数；不含已退班',
  `scope_type`              tinyint      NOT NULL DEFAULT 0 COMMENT '人群范围：0 不限 1 部门 2 岗位 3 指定人员（发布后由管理员指派，发布时不展开名单）',
  `scope_ids`               json         NULL COMMENT '范围编号数组；按人群范围分别为部门编号（含子部门）、岗位编号',
  `enforce_course_order`    bit(1)       NOT NULL DEFAULT b'0' COMMENT '是否必修课按序解锁（选修不阻塞）',
  `certificate_template_id` bigint       NOT NULL DEFAULT 0 COMMENT '结业证书模板编号（0 不发证）',
  `certificate_valid_days`  int          NOT NULL DEFAULT 0 COMMENT '结业证书有效天数（0 永久有效）',
  `source_plan_id`          bigint       NOT NULL DEFAULT 0 COMMENT '来源计划编号（复制追踪链，0 无）',
  `owner_user_id`           bigint       NOT NULL COMMENT '负责人用户编号',
  `assistant_user_ids`      varchar(500) NOT NULL DEFAULT '' COMMENT '协作者/助教用户编号数组，逗号分隔',
  `dept_id`                 bigint       NOT NULL DEFAULT 0 COMMENT '归属部门编号；负责人调岗后不变，用于历史统计',
  `creator`                 varchar(64)  DEFAULT '' COMMENT '创建者',
  `create_time`             datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater`                 varchar(64)  DEFAULT '' COMMENT '更新者',
  `update_time`             datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`                 bit(1)       NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id`               bigint       NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  KEY `idx_tenant_status_time` (`tenant_id`, `status`, `start_time`),
  KEY `idx_tenant_status_end` (`tenant_id`, `status`, `end_time`),
  KEY `idx_tenant_dept` (`tenant_id`, `dept_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='LMS 培训计划表';

CREATE TABLE IF NOT EXISTS `lms_plan_course` (
  `id`            bigint      NOT NULL AUTO_INCREMENT COMMENT '编号',
  `plan_id`       bigint      NOT NULL COMMENT '计划编号',
  `course_id`     bigint      NOT NULL COMMENT '课程编号',
  `required`      bit(1)      NOT NULL DEFAULT b'1' COMMENT '是否必修（1 必修计入结业与顺序解锁，0 选修）',
  `sort`          int         NOT NULL DEFAULT 0 COMMENT '学习顺序',
  `deadline_time` datetime    NULL COMMENT '课程截止时间',
  `creator`       varchar(64) DEFAULT '' COMMENT '创建者',
  `create_time`   datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater`       varchar(64) DEFAULT '' COMMENT '更新者',
  `update_time`   datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`       bit(1)      NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id`     bigint      NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  KEY `idx_plan_course` (`tenant_id`, `plan_id`, `course_id`),
  KEY `idx_tenant_course` (`tenant_id`, `course_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='LMS 培训计划课程表';

CREATE TABLE IF NOT EXISTS `lms_plan_user` (
  `id`               bigint           NOT NULL AUTO_INCREMENT COMMENT '编号',
  `plan_id`          bigint           NOT NULL COMMENT '计划编号',
  `user_id`          bigint           NOT NULL COMMENT '学员用户编号',
  `dept_id`          bigint           NOT NULL DEFAULT 0 COMMENT '入班时部门编号；学员调岗后不变，用于历史统计',
  `source`           tinyint          NOT NULL COMMENT '来源：1 指派 2 自主报名',
  `status`           tinyint          NOT NULL DEFAULT 1 COMMENT '状态：1 在训 2 已结业 3 未结业 4 已退班',
  `enroll_time`      datetime         NOT NULL COMMENT '最近入班时间',
  `quit_time`        datetime         NULL COMMENT '退班时间',
  `quit_reason`      varchar(255)     NOT NULL DEFAULT '' COMMENT '退班原因',
  `last_remind_time` datetime         NULL COMMENT '最近催学时间',
  `progress`         tinyint unsigned NOT NULL DEFAULT 0 COMMENT '必修进度；范围 0 ~ 100',
  `finish_time`      datetime         NULL COMMENT '结业时间',
  `creator`          varchar(64)      DEFAULT '' COMMENT '创建者',
  `create_time`      datetime         NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater`          varchar(64)      DEFAULT '' COMMENT '更新者',
  `update_time`      datetime         NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`          bit(1)           NOT NULL DEFAULT b'0' COMMENT '恒为 0，永不逻辑删除（退班改 status = 4，重入原行 UPDATE 复活）',
  `tenant_id`        bigint           NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  KEY `idx_plan_user` (`tenant_id`, `plan_id`, `user_id`),
  KEY `idx_tenant_user_status` (`tenant_id`, `user_id`, `status`),
  KEY `idx_plan_status_dept` (`tenant_id`, `plan_id`, `status`, `dept_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='LMS 培训计划学员表（永不删行）';

CREATE TABLE IF NOT EXISTS `lms_plan_schedule` (
  `id`                 bigint        NOT NULL AUTO_INCREMENT COMMENT '日程编号',
  `plan_id`            bigint        NOT NULL COMMENT '计划编号',
  `course_id`          bigint        NOT NULL DEFAULT 0 COMMENT '关联课程编号（0 无）',
  `title`              varchar(100)  NOT NULL COMMENT '日程标题',
  `type`               tinyint       NOT NULL COMMENT '类型：1 线下面授 2 外部直播 3 其他活动',
  `required`           bit(1)        NOT NULL DEFAULT b'1' COMMENT '是否必到场次（1 计入计划结业，0 可选旁听）',
  `start_time`         datetime      NOT NULL COMMENT '开始时间',
  `end_time`           datetime      NOT NULL COMMENT '结束时间',
  `lecturer_id`        bigint        NOT NULL DEFAULT 0 COMMENT '讲师编号，0 表示未指定讲师',
  `lecturer_name`      varchar(64)   NOT NULL DEFAULT '' COMMENT '讲师姓名；冗余 lms_lecturer.name，讲师改名后不变',
  `location`           varchar(255)  NOT NULL DEFAULT '' COMMENT '线下地点',
  `live_platform`      varchar(64)   NOT NULL DEFAULT '' COMMENT '直播平台（字典 lms_live_platform，空表示无）',
  `join_url`           varchar(1024) NOT NULL DEFAULT '' COMMENT '参会链接',
  `replay_url`         varchar(1024) NOT NULL DEFAULT '' COMMENT '回放地址',
  `sign_in_start_time` datetime      NULL COMMENT '签到开放时间',
  `sign_in_end_time`   datetime      NULL COMMENT '签到关闭时间',
  `late_minutes`       int           NOT NULL DEFAULT 0 COMMENT '迟到宽限分钟',
  `status`             tinyint       NOT NULL DEFAULT 0 COMMENT '状态：0 正常 1 已取消',
  `creator`            varchar(64)   DEFAULT '' COMMENT '创建者',
  `create_time`        datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater`            varchar(64)   DEFAULT '' COMMENT '更新者',
  `update_time`        datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`            bit(1)        NOT NULL DEFAULT b'0' COMMENT '是否删除（已有签到记录时只能取消不可删）',
  `tenant_id`          bigint        NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  KEY `idx_plan_time` (`tenant_id`, `plan_id`, `start_time`),
  KEY `idx_lecturer_time` (`tenant_id`, `lecturer_id`, `start_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='LMS 培训计划日程表';

CREATE TABLE IF NOT EXISTS `lms_plan_attendance` (
  `id`            bigint       NOT NULL AUTO_INCREMENT COMMENT '编号',
  `plan_id`       bigint       NOT NULL COMMENT '计划编号',
  `schedule_id`   bigint       NOT NULL COMMENT '日程编号',
  `user_id`       bigint       NOT NULL COMMENT '学员用户编号',
  `dept_id`       bigint       NOT NULL DEFAULT 0 COMMENT '签到时部门编号；学员调岗后不变，用于历史统计',
  `status`        tinyint      NOT NULL COMMENT '状态：1 正常 2 迟到 3 早退 4 请假 5 缺勤（结业达标：status IN (1, 2)）',
  `sign_in_time`  datetime     NULL COMMENT '签到时间',
  `sign_out_time` datetime     NULL COMMENT '签退时间',
  `duration`      int          NOT NULL DEFAULT 0 COMMENT '参与时长，单位：秒',
  `sign_type`     tinyint      NOT NULL COMMENT '方式：1 自助签到 2 管理员代签',
  `remark`        varchar(255) NOT NULL DEFAULT '' COMMENT '修正说明',
  `creator`       varchar(64)  DEFAULT '' COMMENT '创建者',
  `create_time`   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater`       varchar(64)  DEFAULT '' COMMENT '更新者',
  `update_time`   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`       bit(1)       NOT NULL DEFAULT b'0' COMMENT '恒为 0，永不逻辑删除（只改 status）',
  `tenant_id`     bigint       NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  KEY `idx_schedule_user` (`tenant_id`, `schedule_id`, `user_id`),
  KEY `idx_plan_user_status` (`tenant_id`, `plan_id`, `user_id`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='LMS 培训签到表（永不删行）';

CREATE TABLE IF NOT EXISTS `lms_plan_notice` (
  `id`                bigint        NOT NULL AUTO_INCREMENT COMMENT '公告编号',
  `plan_id`           bigint        NOT NULL COMMENT '计划编号',
  `title`             varchar(100)  NOT NULL COMMENT '公告标题',
  `content`           varchar(2000) NOT NULL COMMENT '公告内容',
  `top`               bit(1)        NOT NULL DEFAULT b'0' COMMENT '是否置顶',
  `send_notify`       bit(1)        NOT NULL DEFAULT b'0' COMMENT '是否向在训学员发送站内信',
  `notify_count`      int           NOT NULL DEFAULT 0 COMMENT '站内信发送成功人数',
  `publisher_user_id` bigint        NOT NULL COMMENT '发布人用户编号',
  `creator`           varchar(64)   DEFAULT '' COMMENT '创建者',
  `create_time`       datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater`           varchar(64)   DEFAULT '' COMMENT '更新者',
  `update_time`       datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`           bit(1)        NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id`         bigint        NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  KEY `idx_tenant_plan_top_time` (`tenant_id`, `plan_id`, `top`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='LMS 培训计划公告表';

CREATE TABLE IF NOT EXISTS `lms_plan_discussion` (
  `id`               bigint        NOT NULL AUTO_INCREMENT COMMENT '讨论编号',
  `plan_id`          bigint        NOT NULL COMMENT '计划编号',
  `parent_id`        bigint        NOT NULL DEFAULT 0 COMMENT '所属主题编号，0 表示主题',
  `user_id`          bigint        NOT NULL COMMENT '发布人用户编号',
  `title`            varchar(100)  NOT NULL DEFAULT '' COMMENT '主题标题；回复为空',
  `content`          varchar(2000) NOT NULL COMMENT '内容',
  `mention_user_ids` json          NULL COMMENT '提及的用户编号数组',
  `reply_count`      int           NOT NULL DEFAULT 0 COMMENT '未隐藏回复数（仅主题维护）',
  `last_reply_time`  datetime      NULL DEFAULT NULL COMMENT '最近回复时间（仅主题维护，发布时取发布时间）',
  `top`              bit(1)        NOT NULL DEFAULT b'0' COMMENT '是否置顶（仅主题）',
  `hidden`           bit(1)        NOT NULL DEFAULT b'0' COMMENT '是否隐藏',
  `creator`          varchar(64)   DEFAULT '' COMMENT '创建者',
  `create_time`      datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater`          varchar(64)   DEFAULT '' COMMENT '更新者',
  `update_time`      datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`          bit(1)        NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id`        bigint        NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  KEY `idx_tenant_plan_parent_top_time` (`tenant_id`, `plan_id`, `parent_id`, `top`, `last_reply_time`),
  KEY `idx_tenant_parent` (`tenant_id`, `parent_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='LMS 培训计划讨论表';

-- ==================== 三、教学互动域（2 表） ====================

CREATE TABLE IF NOT EXISTS `lms_homework_record` (
  `id`               bigint        NOT NULL AUTO_INCREMENT COMMENT '作业记录编号',
  `lesson_record_id` bigint        NOT NULL COMMENT '课时学习记录编号',
  `user_id`          bigint        NOT NULL COMMENT '学员用户编号',
  `course_id`        bigint        NOT NULL COMMENT '课程编号',
  `plan_id`          bigint        NOT NULL DEFAULT 0 COMMENT '计划编号（0 = 自主选课，-1 = 学员视角试学）',
  `lesson_id`        bigint        NOT NULL COMMENT '课时编号',
  `attempt_index`    int           NOT NULL DEFAULT 1 COMMENT '提交轮次，从 1 开始',
  `latest`           bit(1)        NOT NULL DEFAULT b'1' COMMENT '是否最新一轮',
  `question`         mediumtext    NULL COMMENT '作业要求（HTML 格式）；冗余 lms_course_lesson.content，课时修改后不变',
  `content`          mediumtext    NULL COMMENT '学员提交正文',
  `attachments`      json          NULL COMMENT '提交附件数组',
  `submit_time`      datetime      NOT NULL COMMENT '提交时间',
  `status`           tinyint       NOT NULL DEFAULT 10 COMMENT '状态：10 待批改，20 已通过，30 已退回',
  `score`            int           NULL DEFAULT NULL COMMENT '得分（0~100，Java 校验）',
  `comment`          varchar(1000) NOT NULL DEFAULT '' COMMENT '批改评语',
  `grader_user_id`   bigint        NULL DEFAULT NULL COMMENT '批改人用户编号',
  `grade_time`       datetime      NULL DEFAULT NULL COMMENT '批改时间',
  `creator`          varchar(64)   DEFAULT '' COMMENT '创建者',
  `create_time`      datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater`          varchar(64)   DEFAULT '' COMMENT '更新者',
  `update_time`      datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`          bit(1)        NOT NULL DEFAULT b'0' COMMENT '是否删除；正式记录恒为 0，仅试学记录在重置体验进度时逻辑删除',
  `tenant_id`        bigint        NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  KEY `idx_lesson_record_attempt` (`tenant_id`, `lesson_record_id`, `attempt_index`),
  KEY `idx_course_status_submit` (`tenant_id`, `course_id`, `status`, `submit_time`),
  KEY `idx_status_submit` (`tenant_id`, `status`, `submit_time`),
  KEY `idx_user_course` (`tenant_id`, `user_id`, `course_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='LMS 作业提交与批改记录表（永不删行）';

CREATE TABLE IF NOT EXISTS `lms_course_qa` (
  `id`             bigint        NOT NULL AUTO_INCREMENT COMMENT '答疑编号',
  `course_id`      bigint        NOT NULL COMMENT '课程编号',
  `lesson_id`      bigint        NOT NULL DEFAULT 0 COMMENT '课时编号，0 表示课程级提问',
  `parent_id`      bigint        NOT NULL DEFAULT 0 COMMENT '所属提问编号，0 表示顶层提问',
  `user_id`        bigint        NOT NULL COMMENT '发布人用户编号',
  `content`        varchar(2000) NOT NULL COMMENT '内容',
  `pic_urls`       json          NULL COMMENT '图片路径数组',
  `lecturer_reply` bit(1)        NOT NULL DEFAULT b'0' COMMENT '是否教学方回复（讲师/管理员）',
  `replied`        bit(1)        NOT NULL DEFAULT b'0' COMMENT '是否已答复',
  `reply_count`    int           NOT NULL DEFAULT 0 COMMENT '未隐藏回复数',
  `last_ask_time`  datetime      NULL DEFAULT NULL COMMENT '最近提问或追问时间（仅顶层提问维护）',
  `top`            bit(1)        NOT NULL DEFAULT b'0' COMMENT '是否置顶',
  `hidden`         bit(1)        NOT NULL DEFAULT b'0' COMMENT '是否隐藏',
  `hide_user_id`   bigint        NULL DEFAULT NULL COMMENT '隐藏操作人用户编号',
  `hide_time`      datetime      NULL DEFAULT NULL COMMENT '隐藏时间',
  `creator`        varchar(64)   DEFAULT '' COMMENT '创建者',
  `create_time`    datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater`        varchar(64)   DEFAULT '' COMMENT '更新者',
  `update_time`    datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`        bit(1)        NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id`      bigint        NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  KEY `idx_course_todo` (`tenant_id`, `course_id`, `parent_id`, `replied`, `last_ask_time`),
  KEY `idx_todo` (`tenant_id`, `parent_id`, `replied`, `last_ask_time`),
  KEY `idx_user` (`tenant_id`, `user_id`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='LMS 课程答疑表';

-- ==================== 四、证书管理域（2 表） ====================

CREATE TABLE IF NOT EXISTS `lms_certificate_template` (
  `id`             bigint       NOT NULL AUTO_INCREMENT COMMENT '模板编号',
  `name`           varchar(64)  NOT NULL COMMENT '模板名称',
  `title`          varchar(30)  NOT NULL COMMENT '证书主标题',
  `content`        varchar(500) NOT NULL COMMENT '正文文案；支持 {userName}、{courseName}、{issueDate} 占位符',
  `issuer_name`    varchar(50)  NOT NULL COMMENT '颁发机构名称',
  `background_url` varchar(512) NULL DEFAULT NULL COMMENT '自定义底图地址；为空表示使用内置默认底图',
  `logo_url`       varchar(512) NULL DEFAULT NULL COMMENT 'Logo 地址',
  `seal_url`       varchar(512) NULL DEFAULT NULL COMMENT '公章地址',
  `signature_url`  varchar(512) NULL DEFAULT NULL COMMENT '签名地址',
  `signer_name`    varchar(30)  NULL DEFAULT NULL COMMENT '签发人姓名及职务',
  `creator`        varchar(64)  DEFAULT '' COMMENT '创建者',
  `create_time`    datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater`        varchar(64)  DEFAULT '' COMMENT '更新者',
  `update_time`    datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`        bit(1)       NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id`      bigint       NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  KEY `idx_tenant_name` (`tenant_id`, `name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='LMS 证书模板表';

CREATE TABLE IF NOT EXISTS `lms_certificate` (
  `id`                   bigint       NOT NULL AUTO_INCREMENT COMMENT '证书编号',
  `source_type`          tinyint      NOT NULL COMMENT '来源类型：1 课程证书 2 计划证书',
  `source_id`            bigint       NOT NULL COMMENT '来源编号；课程证书为 lms_enrollment.id，计划证书为 lms_plan_user.id',
  `user_id`              bigint       NOT NULL COMMENT '持证用户编号',
  `dept_id`              bigint       NOT NULL DEFAULT 0 COMMENT '发证时部门编号；持证人调岗后不变，用于历史统计',
  `course_id`            bigint       NULL DEFAULT NULL COMMENT '课程编号',
  `course_title`         varchar(200) NULL DEFAULT NULL COMMENT '课程标题；冗余 lms_course.name，课程改名后不变',
  `plan_id`              bigint       NULL DEFAULT NULL COMMENT '计划编号',
  `plan_title`           varchar(200) NULL DEFAULT NULL COMMENT '计划标题；冗余 lms_plan.name，计划改名后不变',
  `template_snapshot`    json         NOT NULL COMMENT '模板配置；冗余 lms_certificate_template 的展示字段，模板修改后不变',
  `verify_code`          varchar(24)  NOT NULL COMMENT '公开验真码；24 位随机字符',
  `issue_time`           datetime     NOT NULL COMMENT '发证时间',
  `expire_time`          datetime     NULL DEFAULT NULL COMMENT '到期时间；为空表示永久有效',
  `revoked`              bit(1)       NOT NULL DEFAULT b'0' COMMENT '是否已撤销',
  `revoke_time`          datetime     NULL DEFAULT NULL COMMENT '撤销时间',
  `revoke_user_id`       bigint       NULL DEFAULT NULL COMMENT '撤销人用户编号',
  `revoke_reason`        varchar(200) NULL DEFAULT NULL COMMENT '撤销原因',
  `creator`              varchar(64)  DEFAULT '' COMMENT '创建者',
  `create_time`          datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater`              varchar(64)  DEFAULT '' COMMENT '更新者',
  `update_time`          datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`              bit(1)       NOT NULL DEFAULT b'0' COMMENT '恒为 0，永不逻辑删除',
  `tenant_id`            bigint       NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  KEY `idx_tenant_source` (`tenant_id`, `source_type`, `source_id`),
  KEY `idx_verify_code` (`verify_code`),
  KEY `idx_tenant_expire` (`tenant_id`, `expire_time`),
  KEY `idx_tenant_dept_expire` (`tenant_id`, `dept_id`, `expire_time`),
  KEY `idx_tenant_user` (`tenant_id`, `user_id`),
  KEY `idx_tenant_plan` (`tenant_id`, `plan_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='LMS 证书表（永不删行）';

-- ==================== 五、学习档案、学分、收藏与笔记域（5 表） ====================

CREATE TABLE IF NOT EXISTS `lms_enrollment` (
  `id`                    bigint       NOT NULL AUTO_INCREMENT COMMENT '选课编号',
  `user_id`               bigint       NOT NULL COMMENT '学员用户编号',
  `dept_id`               bigint       NOT NULL DEFAULT 0 COMMENT '选课时部门编号；学员调岗后不变，用于学习档案的部门筛选与统计',
  `course_id`             bigint       NOT NULL COMMENT '课程编号',
  `plan_id`               bigint       NOT NULL DEFAULT 0 COMMENT '计划编号（0 = 自主选课，-1 = 学员视角试学）',
  `status`                tinyint      NOT NULL DEFAULT 0 COMMENT '状态：0 未开始 10 学习中 20 已完成 30 已退课',
  `progress`              decimal(5,2) NOT NULL DEFAULT 0.00 COMMENT '进度百分比',
  `finished_lesson_count` int          NOT NULL DEFAULT 0 COMMENT '完成课时数',
  `effective_duration`    int          NOT NULL DEFAULT 0 COMMENT '有效学习秒数（由课时学习记录汇总）',
  `last_lesson_id`        bigint       NULL COMMENT '最近学习课时编号（一键续学）',
  `deadline`              datetime     NULL COMMENT '截止时间',
  `start_time`            datetime     NULL COMMENT '首次学习时间',
  `last_study_time`       datetime     NULL COMMENT '最近学习时间',
  `finish_time`           datetime     NULL COMMENT '完成时间（首页每日完课趋势数据源）',
  `acknowledge_time`      datetime     NULL COMMENT '学员合规承诺确认时间',
  `sign_off_user_id`      bigint       NULL COMMENT '讲师签字核验人用户编号',
  `sign_off_time`         datetime     NULL COMMENT '讲师签字核验时间',
  `withdraw_time`         datetime     NULL COMMENT '退课时间',
  `creator`               varchar(64)  DEFAULT '' COMMENT '创建者',
  `create_time`           datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间（首页每日新增选课数据源）',
  `updater`               varchar(64)  DEFAULT '' COMMENT '更新者',
  `update_time`           datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`               bit(1)       NOT NULL DEFAULT b'0' COMMENT '恒为 0，永不逻辑删除（退课改 status = 30，重选原行 UPDATE 复活）',
  `tenant_id`             bigint       NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  KEY `idx_user_course_plan` (`tenant_id`, `user_id`, `course_id`, `plan_id`),
  KEY `idx_tenant_dept` (`tenant_id`, `dept_id`),
  KEY `idx_course_status` (`tenant_id`, `course_id`, `status`),
  KEY `idx_plan_status` (`tenant_id`, `plan_id`, `status`),
  KEY `idx_tenant_finish` (`tenant_id`, `finish_time`),
  KEY `idx_tenant_create` (`tenant_id`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='LMS 选课记录表（永不删行）';

CREATE TABLE IF NOT EXISTS `lms_lesson_record` (
  `id`                  bigint        NOT NULL AUTO_INCREMENT COMMENT '课时记录编号',
  `enrollment_id`       bigint        NOT NULL COMMENT '选课编号',
  `user_id`             bigint        NOT NULL COMMENT '学员用户编号',
  `course_id`           bigint        NOT NULL COMMENT '课程编号',
  `plan_id`             bigint        NOT NULL DEFAULT 0 COMMENT '计划编号（0 = 自主选课，-1 = 学员视角试学）',
  `lesson_id`           bigint        NOT NULL COMMENT '课时编号',
  `duration`            int           NOT NULL DEFAULT 0 COMMENT '课时时长，单位：秒；冗余 lms_course_lesson.duration',
  `max_watched_position` int          NOT NULL DEFAULT 0 COMMENT '最远观看位置，单位：秒',
  `effective_duration`  int           NOT NULL DEFAULT 0 COMMENT '有效学习时长，单位：秒',
  `progress`            decimal(5,2)  NOT NULL DEFAULT 0.00 COMMENT '学习进度百分比（≥90% 判完课）',
  `last_position`       int           NOT NULL DEFAULT 0 COMMENT '续播秒数',
  `finished`            bit(1)        NOT NULL DEFAULT b'0' COMMENT '是否完成',
  `finish_time`         datetime      NULL COMMENT '完成时间',
  `last_heartbeat_time` datetime      NULL COMMENT '最近有效心跳时间',
  `verify_user_id`      bigint        NULL COMMENT '人工核销人用户编号',
  `verify_time`         datetime      NULL COMMENT '人工核销时间',
  `verify_reason`       varchar(255)  NOT NULL DEFAULT '' COMMENT '人工核销原因',
  `creator`             varchar(64)   DEFAULT '' COMMENT '创建者',
  `create_time`         datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater`             varchar(64)   DEFAULT '' COMMENT '更新者',
  `update_time`         datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`             bit(1)        NOT NULL DEFAULT b'0' COMMENT '是否删除；正式记录恒为 0，仅试学记录在重置体验进度时逻辑删除',
  `tenant_id`           bigint        NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  KEY `idx_enrollment_lesson` (`tenant_id`, `enrollment_id`, `lesson_id`),
  KEY `idx_user_course` (`tenant_id`, `user_id`, `course_id`),
  KEY `idx_user_heartbeat` (`tenant_id`, `user_id`, `last_heartbeat_time`),
  KEY `idx_lesson` (`tenant_id`, `lesson_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='LMS 课时学习记录表（永不删行）';

CREATE TABLE IF NOT EXISTS `lms_credit_record` (
  `id`            bigint       NOT NULL AUTO_INCREMENT COMMENT '学分流水编号',
  `user_id`       bigint       NOT NULL COMMENT '获分用户编号',
  `dept_id`       bigint       NOT NULL DEFAULT 0 COMMENT '获分时部门编号；用户调岗后不变，用于年度学分统计',
  `biz_type`      tinyint      NOT NULL COMMENT '类型：1 课程完课 2 人工调整',
  `biz_key`       varchar(64)  NOT NULL COMMENT '幂等键：完课 = COURSE:{courseId}:{year}（每课每年 1 次）',
  `enrollment_id` bigint       NOT NULL DEFAULT 0 COMMENT '选课编号，0 表示人工调整',
  `course_id`     bigint       NOT NULL DEFAULT 0 COMMENT '课程编号，0 表示人工调整',
  `credit`        decimal(6,2) NOT NULL COMMENT '学分（人工扣减为负）',
  `credit_year`   smallint     NOT NULL COMMENT '归属年度',
  `gain_time`     datetime     NOT NULL COMMENT '获得时间',
  `remark`        varchar(255) NOT NULL DEFAULT '' COMMENT '说明',
  `creator`       varchar(64)  DEFAULT '' COMMENT '创建者',
  `create_time`   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater`       varchar(64)  DEFAULT '' COMMENT '更新者',
  `update_time`   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`       bit(1)       NOT NULL DEFAULT b'0' COMMENT '恒为 0，永不逻辑删除（调账新增人工调整流水）',
  `tenant_id`     bigint       NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  KEY `idx_user_biz` (`tenant_id`, `user_id`, `biz_key`),
  KEY `idx_year_dept_user` (`tenant_id`, `credit_year`, `dept_id`, `user_id`),
  KEY `idx_user_year` (`tenant_id`, `user_id`, `credit_year`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='LMS 年度学分流水表（永不删行）';

CREATE TABLE IF NOT EXISTS `lms_favorite` (
  `id`          bigint      NOT NULL AUTO_INCREMENT COMMENT '收藏编号',
  `user_id`     bigint      NOT NULL COMMENT '用户编号',
  `course_id`   bigint      NOT NULL COMMENT '课程编号',
  `creator`     varchar(64) DEFAULT '' COMMENT '创建者',
  `create_time` datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '收藏时间',
  `updater`     varchar(64) DEFAULT '' COMMENT '更新者',
  `update_time` datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`     bit(1)      NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id`   bigint      NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  KEY `idx_tenant_user_course` (`tenant_id`, `user_id`, `course_id`),
  KEY `idx_tenant_user_time` (`tenant_id`, `user_id`, `create_time`),
  KEY `idx_tenant_course` (`tenant_id`, `course_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='LMS 课程收藏表';

CREATE TABLE IF NOT EXISTS `lms_lesson_note` (
  `id`          bigint        NOT NULL AUTO_INCREMENT COMMENT '笔记编号',
  `user_id`     bigint        NOT NULL COMMENT '学员用户编号',
  `course_id`   bigint        NOT NULL COMMENT '课程编号',
  `lesson_id`   bigint        NOT NULL COMMENT '课时编号',
  `content`     varchar(2000) NOT NULL DEFAULT '' COMMENT '笔记内容',
  `quote_text`  varchar(500)  NOT NULL DEFAULT '' COMMENT '图文划词摘录原文；为空表示普通笔记',
  `color`       varchar(16)   NOT NULL DEFAULT '' COMMENT '高亮颜色：yellow/green/blue/pink/purple；为空表示无高亮',
  `video_time`  int           NOT NULL DEFAULT 0 COMMENT '音视频记录时间点，单位：秒；0 表示无时间点',
  `creator`     varchar(64)   DEFAULT '' COMMENT '创建者',
  `create_time` datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater`     varchar(64)   DEFAULT '' COMMENT '更新者',
  `update_time` datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`     bit(1)        NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id`   bigint        NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`),
  KEY `idx_tenant_user_lesson` (`tenant_id`, `user_id`, `lesson_id`),
  KEY `idx_tenant_user_course` (`tenant_id`, `user_id`, `course_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='LMS 课时学习笔记表';

-- ----------------------------
-- LMS 种子数据（可重复执行，已存在时保留原配置）
-- ----------------------------

-- 菜单：1 个一级目录、4 个二级目录、17 个菜单与按钮权限
INSERT IGNORE INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES
(31000, 'LMS 培训学习', '', 1, 354, 0, '/lms', 'ep:school', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31001, 'LMS 首页', '', 2, 1, 31000, 'home', 'ep:data-analysis', 'lms/home/index', 'LmsHome', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31020, '培训首页查询', 'lms:home:query', 3, 1, 31001, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31070, '课程资源', '', 1, 2, 31000, 'course', 'ep:reading', '', 'LmsCourseResource', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31014, '课程分类', '', 2, 1, 31070, 'category', 'ep:collection-tag', 'lms/category/index', 'LmsCategory', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31027, '分类查询', 'lms:category:query', 3, 1, 31014, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31028, '分类新增', 'lms:category:create', 3, 2, 31014, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31029, '分类修改', 'lms:category:update', 3, 3, 31014, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31030, '分类删除', 'lms:category:delete', 3, 4, 31014, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31002, '课程管理', '', 2, 2, 31070, 'list', 'ep:reading', 'lms/course/index', 'LmsCourse', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31022, '课程查询', 'lms:course:query', 3, 1, 31002, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31023, '课程新增', 'lms:course:create', 3, 2, 31002, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31024, '课程修改', 'lms:course:update', 3, 3, 31002, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31025, '发布下架', 'lms:course:publish', 3, 4, 31002, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31026, '课程删除', 'lms:course:delete', 3, 5, 31002, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31003, '讲师管理', '', 2, 3, 31070, 'lecturer', 'ep:avatar', 'lms/lecturer/index', 'LmsLecturer', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31031, '讲师查询', 'lms:lecturer:query', 3, 1, 31003, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31032, '讲师新增', 'lms:lecturer:create', 3, 2, 31003, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31033, '讲师修改', 'lms:lecturer:update', 3, 3, 31003, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31034, '讲师删除', 'lms:lecturer:delete', 3, 4, 31003, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31071, '培训与教学', '', 1, 3, 31000, 'teaching', 'ep:calendar', '', 'LmsTeaching', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31004, '培训计划', '', 2, 1, 31071, 'plan', 'ep:calendar', 'lms/plan/index', 'LmsPlan', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31035, '培训计划查询', 'lms:plan:query', 3, 1, 31004, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31036, '培训计划新增', 'lms:plan:create', 3, 2, 31004, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31037, '培训计划修改', 'lms:plan:update', 3, 3, 31004, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31038, '发布结束取消', 'lms:plan:publish', 3, 4, 31004, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31039, '培训计划删除', 'lms:plan:delete', 3, 5, 31004, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31005, '授课安排', '', 2, 2, 31071, 'schedule', 'ep:alarm-clock', 'lms/teaching/schedule/index', 'LmsTeachingSchedule', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31040, '授课安排查询', 'lms:teaching-schedule:query', 3, 1, 31005, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31041, '查看全部', 'lms:teaching-schedule:query-all', 3, 2, 31005, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31042, '签到考勤', 'lms:teaching-schedule:attendance', 3, 3, 31005, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31043, '回放维护', 'lms:teaching-schedule:playback', 3, 4, 31005, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31006, '作业批改', '', 2, 3, 31071, 'homework', 'ep:edit', 'lms/teaching/homework/index', 'LmsTeachingHomework', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31044, '作业批改查询', 'lms:teaching-homework:query', 3, 1, 31006, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31045, '查看全部', 'lms:teaching-homework:query-all', 3, 2, 31006, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31046, '批改', 'lms:teaching-homework:grade', 3, 3, 31006, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31007, '学员答疑', '', 2, 4, 31071, 'qa', 'ep:chat-dot-round', 'lms/teaching/qa/index', 'LmsTeachingQa', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31047, '学员答疑查询', 'lms:teaching-qa:query', 3, 1, 31007, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31048, '查看全部', 'lms:teaching-qa:query-all', 3, 2, 31007, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31049, '回复', 'lms:teaching-qa:reply', 3, 3, 31007, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31050, '置顶', 'lms:teaching-qa:manage', 3, 4, 31007, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31051, '隐藏', 'lms:teaching-qa:hide', 3, 5, 31007, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31072, '档案与证书', '', 1, 4, 31000, 'archive', 'ep:folder-opened', '', 'LmsArchive', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31009, '学习档案', '', 2, 1, 31072, 'study', 'ep:folder-opened', 'lms/study/archive/index', 'LmsStudyArchive', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31058, '学习档案查询', 'lms:study-archive:query', 3, 1, 31009, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31059, '退课', 'lms:study-archive:update', 3, 2, 31009, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31060, '人工核销', 'lms:study-archive:verify', 3, 3, 31009, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31077, '学习档案导出', 'lms:study-archive:export', 3, 4, 31009, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31074, '学分记录', '', 2, 2, 31072, 'credit', 'ep:coin', 'lms/study/credit/index', 'LmsStudyCredit', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31061, '学分查询', 'lms:credit-record:query', 3, 1, 31074, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31062, '学分调整', 'lms:credit-record:create', 3, 2, 31074, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31064, '学分导出', 'lms:credit-record:export', 3, 3, 31074, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31075, '证书模板', '', 2, 3, 31072, 'certificate-template', 'ep:document', 'lms/certificate/template/index', 'LmsCertificateTemplate', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31052, '模板查询', 'lms:certificate-template:query', 3, 1, 31075, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31065, '模板新增', 'lms:certificate-template:create', 3, 2, 31075, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31053, '模板修改', 'lms:certificate-template:update', 3, 3, 31075, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31066, '模板删除', 'lms:certificate-template:delete', 3, 4, 31075, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31008, '证书记录', '', 2, 4, 31072, 'certificate', 'ep:medal', 'lms/certificate/record/index', 'LmsCertificate', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31054, '证书查询', 'lms:certificate:query', 3, 1, 31008, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31055, '证书发放', 'lms:certificate:issue', 3, 2, 31008, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31056, '证书撤销恢复', 'lms:certificate:revoke', 3, 3, 31008, '', '', '', '', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31073, '学习中心', '', 1, 5, 31000, 'portal', 'ep:compass', '', 'LmsPortal', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31079, '学习首页', 'lms:portal-home:query', 2, 0, 31073, 'home', 'ep:home-filled', 'lms/portal/home/index', 'LmsPortalHome', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31010, '选课报名', 'lms:portal-catalog:query', 2, 1, 31073, 'catalog', 'ep:compass', 'lms/portal/catalog/index', 'LmsPortalCatalog', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31011, '我的计划', 'lms:portal-plan:query', 2, 2, 31073, 'plan', 'ep:tickets', 'lms/portal/plan/index', 'LmsPortalPlan', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31012, '我的课程', 'lms:portal-course:query', 2, 3, 31073, 'course', 'ep:notebook', 'lms/portal/course/index', 'LmsPortalCourse', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31078, '我的收藏', 'lms:portal-favorite:query', 2, 4, 31073, 'favorite', 'ep:star', 'lms/portal/favorite/index', 'LmsPortalFavorite', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31013, '我的证书', 'lms:portal-certificate:query', 2, 5, 31073, 'certificate', 'ep:trophy', 'lms/portal/certificate/index', 'LmsPortalCertificate', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(31076, '我的学分', 'lms:portal-credit:query', 2, 6, 31073, 'credit', 'ep:coin', 'lms/portal/credit/index', 'LmsPortalCredit', 0, b'1', b'1', b'1', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0');

-- 字典：两张字典表没有业务唯一键，先写入临时表，再补齐缺少的字典
DROP TEMPORARY TABLE IF EXISTS `tmp_lms_dict_type`;
DROP TEMPORARY TABLE IF EXISTS `tmp_lms_dict_data`;
CREATE TEMPORARY TABLE `tmp_lms_dict_type` LIKE `system_dict_type`;
CREATE TEMPORARY TABLE `tmp_lms_dict_data` LIKE `system_dict_data`;

INSERT INTO `tmp_lms_dict_type` (`name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`) VALUES
('LMS 课程状态', 'lms_course_status', 0, '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0', '1970-01-01 00:00:00'),
('LMS 课时类型', 'lms_lesson_type', 0, '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0', '1970-01-01 00:00:00'),
('LMS 培训计划状态', 'lms_plan_status', 0, '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0', '1970-01-01 00:00:00'),
('LMS 培训方式', 'lms_plan_train_mode', 0, '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0', '1970-01-01 00:00:00'),
('LMS 入班方式', 'lms_plan_join_mode', 0, '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0', '1970-01-01 00:00:00'),
('LMS 人群范围', 'lms_plan_scope_type', 0, '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0', '1970-01-01 00:00:00'),
('LMS 学员来源', 'lms_plan_user_source', 0, '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0', '1970-01-01 00:00:00'),
('LMS 计划学员状态', 'lms_plan_user_status', 0, '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0', '1970-01-01 00:00:00'),
('LMS 排课类型', 'lms_plan_schedule_type', 0, '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0', '1970-01-01 00:00:00'),
('LMS 排课状态', 'lms_plan_schedule_status', 0, '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0', '1970-01-01 00:00:00'),
('LMS 直播平台', 'lms_live_platform', 0, '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0', '1970-01-01 00:00:00'),
('LMS 考勤状态', 'lms_attendance_status', 0, '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0', '1970-01-01 00:00:00'),
('LMS 签到方式', 'lms_sign_type', 0, '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0', '1970-01-01 00:00:00'),
('LMS 作业状态', 'lms_homework_status', 0, '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0', '1970-01-01 00:00:00'),
('LMS 证书来源类型', 'lms_certificate_source_type', 0, '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0', '1970-01-01 00:00:00'),
('LMS 证书状态', 'lms_certificate_status', 0, '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0', '1970-01-01 00:00:00'),
('LMS 选课状态', 'lms_enrollment_status', 0, '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0', '1970-01-01 00:00:00'),
('LMS 学分流水类型', 'lms_credit_biz_type', 0, '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0', '1970-01-01 00:00:00');

INSERT INTO `system_dict_type` (`name`, `type`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `deleted_time`)
SELECT seed.`name`, seed.`type`, seed.`status`, seed.`remark`, seed.`creator`, seed.`create_time`, seed.`updater`, seed.`update_time`, seed.`deleted`, seed.`deleted_time`
FROM `tmp_lms_dict_type` seed
WHERE NOT EXISTS (SELECT 1 FROM `system_dict_type` t WHERE t.`type` = seed.`type` AND t.`deleted` = b'0')
ORDER BY seed.`id`;

INSERT INTO `tmp_lms_dict_data` (`sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`) VALUES
(1, '草稿', '0', 'lms_course_status', 0, 'info', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(2, '已发布', '1', 'lms_course_status', 0, 'success', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(3, '已下架', '2', 'lms_course_status', 0, 'warning', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(1, '视频', '1', 'lms_lesson_type', 0, 'primary', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(2, '音频', '2', 'lms_lesson_type', 0, 'primary', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(3, 'PDF', '3', 'lms_lesson_type', 0, 'success', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(4, '图文', '4', 'lms_lesson_type', 0, 'success', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(5, '外链', '5', 'lms_lesson_type', 0, 'info', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(6, '作业', '6', 'lms_lesson_type', 0, 'warning', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(1, '草稿', '0', 'lms_plan_status', 0, 'info', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(2, '已发布', '1', 'lms_plan_status', 0, 'success', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(3, '已结束', '2', 'lms_plan_status', 0, 'primary', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(4, '已取消', '3', 'lms_plan_status', 0, 'danger', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(1, '纯线上', '1', 'lms_plan_train_mode', 0, 'primary', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(2, '纯面授', '2', 'lms_plan_train_mode', 0, 'success', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(3, '混合', '3', 'lms_plan_train_mode', 0, 'warning', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(1, '仅指派', '1', 'lms_plan_join_mode', 0, 'primary', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(2, '仅自主报名', '2', 'lms_plan_join_mode', 0, 'success', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(3, '两者皆可', '3', 'lms_plan_join_mode', 0, 'warning', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(1, '不限', '0', 'lms_plan_scope_type', 0, '', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(2, '部门', '1', 'lms_plan_scope_type', 0, '', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(3, '岗位', '2', 'lms_plan_scope_type', 0, '', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(4, '指定人员', '3', 'lms_plan_scope_type', 0, '', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(1, '指派', '1', 'lms_plan_user_source', 0, 'primary', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(2, '自主报名', '2', 'lms_plan_user_source', 0, 'success', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(1, '在训', '1', 'lms_plan_user_status', 0, 'primary', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(2, '已结业', '2', 'lms_plan_user_status', 0, 'success', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(3, '未结业', '3', 'lms_plan_user_status', 0, 'danger', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(4, '已退班', '4', 'lms_plan_user_status', 0, 'warning', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(1, '线下面授', '1', 'lms_plan_schedule_type', 0, 'primary', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(2, '外部直播', '2', 'lms_plan_schedule_type', 0, 'success', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(3, '其他活动', '3', 'lms_plan_schedule_type', 0, 'info', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(1, '正常', '0', 'lms_plan_schedule_status', 0, 'success', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(2, '已取消', '1', 'lms_plan_schedule_status', 0, 'danger', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(1, '腾讯会议', '1', 'lms_live_platform', 0, '', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(2, '钉钉', '2', 'lms_live_platform', 0, '', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(3, '飞书', '3', 'lms_live_platform', 0, '', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(4, '其他', '9', 'lms_live_platform', 0, '', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(1, '正常', '1', 'lms_attendance_status', 0, 'success', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(2, '迟到', '2', 'lms_attendance_status', 0, 'warning', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(3, '早退', '3', 'lms_attendance_status', 0, 'warning', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(4, '请假', '4', 'lms_attendance_status', 0, 'info', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(5, '缺勤', '5', 'lms_attendance_status', 0, 'danger', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(1, '自助签到', '1', 'lms_sign_type', 0, '', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(2, '管理员代签', '2', 'lms_sign_type', 0, '', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(1, '待批改', '10', 'lms_homework_status', 0, 'warning', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(2, '已通过', '20', 'lms_homework_status', 0, 'success', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(3, '已退回', '30', 'lms_homework_status', 0, 'danger', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(1, '课程证书', '1', 'lms_certificate_source_type', 0, '', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(2, '计划证书', '2', 'lms_certificate_source_type', 0, '', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(1, '有效', '1', 'lms_certificate_status', 0, 'success', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(2, '临期', '2', 'lms_certificate_status', 0, 'warning', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(3, '已过期', '3', 'lms_certificate_status', 0, 'info', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(4, '已撤销', '4', 'lms_certificate_status', 0, 'danger', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(1, '未开始', '0', 'lms_enrollment_status', 0, 'info', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(2, '学习中', '10', 'lms_enrollment_status', 0, 'primary', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(3, '已完成', '20', 'lms_enrollment_status', 0, 'success', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(4, '已退课', '30', 'lms_enrollment_status', 0, 'danger', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(1, '课程完课', '1', 'lms_credit_biz_type', 0, 'primary', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'),
(2, '人工调整', '2', 'lms_credit_biz_type', 0, 'success', '', '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0');

INSERT INTO `system_dict_data` (`sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT seed.`sort`, seed.`label`, seed.`value`, seed.`dict_type`, seed.`status`, seed.`color_type`, seed.`css_class`, seed.`remark`, seed.`creator`, seed.`create_time`, seed.`updater`, seed.`update_time`, seed.`deleted`
FROM `tmp_lms_dict_data` seed
WHERE NOT EXISTS (SELECT 1 FROM `system_dict_data` d WHERE d.`dict_type` = seed.`dict_type` AND d.`value` = seed.`value` AND d.`deleted` = b'0')
ORDER BY seed.`id`;

DROP TEMPORARY TABLE IF EXISTS `tmp_lms_dict_type`;
DROP TEMPORARY TABLE IF EXISTS `tmp_lms_dict_data`;

-- 定时任务：默认暂停，由管理员确认后开启；已存在时保留原配置

INSERT INTO `infra_job` (`name`, `status`, `handler_name`, `handler_param`, `cron_expression`, `retry_count`, `retry_interval`, `monitor_timeout`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT 'LMS 培训计划到期结算 Job', 2, 'lmsPlanExpireJob', '', '0 0 2 * * ?', 0, 0, 0, '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM `infra_job` WHERE `handler_name` = 'lmsPlanExpireJob' AND `deleted` = b'0');

INSERT INTO `infra_job` (`name`, `status`, `handler_name`, `handler_param`, `cron_expression`, `retry_count`, `retry_interval`, `monitor_timeout`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT 'LMS 培训计划开班提醒 Job', 2, 'lmsPlanStartRemindJob', '', '0 0 9 * * ?', 0, 0, 0, '1', '2026-12-29 00:00:00', '1', '2026-12-29 00:00:00', b'0'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM `infra_job` WHERE `handler_name` = 'lmsPlanStartRemindJob' AND `deleted` = b'0');

-- 站内信模板：已存在时保留原配置

INSERT INTO `system_notify_template` (`name`, `code`, `nickname`, `content`, `type`, `params`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT 'LMS 培训催学', 'lms_plan_urge', '培训中心', '您参加的培训计划【{planName}】当前进度为 {progress}%，将于 {endTime} 结束，请尽快完成学习。', 1, '["planName","progress","endTime"]', 0, '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM `system_notify_template` WHERE `code` = 'lms_plan_urge' AND `deleted` = b'0');

INSERT INTO `system_notify_template` (`name`, `code`, `nickname`, `content`, `type`, `params`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT 'LMS 作业退回', 'lms_homework_reject', '培训中心', '您在课程【{courseName}】课时【{lessonName}】提交的作业已退回，请修改后重新提交。批改评语：{comment}', 1, '["courseName","lessonName","comment"]', 0, '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM `system_notify_template` WHERE `code` = 'lms_homework_reject' AND `deleted` = b'0');

INSERT INTO `system_notify_template` (`name`, `code`, `nickname`, `content`, `type`, `params`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT 'LMS 答疑回复', 'lms_qa_reply', '培训中心', '您在课程【{courseName}】的提问“{question}”已收到回复，请前往课程答疑查看。', 1, '["courseName","question"]', 0, '', '1', '2026-12-26 00:00:00', '1', '2026-12-26 00:00:00', b'0'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM `system_notify_template` WHERE `code` = 'lms_qa_reply' AND `deleted` = b'0');

INSERT INTO `system_notify_template` (`name`, `code`, `nickname`, `content`, `type`, `params`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT 'LMS 培训计划发布', 'lms_plan_publish', '培训中心', '培训计划【{planName}】已发布，开班时间为 {startTime}，请按时参加学习。', 1, '["planName","startTime"]', 0, '', '1', '2026-12-29 00:00:00', '1', '2026-12-29 00:00:00', b'0'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM `system_notify_template` WHERE `code` = 'lms_plan_publish' AND `deleted` = b'0');

INSERT INTO `system_notify_template` (`name`, `code`, `nickname`, `content`, `type`, `params`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT 'LMS 培训计划开班提醒', 'lms_plan_start_remind', '培训中心', '您参加的培训计划【{planName}】将于 {startTime} 开班，请提前安排时间按时参加。', 1, '["planName","startTime"]', 0, '', '1', '2026-12-29 00:00:00', '1', '2026-12-29 00:00:00', b'0'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM `system_notify_template` WHERE `code` = 'lms_plan_start_remind' AND `deleted` = b'0');

INSERT INTO `system_notify_template` (`name`, `code`, `nickname`, `content`, `type`, `params`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT 'LMS 培训计划公告', 'lms_plan_notice', '培训中心', '培训计划【{planName}】发布新公告「{title}」：{content}', 1, '["planName","title","content"]', 0, '', '1', '2026-12-30 00:00:00', '1', '2026-12-30 00:00:00', b'0'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM `system_notify_template` WHERE `code` = 'lms_plan_notice' AND `deleted` = b'0');

INSERT INTO `system_notify_template` (`name`, `code`, `nickname`, `content`, `type`, `params`, `status`, `remark`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT 'LMS 培训计划讨论提及', 'lms_plan_discussion_mention', '培训中心', '{senderName} 在培训计划【{planName}】的讨论中提到了你：{content}', 1, '["senderName","planName","content"]', 0, '', '1', '2026-12-30 00:00:00', '1', '2026-12-30 00:00:00', b'0'
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM `system_notify_template` WHERE `code` = 'lms_plan_discussion_mention' AND `deleted` = b'0');
