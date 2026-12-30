-- EXAM 在线考试：18 张表、菜单、字典、定时任务（MySQL 8.0+）
-- 全部表使用逻辑删除，不建唯一索引：唯一性由 Service 先查后插等业务校验保证

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- ----------------------------
-- 考试分类
-- ----------------------------
DROP TABLE IF EXISTS `exam_category`;
CREATE TABLE `exam_category` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '分类编号',
  `parent_id` bigint NOT NULL DEFAULT 0 COMMENT '父分类编号；0 表示顶级分类',
  `type` tinyint NOT NULL COMMENT '分类类型（枚举 ExamCategoryTypeEnum）',
  `name` varchar(64) NOT NULL COMMENT '分类名称',
  `sort` int NOT NULL DEFAULT 0 COMMENT '显示顺序',
  `status` tinyint NOT NULL DEFAULT 0 COMMENT '状态（枚举 CommonStatusEnum）',
  `remark` varchar(255) NULL DEFAULT '' COMMENT '备注',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_tenant_type_parent` (`tenant_id`, `type`, `parent_id`) USING BTREE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '考试分类';

-- ----------------------------
-- 考试题库
-- ----------------------------
DROP TABLE IF EXISTS `exam_bank`;
CREATE TABLE `exam_bank` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '题库编号',
  `category_id` bigint NOT NULL DEFAULT 0 COMMENT '题库分类编号',
  `name` varchar(100) NOT NULL COMMENT '题库名称',
  `dept_id` bigint NULL DEFAULT NULL COMMENT '归属部门编号',
  `practice_enabled` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否开放刷题',
  `practice_dept_ids` text NULL COMMENT '允许刷题的部门编号数组；与 practice_user_ids 都为空时表示全员',
  `practice_user_ids` text NULL COMMENT '允许刷题的用户编号数组；与 practice_dept_ids 都为空时表示全员',
  `status` tinyint NOT NULL DEFAULT 0 COMMENT '状态（枚举 CommonStatusEnum）',
  `remark` varchar(500) NULL DEFAULT '' COMMENT '备注',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_tenant_category` (`tenant_id`, `category_id`) USING BTREE,
  KEY `idx_tenant_dept` (`tenant_id`, `dept_id`) USING BTREE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '考试题库';

-- ----------------------------
-- 题库参考资料
-- ----------------------------
DROP TABLE IF EXISTS `exam_bank_document`;
CREATE TABLE `exam_bank_document` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '资料编号',
  `bank_id` bigint NOT NULL COMMENT '题库编号',
  `title` varchar(200) NOT NULL COMMENT '资料标题',
  `file_url` varchar(512) NULL DEFAULT NULL COMMENT '附件地址',
  `file_name` varchar(255) NULL DEFAULT NULL COMMENT '附件原文件名',
  `content` mediumtext NULL COMMENT '资料正文（支持手填或自动提取文本，用于关键词检索）',
  `sort` int NOT NULL DEFAULT 0 COMMENT '显示顺序',
  `status` tinyint NOT NULL DEFAULT 0 COMMENT '状态（枚举 CommonStatusEnum）',
  `remark` varchar(500) NULL DEFAULT '' COMMENT '备注',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_tenant_bank_status` (`tenant_id`, `bank_id`, `status`) USING BTREE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '题库参考资料';

-- ----------------------------
-- 考试试题
-- ----------------------------
DROP TABLE IF EXISTS `exam_question`;
CREATE TABLE `exam_question` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '试题编号',
  `bank_id` bigint NOT NULL COMMENT '题库编号',
  `knowledge_id` bigint NULL DEFAULT 0 COMMENT '知识点编号；0 表示未设置',
  `type` tinyint NOT NULL COMMENT '题型（枚举 ExamQuestionTypeEnum）',
  `difficulty` tinyint NOT NULL DEFAULT 2 COMMENT '难度（枚举 ExamQuestionDifficultyEnum）',
  `stem` text NOT NULL COMMENT '题干（HTML 格式）',
  `options` text NULL COMMENT '选项列表',
  `standard_answer` text NOT NULL COMMENT '标准答案',
  `score_rule` text NOT NULL COMMENT '判分规则',
  `media_config` text NULL COMMENT '多媒体配置（音频、视频、听力播放上限）',
  `analysis` text NULL COMMENT '答案解析（HTML 格式）',
  `allow_attachment` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否允许上传附件；仅简答题使用',
  `default_score` decimal(8,2) NOT NULL DEFAULT 2.00 COMMENT '默认分值',
  `status` tinyint NOT NULL DEFAULT 0 COMMENT '状态（枚举 CommonStatusEnum）',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_tenant_bank_type` (`tenant_id`, `bank_id`, `type`, `difficulty`, `status`) USING BTREE,
  KEY `idx_tenant_knowledge` (`tenant_id`, `knowledge_id`) USING BTREE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '考试试题';

-- ----------------------------
-- 考试试卷
-- ----------------------------
DROP TABLE IF EXISTS `exam_paper`;
CREATE TABLE `exam_paper` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '试卷编号',
  `category_id` bigint NOT NULL DEFAULT 0 COMMENT '试卷分类编号；0 表示未分类',
  `name` varchar(128) NOT NULL COMMENT '试卷名称',
  `mode` tinyint NOT NULL DEFAULT 1 COMMENT '组卷模式（枚举 ExamPaperModeEnum）',
  `total_score` decimal(8,2) NOT NULL DEFAULT 0.00 COMMENT '试卷总分',
  `objective_score` decimal(8,2) NOT NULL DEFAULT 0.00 COMMENT '客观题总分',
  `question_count` int NOT NULL DEFAULT 0 COMMENT '总题数',
  `suggest_minutes` int NOT NULL DEFAULT 60 COMMENT '建议作答时长，单位：分钟',
  `sections` text NULL COMMENT '大题列表',
  `status` tinyint NOT NULL DEFAULT 0 COMMENT '试卷状态（枚举 ExamPaperStatusEnum）',
  `publish_time` datetime NULL DEFAULT NULL COMMENT '发布时间',
  `remark` varchar(500) NULL DEFAULT '' COMMENT '备注',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_tenant_category_status` (`tenant_id`, `category_id`, `status`) USING BTREE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '考试试卷';

-- ----------------------------
-- 试卷抽题规则
-- ----------------------------
DROP TABLE IF EXISTS `exam_paper_rule`;
CREATE TABLE `exam_paper_rule` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '规则编号',
  `paper_id` bigint NOT NULL COMMENT '试卷编号',
  `section_key` varchar(32) NOT NULL DEFAULT 's1' COMMENT '所属大题标识',
  `bank_id` bigint NOT NULL COMMENT '题库编号',
  `knowledge_id` bigint NOT NULL DEFAULT 0 COMMENT '知识点编号；0 表示不限',
  `question_type` tinyint NOT NULL COMMENT '题型（枚举 ExamQuestionTypeEnum）',
  `difficulty` tinyint NOT NULL DEFAULT 0 COMMENT '难度；0 表示不限（枚举 ExamQuestionDifficultyEnum）',
  `question_count` int NOT NULL COMMENT '抽取题数',
  `score` decimal(8,2) NOT NULL COMMENT '每题分值',
  `sort` int NOT NULL DEFAULT 0 COMMENT '显示顺序',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_tenant_paper` (`tenant_id`, `paper_id`) USING BTREE,
  KEY `idx_tenant_bank` (`tenant_id`, `bank_id`) USING BTREE,
  KEY `idx_tenant_knowledge` (`tenant_id`, `knowledge_id`) USING BTREE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '试卷抽题规则';

-- ----------------------------
-- 试卷试题
-- ----------------------------
DROP TABLE IF EXISTS `exam_paper_question`;
CREATE TABLE `exam_paper_question` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  `paper_id` bigint NOT NULL COMMENT '试卷编号',
  `section_key` varchar(32) NOT NULL DEFAULT 's1' COMMENT '所属大题标识',
  `rule_id` bigint NOT NULL DEFAULT 0 COMMENT '抽题规则编号；0 表示固定题，随机试题在开考时实时抽取，只存在于答卷中',
  `question_id` bigint NOT NULL COMMENT '试题编号',
  `question_type` tinyint NOT NULL COMMENT '题型（枚举 ExamQuestionTypeEnum）',
  `score` decimal(8,2) NOT NULL COMMENT '本题分值',
  `sort` int NOT NULL DEFAULT 0 COMMENT '大题内的显示顺序',
  `score_rule` text NULL COMMENT '判分规则；为空时使用试题的判分规则',
  `snapshot` text NULL COMMENT '试题快照；发布时冻结',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_tenant_paper_rule` (`tenant_id`, `paper_id`, `rule_id`) USING BTREE,
  KEY `idx_tenant_question` (`tenant_id`, `question_id`) USING BTREE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '试卷试题';

-- ----------------------------
-- 考试
-- ----------------------------
DROP TABLE IF EXISTS `exam_examination`;
CREATE TABLE `exam_examination` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '考试编号',
  `category_id` bigint NOT NULL DEFAULT 0 COMMENT '考试分类编号',
  `name` varchar(128) NOT NULL COMMENT '考试名称',
  `paper_id` bigint NOT NULL COMMENT '试卷编号',
  `start_time` datetime NOT NULL COMMENT '开考时间',
  `end_time` datetime NOT NULL COMMENT '截止时间',
  `duration_minutes` int NOT NULL DEFAULT 60 COMMENT '单次作答时长，单位：分钟；0 表示不限',
  `late_limit_minutes` int NOT NULL DEFAULT 0 COMMENT '允许迟到时长，单位：分钟；0 表示不限',
  `min_submit_minutes` int NOT NULL DEFAULT 0 COMMENT '最短交卷时长，单位：分钟；0 表示不限',
  `full_score` decimal(8,2) NOT NULL DEFAULT 100.00 COMMENT '试卷满分',
  `pass_score` decimal(8,2) NOT NULL DEFAULT 60.00 COMMENT '及格分数',
  `max_attempts` int NOT NULL DEFAULT 1 COMMENT '最多考试次数；0 表示不限',
  `score_strategy` tinyint NOT NULL DEFAULT 1 COMMENT '取分策略（枚举 ExamScoreStrategyEnum）',
  `scope_type` tinyint NOT NULL DEFAULT 1 COMMENT '参考范围类型（枚举 ExamScopeTypeEnum）',
  `scope_dept_ids` text NULL COMMENT '参考范围部门编号数组；包含下级部门',
  `scope_user_ids` text NULL COMMENT '参考范围用户编号数组',
  `access_password` varchar(128) NULL DEFAULT '' COMMENT '加密后的考场口令；为空表示无需口令',
  `marker_user_ids` text NULL COMMENT '阅卷人用户编号数组',
  `anonymous_mark` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否匿名阅卷',
  `anti_cheat_config` text NULL COMMENT '防作弊配置',
  `score_visible_type` tinyint NOT NULL DEFAULT 1 COMMENT '成绩公布策略（枚举 ExamScoreVisibleTypeEnum）',
  `score_publish_time` datetime NULL DEFAULT NULL COMMENT '成绩公布时间',
  `standard_answer_visible_type` tinyint NOT NULL DEFAULT 2 COMMENT '标准答案与解析可见策略（枚举 ExamStandardAnswerVisibleTypeEnum）',
  `rank_visible` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否公布成绩排名',
  `certificate_template_id` bigint NULL DEFAULT NULL COMMENT '证书模板编号；为空表示不颁发证书',
  `corrections` text NULL COMMENT '试题勘误列表；同一道题只保留最后一次，交卷判分时使用',
  `status` tinyint NOT NULL DEFAULT 0 COMMENT '考试状态（枚举 ExamExaminationStatusEnum）',
  `publish_time` datetime NULL DEFAULT NULL COMMENT '发布时间',
  `paused` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否已暂停',
  `pause_time` datetime NULL DEFAULT NULL COMMENT '最近一次暂停时间',
  `mark_start_time` datetime NULL DEFAULT NULL COMMENT '阅卷开始时间；为空表示不限制',
  `mark_end_time` datetime NULL DEFAULT NULL COMMENT '阅卷截止时间；为空表示不限制',
  `notice` text NULL COMMENT '考前须知',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_tenant_status_time` (`tenant_id`, `status`, `start_time`, `end_time`) USING BTREE,
  KEY `idx_tenant_category` (`tenant_id`, `category_id`) USING BTREE,
  KEY `idx_tenant_paper` (`tenant_id`, `paper_id`) USING BTREE,
  KEY `idx_tenant_certificate_template` (`tenant_id`, `certificate_template_id`) USING BTREE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '考试';

-- ----------------------------
-- 考试考生
-- ----------------------------
DROP TABLE IF EXISTS `exam_candidate`;
CREATE TABLE `exam_candidate` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  `examination_id` bigint NOT NULL COMMENT '考试编号',
  `user_id` bigint NOT NULL COMMENT '考生用户编号',
  `status` tinyint NOT NULL DEFAULT 0 COMMENT '名单状态（枚举 ExamCandidateStatusEnum）',
  `extra_minutes` int NOT NULL DEFAULT 0 COMMENT '个人加时时长，单位：分钟',
  `extra_attempts` int NOT NULL DEFAULT 0 COMMENT '个人额外考试次数',
  `custom_end_time` datetime NULL DEFAULT NULL COMMENT '个人截止时间；为空时使用考试的截止时间',
  `adjust_reason` varchar(255) NULL DEFAULT '' COMMENT '调整原因',
  `attempt_count` int NOT NULL DEFAULT 0 COMMENT '已考次数',
  `valid_answer_id` bigint NULL DEFAULT NULL COMMENT '有效答卷编号',
  `final_score` decimal(8,2) NULL DEFAULT NULL COMMENT '最终成绩',
  `pass_status` tinyint NOT NULL DEFAULT 0 COMMENT '考核结果（枚举 ExamPassStatusEnum）',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_tenant_examination_user` (`tenant_id`, `examination_id`, `user_id`) USING BTREE,
  KEY `idx_tenant_user_status` (`tenant_id`, `user_id`, `status`) USING BTREE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '考试考生';

-- ----------------------------
-- 考生答卷
-- ----------------------------
DROP TABLE IF EXISTS `exam_answer`;
CREATE TABLE `exam_answer` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '答卷编号',
  `examination_id` bigint NOT NULL COMMENT '考试编号',
  `paper_id` bigint NOT NULL COMMENT '试卷编号',
  `candidate_id` bigint NOT NULL COMMENT '考生名单编号',
  `user_id` bigint NOT NULL COMMENT '考生用户编号',
  `attempt_index` int NOT NULL DEFAULT 1 COMMENT '第几次作答序号，从 1 开始',
  `session_token` varchar(64) NOT NULL DEFAULT '' COMMENT '单设备作答令牌；开启 singleSession 时用于踢出旧设备',
  `start_time` datetime NOT NULL COMMENT '开考时间',
  `deadline_time` datetime NOT NULL COMMENT '答题截止时间',
  `submit_time` datetime NULL DEFAULT NULL COMMENT '交卷时间',
  `submit_type` tinyint NULL DEFAULT NULL COMMENT '交卷方式（枚举 ExamSubmitTypeEnum）',
  `last_heartbeat_time` datetime NULL DEFAULT NULL COMMENT '最近心跳时间',
  `switch_count` int NOT NULL DEFAULT 0 COMMENT '切屏次数；包含切屏、失焦',
  `total_count` int NOT NULL DEFAULT 0 COMMENT '总题数',
  `full_score` decimal(8,2) NOT NULL DEFAULT 0.00 COMMENT '试卷满分',
  `objective_score` decimal(8,2) NOT NULL DEFAULT 0.00 COMMENT '客观题得分',
  `subjective_score` decimal(8,2) NOT NULL DEFAULT 0.00 COMMENT '主观题得分',
  `total_score` decimal(8,2) NOT NULL DEFAULT 0.00 COMMENT '总得分',
  `passed` bit(1) NULL DEFAULT NULL COMMENT '是否及格；NULL 表示未出分',
  `status` tinyint NOT NULL DEFAULT 1 COMMENT '答卷状态（枚举 ExamAnswerStatusEnum）',
  `mark_status` tinyint NOT NULL DEFAULT 0 COMMENT '阅卷状态（枚举 ExamAnswerMarkStatusEnum）',
  `marker_user_id` bigint NULL DEFAULT NULL COMMENT '阅卷人用户编号',
  `mark_time` datetime NULL DEFAULT NULL COMMENT '阅卷完成时间',
  `score_published` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否已单份公布成绩',
  `user_ip` varchar(64) NULL DEFAULT '' COMMENT '开考时的用户 IP',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_tenant_examination_user_attempt` (`tenant_id`, `examination_id`, `user_id`, `attempt_index`) USING BTREE,
  KEY `idx_tenant_candidate_status` (`tenant_id`, `candidate_id`, `status`) USING BTREE,
  KEY `idx_tenant_status_deadline` (`tenant_id`, `status`, `deadline_time`) USING BTREE,
  KEY `idx_tenant_user_status` (`tenant_id`, `user_id`, `status`) USING BTREE,
  KEY `idx_tenant_submit_time` (`tenant_id`, `submit_time`) USING BTREE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '考生答卷';

-- ----------------------------
-- 答卷题目
-- ----------------------------
DROP TABLE IF EXISTS `exam_answer_question`;
CREATE TABLE `exam_answer_question` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  `answer_id` bigint NOT NULL COMMENT '答卷编号',
  `examination_id` bigint NOT NULL COMMENT '考试编号',
  `question_id` bigint NOT NULL COMMENT '试题编号',
  `section_key` varchar(32) NOT NULL DEFAULT 's1' COMMENT '所属大题标识',
  `question_type` tinyint NOT NULL COMMENT '题型（枚举 ExamQuestionTypeEnum）',
  `sort` int NOT NULL DEFAULT 0 COMMENT '显示顺序',
  `full_score` decimal(8,2) NOT NULL COMMENT '本题满分',
  `snapshot` text NOT NULL COMMENT '试题快照',
  `option_order` varchar(255) NULL DEFAULT '' COMMENT '选项的展示顺序；选项标识数组，例如 ["C","A","D","B"]',
  `user_answer` text NULL COMMENT '考生答案；未作答时为空数组；简答题的首个元素为文本，其余为附件地址',
  `flagged` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否标记疑难',
  `result` tinyint NOT NULL DEFAULT 0 COMMENT '判分结果（枚举 ExamAnswerResultEnum）',
  `auto_score` decimal(8,2) NOT NULL DEFAULT 0.00 COMMENT '自动判分',
  `final_score` decimal(8,2) NOT NULL DEFAULT 0.00 COMMENT '最终得分',
  `score_remark` varchar(500) NULL DEFAULT '' COMMENT '判分说明',
  `mark_status` tinyint NOT NULL DEFAULT 0 COMMENT '阅卷状态（枚举 ExamQuestionMarkStatusEnum）',
  `marker_user_id` bigint NULL DEFAULT NULL COMMENT '阅卷人用户编号',
  `mark_time` datetime NULL DEFAULT NULL COMMENT '阅卷时间',
  `mark_remark` varchar(500) NULL DEFAULT '' COMMENT '阅卷评语',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_tenant_answer_question` (`tenant_id`, `answer_id`, `question_id`) USING BTREE,
  KEY `idx_tenant_examination_question` (`tenant_id`, `examination_id`, `question_id`) USING BTREE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '答卷题目';

-- ----------------------------
-- 答卷事件
-- ----------------------------
DROP TABLE IF EXISTS `exam_answer_event`;
CREATE TABLE `exam_answer_event` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  `examination_id` bigint NOT NULL COMMENT '考试编号',
  `answer_id` bigint NOT NULL COMMENT '答卷编号',
  `event_type` tinyint NOT NULL COMMENT '事件类型（枚举 ExamEventTypeEnum）',
  `payload` text NULL COMMENT '事件载荷',
  `operator_user_id` bigint NULL DEFAULT NULL COMMENT '操作人用户编号，不是考生；NULL 表示由系统或考生触发',
  `user_ip` varchar(64) NULL DEFAULT '' COMMENT '用户 IP',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_tenant_answer_type` (`tenant_id`, `answer_id`, `event_type`) USING BTREE,
  KEY `idx_tenant_examination` (`tenant_id`, `examination_id`) USING BTREE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '答卷事件';

-- ----------------------------
-- 阅卷记录
-- ----------------------------
DROP TABLE IF EXISTS `exam_mark_record`;
CREATE TABLE `exam_mark_record` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  `examination_id` bigint NOT NULL COMMENT '考试编号',
  `answer_id` bigint NOT NULL COMMENT '答卷编号',
  `answer_question_id` bigint NOT NULL COMMENT '答卷题目编号',
  `question_id` bigint NOT NULL COMMENT '试题编号',
  `action_type` tinyint NOT NULL COMMENT '操作类型（枚举 ExamMarkActionTypeEnum）',
  `old_score` decimal(8,2) NULL DEFAULT NULL COMMENT '变更前得分',
  `new_score` decimal(8,2) NOT NULL COMMENT '变更后得分',
  `reason` varchar(500) NOT NULL DEFAULT '' COMMENT '评语或变更原因',
  `operator_user_id` bigint NULL DEFAULT NULL COMMENT '操作人用户编号；NULL 表示系统操作',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_tenant_answer` (`tenant_id`, `answer_id`) USING BTREE,
  KEY `idx_tenant_examination_question` (`tenant_id`, `examination_id`, `question_id`) USING BTREE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '阅卷记录';

-- ----------------------------
-- 刷题记录
-- ----------------------------
DROP TABLE IF EXISTS `exam_practice_record`;
CREATE TABLE `exam_practice_record` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  `user_id` bigint NOT NULL COMMENT '用户编号',
  `group_uuid` varchar(36) NOT NULL COMMENT '刷题分组 UUID；同一分组与用户、试题唯一',
  `mode` tinyint NOT NULL DEFAULT 1 COMMENT '刷题模式（枚举 ExamPracticeModeEnum）',
  `bank_id` bigint NOT NULL COMMENT '题库编号',
  `question_id` bigint NOT NULL COMMENT '试题编号',
  `question_type` tinyint NOT NULL COMMENT '题型（枚举 ExamQuestionTypeEnum）',
  `user_answer` text NULL COMMENT '作答内容',
  `result` tinyint NOT NULL DEFAULT 0 COMMENT '判分结果（枚举 ExamAnswerResultEnum）',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_tenant_user_group_question` (`tenant_id`, `user_id`, `group_uuid`, `question_id`) USING BTREE,
  KEY `idx_tenant_user_bank_mode` (`tenant_id`, `user_id`, `bank_id`, `mode`) USING BTREE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '刷题记录';

-- ----------------------------
-- 用户错题与收藏
-- ----------------------------
DROP TABLE IF EXISTS `exam_user_question`;
CREATE TABLE `exam_user_question` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  `user_id` bigint NOT NULL COMMENT '用户编号',
  `question_id` bigint NOT NULL COMMENT '试题编号',
  `bank_id` bigint NOT NULL COMMENT '题库编号',
  `question_type` tinyint NOT NULL COMMENT '题型（枚举 ExamQuestionTypeEnum）',
  `wrong` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否在错题本中',
  `wrong_count` int NOT NULL DEFAULT 0 COMMENT '累计答错次数',
  `right_streak` int NOT NULL DEFAULT 0 COMMENT '错题重练的连续答对次数',
  `last_wrong_time` datetime NULL DEFAULT NULL COMMENT '最近答错时间',
  `last_wrong_source_type` tinyint NULL DEFAULT NULL COMMENT '最近答错来源（枚举 ExamWrongSourceTypeEnum）',
  `last_wrong_source_id` bigint NULL DEFAULT NULL COMMENT '最近答错来源编号',
  `favorite` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否收藏',
  `favorite_time` datetime NULL DEFAULT NULL COMMENT '收藏时间',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_tenant_user_question` (`tenant_id`, `user_id`, `question_id`) USING BTREE,
  KEY `idx_tenant_user_wrong` (`tenant_id`, `user_id`, `wrong`, `bank_id`) USING BTREE,
  KEY `idx_tenant_question` (`tenant_id`, `question_id`) USING BTREE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '用户错题与收藏';

-- ----------------------------
-- 用户收藏
-- ----------------------------
DROP TABLE IF EXISTS `exam_user_favorite`;
CREATE TABLE `exam_user_favorite` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  `user_id` bigint NOT NULL COMMENT '用户编号',
  `biz_type` tinyint NOT NULL COMMENT '业务类型（枚举 ExamFavoriteBizTypeEnum）',
  `biz_id` bigint NOT NULL COMMENT '业务编号；考试编号或题库编号',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_tenant_user_biz` (`tenant_id`, `user_id`, `biz_type`, `biz_id`) USING BTREE,
  KEY `idx_tenant_biz` (`tenant_id`, `biz_type`, `biz_id`) USING BTREE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '用户收藏';

-- ----------------------------
-- 电子证书模板
-- ----------------------------
DROP TABLE IF EXISTS `exam_certificate_template`;
CREATE TABLE `exam_certificate_template` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '模板编号',
  `name` varchar(64) NOT NULL COMMENT '模板名称',
  `organization_name` varchar(128) NOT NULL DEFAULT '' COMMENT '发证机构名称',
  `background_key` varchar(32) NOT NULL COMMENT '底图标识（枚举 ExamCertificateBackgroundEnum）',
  `seal_url` varchar(512) NULL DEFAULT '' COMMENT '印章图片地址',
  `no_prefix` varchar(32) NOT NULL DEFAULT 'CERT' COMMENT '证书编号前缀；例如 SAFE2026',
  `valid_days` int NOT NULL DEFAULT 0 COMMENT '有效天数，单位：天；0 表示永久有效',
  `status` tinyint NOT NULL DEFAULT 0 COMMENT '状态（枚举 CommonStatusEnum）',
  `remark` varchar(255) NULL DEFAULT '' COMMENT '备注',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_tenant_status` (`tenant_id`, `status`) USING BTREE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '电子证书模板';

-- ----------------------------
-- 电子证书
-- ----------------------------
DROP TABLE IF EXISTS `exam_certificate`;
CREATE TABLE `exam_certificate` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
  `certificate_no` varchar(64) NOT NULL COMMENT '证书编号；唯一；格式：前缀 + yyyyMMdd + 6 位自增序号',
  `template_id` bigint NOT NULL COMMENT '证书模板编号',
  `examination_id` bigint NOT NULL COMMENT '考试编号',
  `answer_id` bigint NOT NULL COMMENT '答卷编号',
  `user_id` bigint NOT NULL COMMENT '持证人用户编号',
  `dept_id` bigint NULL DEFAULT NULL COMMENT '颁发时的持证人部门编号；保留原因：证书留档，不随调岗变化',
  `user_name` varchar(64) NOT NULL COMMENT '颁发时的持证人姓名；保留原因：证书留档，不随改名变化',
  `exam_name` varchar(128) NOT NULL COMMENT '考试名称',
  `final_score` decimal(8,2) NOT NULL COMMENT '获证成绩',
  `template_snapshot` text NOT NULL COMMENT '证书模板快照',
  `issue_type` tinyint NOT NULL DEFAULT 1 COMMENT '颁发方式（枚举 ExamCertificateIssueTypeEnum）',
  `issue_time` datetime NOT NULL COMMENT '颁发时间',
  `expire_time` datetime NULL DEFAULT NULL COMMENT '到期时间；NULL 表示永久有效',
  `status` tinyint NOT NULL DEFAULT 1 COMMENT '证书状态（枚举 ExamCertificateStatusEnum）',
  `revoke_reason` varchar(255) NULL DEFAULT '' COMMENT '最近一次吊销原因',
  `revoke_time` datetime NULL DEFAULT NULL COMMENT '最近一次吊销时间',
  `creator` varchar(64) NULL DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) NULL DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `tenant_id` bigint NOT NULL DEFAULT 0 COMMENT '租户编号',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_tenant_certificate_no` (`tenant_id`, `certificate_no`) USING BTREE,
  KEY `idx_tenant_examination_user` (`tenant_id`, `examination_id`, `user_id`) USING BTREE,
  KEY `idx_tenant_user_status` (`tenant_id`, `user_id`, `status`) USING BTREE,
  KEY `idx_tenant_template` (`tenant_id`, `template_id`) USING BTREE,
  KEY `idx_tenant_status_issue_time` (`tenant_id`, `status`, `issue_time`) USING BTREE,
  KEY `idx_tenant_status_expire_time` (`tenant_id`, `status`, `expire_time`) USING BTREE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '电子证书';

-- ----------------------------
-- 菜单（编号段 26000 ~ 26199）
-- ----------------------------
INSERT INTO `system_menu` (`id`, `name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`, `status`, `visible`, `keep_alive`, `always_show`, `creator`, `updater`) VALUES
(26000, 'EXAM 在线考试', '', 1, 355, 0, '/exam', 'ep:reading', NULL, 'ExamRoot', 0, b'1', b'1', b'1', '1', '1'),
(26001, 'EXAM 首页', '', 2, 1, 26000, 'home', 'ep:home-filled', 'exam/home/index', 'ExamHome', 0, b'1', b'1', b'1', '1', '1'),
(26010, '题库与试题', '', 1, 10, 26000, 'question', 'ep:collection', NULL, 'ExamQuestionDir', 0, b'1', b'1', b'1', '1', '1'),
(26011, '分类管理', '', 2, 1, 26010, 'category', 'ep:folder', 'exam/category/index', 'ExamCategory', 0, b'1', b'1', b'1', '1', '1'),
(26012, '题库管理', '', 2, 2, 26010, 'bank', 'ep:files', 'exam/bank/index', 'ExamBank', 0, b'1', b'1', b'1', '1', '1'),
(26013, '试题管理', '', 2, 3, 26010, 'question', 'ep:document', 'exam/question/index', 'ExamQuestion', 0, b'1', b'1', b'1', '1', '1'),
(26014, '参考资料', '', 2, 4, 26010, 'document', 'ep:notebook', 'exam/document/index', 'ExamDocument', 0, b'1', b'1', b'1', '1', '1'),
(26030, '试卷与考务', '', 1, 20, 26000, 'manage', 'ep:calendar', NULL, 'ExamManageDir', 0, b'1', b'1', b'1', '1', '1'),
(26031, '试卷管理', '', 2, 1, 26030, 'paper', 'ep:tickets', 'exam/paper/index', 'ExamPaper', 0, b'1', b'1', b'1', '1', '1'),
(26032, '考试管理', '', 2, 2, 26030, 'examination', 'ep:timer', 'exam/examination/index', 'ExamExamination', 0, b'1', b'1', b'1', '1', '1'),
(26033, '阅卷工作台', '', 2, 3, 26030, 'mark', 'ep:edit-pen', 'exam/mark/index', 'ExamMarkWorkbench', 0, b'1', b'1', b'1', '1', '1'),
(26034, '成绩查询', '', 2, 4, 26030, 'score', 'ep:data-analysis', 'exam/score/index', 'ExamScore', 0, b'1', b'1', b'1', '1', '1'),
(26050, '证书管理', '', 1, 30, 26000, 'certificate', 'ep:medal', NULL, 'ExamCertDir', 0, b'1', b'1', b'1', '1', '1'),
(26051, '证书模板', '', 2, 1, 26050, 'template', 'ep:postcard', 'exam/certificate/template/index', 'ExamCertificateTemplate', 0, b'1', b'1', b'1', '1', '1'),
(26052, '证书记录', '', 2, 2, 26050, 'record', 'ep:trophy', 'exam/certificate/record/index', 'ExamCertificate', 0, b'1', b'1', b'1', '1', '1'),
(26070, '考试中心', '', 1, 40, 26000, 'portal', 'ep:user', NULL, 'ExamPortal', 0, b'1', b'1', b'1', '1', '1'),
(26071, '我的考试', 'exam:portal-exam:query', 2, 1, 26070, 'exam', 'ep:alarm-clock', 'exam/portal/exam/index', 'ExamPortalExam', 0, b'1', b'1', b'1', '1', '1'),
(26072, '我的练习', 'exam:portal-practice:query', 2, 2, 26070, 'practice', 'ep:notebook', 'exam/portal/practice/index', 'ExamPortalPractice', 0, b'1', b'1', b'1', '1', '1'),
(26074, '我的题本', 'exam:portal-user-question:query', 2, 3, 26070, 'user-question', 'ep:collection-tag', 'exam/portal/user-question/index', 'ExamPortalUserQuestion', 0, b'1', b'1', b'1', '1', '1'),
(26073, '我的证书', 'exam:portal-certificate:query', 2, 4, 26070, 'certificate', 'ep:stamp', 'exam/portal/certificate/index', 'ExamPortalCertificate', 0, b'1', b'1', b'1', '1', '1'),
(26075, '我的收藏', 'exam:portal-favorite:query', 2, 5, 26070, 'favorite', 'ep:star', 'exam/portal/favorite/index', 'ExamPortalFavorite', 0, b'1', b'1', b'1', '1', '1'),
(26100, '首页查询', 'exam:home:query', 3, 1, 26001, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26101, '分类查询', 'exam:category:query', 3, 1, 26011, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26102, '分类新增', 'exam:category:create', 3, 2, 26011, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26103, '分类更新', 'exam:category:update', 3, 3, 26011, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26104, '分类删除', 'exam:category:delete', 3, 4, 26011, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26105, '题库查询', 'exam:bank:query', 3, 1, 26012, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26106, '题库新增', 'exam:bank:create', 3, 2, 26012, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26107, '题库更新', 'exam:bank:update', 3, 3, 26012, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26108, '题库删除', 'exam:bank:delete', 3, 4, 26012, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26110, '题库导出', 'exam:bank:export', 3, 6, 26012, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26111, '试题查询', 'exam:question:query', 3, 1, 26013, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26112, '试题新增', 'exam:question:create', 3, 2, 26013, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26113, '试题更新', 'exam:question:update', 3, 3, 26013, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26114, '试题删除', 'exam:question:delete', 3, 4, 26013, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26115, '试题导入', 'exam:question:import', 3, 5, 26013, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26116, '试题导出', 'exam:question:export', 3, 6, 26013, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26117, '试卷查询', 'exam:paper:query', 3, 1, 26031, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26118, '试卷新增', 'exam:paper:create', 3, 2, 26031, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26119, '试卷更新', 'exam:paper:update', 3, 3, 26031, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26120, '试卷删除', 'exam:paper:delete', 3, 4, 26031, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26121, '试卷发布', 'exam:paper:publish', 3, 5, 26031, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26122, '试卷复制', 'exam:paper:copy', 3, 6, 26031, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26123, '试卷打印', 'exam:paper:print', 3, 7, 26031, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26124, '考试查询', 'exam:examination:query', 3, 1, 26032, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26125, '考试新增', 'exam:examination:create', 3, 2, 26032, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26126, '考试更新', 'exam:examination:update', 3, 3, 26032, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26127, '考试删除', 'exam:examination:delete', 3, 4, 26032, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26128, '考试发布', 'exam:examination:publish', 3, 5, 26032, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26129, '考试监考', 'exam:examination:monitor', 3, 6, 26032, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26130, '考试勘误', 'exam:examination:correct', 3, 7, 26032, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26131, '考试导出', 'exam:examination:export', 3, 8, 26032, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26132, '阅卷工作台查询', 'exam:mark:query', 3, 1, 26033, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26133, '阅卷工作台查询全部', 'exam:mark:query-all', 3, 2, 26033, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26134, '阅卷工作台打分', 'exam:mark:score', 3, 3, 26033, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26135, '阅卷工作台调分', 'exam:mark:adjust', 3, 4, 26033, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26136, '证书模板查询', 'exam:certificate-template:query', 3, 1, 26051, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26137, '证书模板新增', 'exam:certificate-template:create', 3, 2, 26051, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26138, '证书模板更新', 'exam:certificate-template:update', 3, 3, 26051, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26139, '证书模板删除', 'exam:certificate-template:delete', 3, 4, 26051, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26140, '证书记录查询', 'exam:certificate:query', 3, 1, 26052, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26141, '证书记录颁发', 'exam:certificate:issue', 3, 2, 26052, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26142, '证书记录吊销', 'exam:certificate:revoke', 3, 3, 26052, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26144, '证书记录下载', 'exam:certificate:download', 3, 5, 26052, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26145, '证书记录导出', 'exam:certificate:export', 3, 6, 26052, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26146, '成绩查询', 'exam:score:query', 3, 1, 26034, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26147, '成绩导出', 'exam:score:export', 3, 2, 26034, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26149, '参考资料查询', 'exam:bank-document:query', 3, 1, 26014, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26150, '参考资料新增', 'exam:bank-document:create', 3, 2, 26014, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26151, '参考资料更新', 'exam:bank-document:update', 3, 3, 26014, '', '', '', '', 0, b'1', b'1', b'1', '1', '1'),
(26152, '参考资料删除', 'exam:bank-document:delete', 3, 4, 26014, '', '', '', '', 0, b'1', b'1', b'1', '1', '1');

-- ----------------------------
-- 字典（类型编号段 26001 ~ 26016，数据编号段 26001 ~ 26061）
-- ----------------------------
INSERT INTO `system_dict_type` (`id`, `name`, `type`, `status`, `remark`, `creator`, `updater`) VALUES
(26001, 'EXAM 试题题型', 'exam_question_type', 0, '', '1', '1'),
(26002, 'EXAM 试题难度', 'exam_question_difficulty', 0, '', '1', '1'),
(26003, 'EXAM 考核结果', 'exam_pass_status', 0, '', '1', '1'),
(26004, 'EXAM 证书颁发方式', 'exam_certificate_issue_type', 0, '', '1', '1'),
(26005, 'EXAM 证书状态', 'exam_certificate_status', 0, '', '1', '1'),
(26006, 'EXAM 分类类型', 'exam_category_type', 0, '', '1', '1'),
(26007, 'EXAM 组卷模式', 'exam_paper_mode', 0, '', '1', '1'),
(26008, 'EXAM 试卷状态', 'exam_paper_status', 0, '', '1', '1'),
(26009, 'EXAM 考试展示状态', 'exam_display_status', 0, '', '1', '1'),
(26010, 'EXAM 答卷状态', 'exam_answer_status', 0, '', '1', '1'),
(26011, 'EXAM 答卷阅卷状态', 'exam_answer_mark_status', 0, '', '1', '1'),
(26012, 'EXAM 判分结果', 'exam_answer_result', 0, '', '1', '1'),
(26013, 'EXAM 交卷方式', 'exam_submit_type', 0, '', '1', '1'),
(26014, 'EXAM 考试事件类型', 'exam_event_type', 0, '', '1', '1'),
(26015, 'EXAM 考试中心考试状态', 'exam_portal_exam_status', 0, '', '1', '1'),
(26016, 'EXAM 改分类型', 'exam_mark_action_type', 0, '', '1', '1');

INSERT INTO `system_dict_data` (`id`, `sort`, `label`, `value`, `dict_type`, `status`, `color_type`, `css_class`, `remark`, `creator`, `updater`) VALUES
(26001, 1, '单选题', '1', 'exam_question_type', 0, 'primary', '', '', '1', '1'),
(26002, 2, '多选题', '2', 'exam_question_type', 0, 'success', '', '', '1', '1'),
(26003, 3, '判断题', '3', 'exam_question_type', 0, 'warning', '', '', '1', '1'),
(26004, 4, '填空题', '4', 'exam_question_type', 0, 'info', '', '', '1', '1'),
(26005, 5, '简答题', '5', 'exam_question_type', 0, 'danger', '', '', '1', '1'),
(26006, 1, '简单', '1', 'exam_question_difficulty', 0, 'success', '', '', '1', '1'),
(26007, 2, '中等', '2', 'exam_question_difficulty', 0, 'warning', '', '', '1', '1'),
(26008, 3, '困难', '3', 'exam_question_difficulty', 0, 'danger', '', '', '1', '1'),
(26009, 1, '待出分', '0', 'exam_pass_status', 0, 'info', '', '', '1', '1'),
(26010, 2, '及格', '1', 'exam_pass_status', 0, 'success', '', '', '1', '1'),
(26011, 3, '不及格', '2', 'exam_pass_status', 0, 'danger', '', '', '1', '1'),
(26012, 4, '违纪', '3', 'exam_pass_status', 0, 'danger', '', '', '1', '1'),
(26013, 1, '自动颁证', '1', 'exam_certificate_issue_type', 0, 'primary', '', '', '1', '1'),
(26014, 2, '手动颁证', '2', 'exam_certificate_issue_type', 0, 'warning', '', '', '1', '1'),
(26015, 1, '生效', '1', 'exam_certificate_status', 0, 'success', '', '', '1', '1'),
(26016, 2, '已吊销', '2', 'exam_certificate_status', 0, 'danger', '', '', '1', '1'),
(26017, 1, '题库分类', '1', 'exam_category_type', 0, '', '', '', '1', '1'),
(26018, 2, '试卷分类', '2', 'exam_category_type', 0, '', '', '', '1', '1'),
(26019, 3, '考试分类', '3', 'exam_category_type', 0, '', '', '', '1', '1'),
(26020, 4, '知识点', '4', 'exam_category_type', 0, '', '', '', '1', '1'),
(26021, 1, '固定卷', '1', 'exam_paper_mode', 0, 'primary', '', '', '1', '1'),
(26022, 2, '随机卷', '2', 'exam_paper_mode', 0, 'warning', '', '', '1', '1'),
(26023, 3, '混合卷', '3', 'exam_paper_mode', 0, 'success', '', '', '1', '1'),
(26024, 1, '草稿', '0', 'exam_paper_status', 0, 'info', '', '', '1', '1'),
(26025, 2, '已发布', '1', 'exam_paper_status', 0, 'success', '', '', '1', '1'),
(26026, 3, '已停用', '2', 'exam_paper_status', 0, 'danger', '', '', '1', '1'),
(26027, 1, '草稿', '1', 'exam_display_status', 0, 'info', '', '', '1', '1'),
(26028, 2, '未开始', '2', 'exam_display_status', 0, 'warning', '', '', '1', '1'),
(26029, 3, '进行中', '3', 'exam_display_status', 0, 'success', '', '', '1', '1'),
(26030, 4, '已结束', '4', 'exam_display_status', 0, 'primary', '', '', '1', '1'),
(26031, 5, '已归档', '5', 'exam_display_status', 0, 'info', '', '', '1', '1'),
(26032, 1, '答题中', '1', 'exam_answer_status', 0, 'primary', '', '', '1', '1'),
(26033, 2, '待阅卷', '3', 'exam_answer_status', 0, 'warning', '', '', '1', '1'),
(26034, 3, '已完成', '4', 'exam_answer_status', 0, 'success', '', '', '1', '1'),
(26035, 4, '已作废', '5', 'exam_answer_status', 0, 'danger', '', '', '1', '1'),
(26036, 1, '无需人工', '0', 'exam_answer_mark_status', 0, 'info', '', '', '1', '1'),
(26037, 2, '待阅卷', '1', 'exam_answer_mark_status', 0, 'warning', '', '', '1', '1'),
(26038, 3, '已完成', '2', 'exam_answer_mark_status', 0, 'success', '', '', '1', '1'),
(26039, 1, '未判', '0', 'exam_answer_result', 0, 'info', '', '', '1', '1'),
(26040, 2, '正确', '1', 'exam_answer_result', 0, 'success', '', '', '1', '1'),
(26041, 3, '部分正确', '2', 'exam_answer_result', 0, 'warning', '', '', '1', '1'),
(26042, 4, '错误', '3', 'exam_answer_result', 0, 'danger', '', '', '1', '1'),
(26043, 1, '主动交卷', '1', 'exam_submit_type', 0, 'success', '', '', '1', '1'),
(26044, 2, '超时自动收卷', '2', 'exam_submit_type', 0, 'warning', '', '', '1', '1'),
(26045, 3, '切屏强收', '3', 'exam_submit_type', 0, 'danger', '', '', '1', '1'),
(26046, 4, '监考强收', '4', 'exam_submit_type', 0, 'danger', '', '', '1', '1'),
(26047, 1, '切屏', '1', 'exam_event_type', 0, 'warning', '', '', '1', '1'),
(26048, 2, '监考警告', '11', 'exam_event_type', 0, 'danger', '', '', '1', '1'),
(26049, 3, '监考补时', '12', 'exam_event_type', 0, 'success', '', '', '1', '1'),
(26050, 4, '监考强收', '13', 'exam_event_type', 0, 'danger', '', '', '1', '1'),
(26051, 5, '违纪作废', '14', 'exam_event_type', 0, 'danger', '', '', '1', '1'),
(26052, 1, '进行中', '1', 'exam_portal_exam_status', 0, 'danger', '', '', '1', '1'),
(26053, 2, '未开始', '2', 'exam_portal_exam_status', 0, 'info', '', '', '1', '1'),
(26054, 3, '已结束', '3', 'exam_portal_exam_status', 0, 'info', '', '', '1', '1'),
(26055, 4, '待出分', '4', 'exam_portal_exam_status', 0, 'warning', '', '', '1', '1'),
(26056, 5, '待考', '5', 'exam_portal_exam_status', 0, 'primary', '', '', '1', '1'),
(26057, 6, '可补考', '6', 'exam_portal_exam_status', 0, 'warning', '', '', '1', '1'),
(26058, 7, '已完成', '7', 'exam_portal_exam_status', 0, 'success', '', '', '1', '1'),
(26059, 1, '人工调分', '2', 'exam_mark_action_type', 0, 'warning', '', '', '1', '1'),
(26060, 2, '勘误批量重判', '3', 'exam_mark_action_type', 0, 'danger', '', '', '1', '1'),
(26061, 3, '退回重阅', '4', 'exam_mark_action_type', 0, 'info', '', '', '1', '1');

-- ----------------------------
-- 定时任务：超时自动收卷、考后公布成绩并颁发证书
-- 状态为暂停；请在「基础设施 -> 定时任务」中先点击「开启」，再点击「同步」注册到 Quartz
-- ----------------------------
INSERT INTO `infra_job` (`name`, `status`, `handler_name`, `handler_param`, `cron_expression`, `retry_count`, `retry_interval`, `monitor_timeout`, `creator`, `updater`) VALUES
('EXAM 自动收卷 Job', 2, 'examAnswerAutoSubmitJob', '', '0 * * * * ?', 0, 0, 0, '1', '1');

-- ----------------------------
-- 参数配置：错题重练连对多少次后移出错题，范围 1 ~ 20；可选，未配置或配置不合法时默认 3
-- ----------------------------
INSERT INTO `infra_config` (`category`, `type`, `name`, `config_key`, `value`, `visible`, `remark`, `creator`, `updater`) VALUES
('exam', 2, 'EXAM 错题移出的连对次数', 'exam.practice.wrong.remove.streak', '3', b'0', '错题重练连对多少次后移出错题，范围 1 ~ 20', '1', '1');

SET FOREIGN_KEY_CHECKS = 1;
