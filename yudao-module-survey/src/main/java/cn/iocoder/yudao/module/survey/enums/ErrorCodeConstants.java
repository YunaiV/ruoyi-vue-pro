package cn.iocoder.yudao.module.survey.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * Survey 错误码枚举类
 * <p>
 * survey 系统，使用 1-061-000-000 段
 *
 * @author 芋道源码
 */
public interface ErrorCodeConstants {

    // ========== 分组 1-061-001-000 ==========
    ErrorCode GROUP_NOT_EXISTS = new ErrorCode(1_061_001_000, "分组不存在");
    ErrorCode GROUP_NAME_DUPLICATE = new ErrorCode(1_061_001_001, "同级下已存在该名字的分组");
    ErrorCode GROUP_PARENT_IS_CHILD = new ErrorCode(1_061_001_002, "不能将下级分组设为上级分组");
    ErrorCode GROUP_DELETE_FAIL_HAS_CHILDREN = new ErrorCode(1_061_001_003, "请先删除下级分组");
    ErrorCode GROUP_PARENT_ERROR = new ErrorCode(1_061_001_004, "不能将自己设为上级分组");

    // ========== 问卷 1-061-002-000 ==========
    ErrorCode SURVEY_NOT_EXISTS = new ErrorCode(1_061_002_000, "问卷不存在");
    ErrorCode SURVEY_NO_PERMISSION = new ErrorCode(1_061_002_001, "您没有该问卷的操作权限");
    ErrorCode SURVEY_STATUS_ERROR = new ErrorCode(1_061_002_002, "问卷状态已变化，请刷新后重试");
    ErrorCode SURVEY_DELETE_FAIL_COLLECTING = new ErrorCode(1_061_002_003, "问卷正在收集中，请先暂停");
    ErrorCode SURVEY_NOT_PUBLISHED = new ErrorCode(1_061_002_004, "问卷尚未发布");
    ErrorCode SURVEY_ANONYMOUS_LOCKED = new ErrorCode(1_061_002_005, "已有答卷，匿名设置不能再修改");
    ErrorCode SURVEY_PUBLISH_CHECK_FAIL = new ErrorCode(1_061_002_007, "发布检查未通过：{}");
    ErrorCode SURVEY_PUBLISH_NEED_CONFIRM = new ErrorCode(1_061_002_008, "发布检查存在提醒，请确认后再发布");
    ErrorCode SURVEY_PURGE_TITLE_NOT_MATCH = new ErrorCode(1_061_002_009, "输入的问卷标题不一致");
    ErrorCode SURVEY_CONTENT_INVALID = new ErrorCode(1_061_002_010, "问卷内容不合法：{}");
    ErrorCode SURVEY_CONTENT_TOO_LARGE = new ErrorCode(1_061_002_011, "问卷内容超出上限：{}");
    ErrorCode SURVEY_CODE_GENERATE_FAIL = new ErrorCode(1_061_002_012, "问卷短码生成失败，请重试");
    ErrorCode SURVEY_TRANSFER_SELF = new ErrorCode(1_061_002_013, "不能转交给当前负责人");
    ErrorCode SURVEY_NOT_IN_RECYCLE = new ErrorCode(1_061_002_014, "问卷不在回收站");
    ErrorCode SURVEY_OWNER_USER_INVALID = new ErrorCode(1_061_002_015, "接收人不存在或已停用");
    ErrorCode SURVEY_ANONYMOUS_COLLECTING = new ErrorCode(1_061_002_016, "收集中的问卷不能修改匿名设置，请先暂停");
    ErrorCode SURVEY_ANONYMOUS_NOT_PUBLISHED = new ErrorCode(1_061_002_017, "匿名设置已修改，请重新发布后再开始收集");
    ErrorCode SURVEY_NO_UNPUBLISHED_CHANGE = new ErrorCode(1_061_002_018, "当前草稿已发布，没有未发布的修改");

    // ========== 版本 1-061-003-000 ==========
    ErrorCode VERSION_NOT_EXISTS = new ErrorCode(1_061_003_000, "问卷版本不存在");

    // ========== 协作者 1-061-004-000 ==========
    ErrorCode COLLABORATOR_NOT_EXISTS = new ErrorCode(1_061_004_000, "协作者不存在");
    ErrorCode COLLABORATOR_USER_IS_OWNER = new ErrorCode(1_061_004_001, "负责人无需添加为协作者");
    ErrorCode COLLABORATOR_EXISTS = new ErrorCode(1_061_004_002, "{}已是协作者");
    ErrorCode COLLABORATOR_PERMISSION_EMPTY = new ErrorCode(1_061_004_003, "编辑权限与数据权限至少选择一项");

    // ========== 投放设置 1-061-005-000 ==========
    ErrorCode SETTING_INVALID = new ErrorCode(1_061_005_001, "投放设置不合法：{}");
    ErrorCode SETTING_PASSWORD_REQUIRED = new ErrorCode(1_061_005_002, "密码访问需要设置访问密码");
    ErrorCode SETTING_LIMIT_REQUIRED = new ErrorCode(1_061_005_003, "当前访问模式需要设置每人限填次数");
    ErrorCode SETTING_ANONYMOUS_NOT_ALLOWED = new ErrorCode(1_061_005_004, "匿名问卷不支持{}");
    ErrorCode SETTING_MAX_RECORD_COUNT_TOO_SMALL = new ErrorCode(1_061_005_005, "回收上限不能小于已回收数量（{}）");
    ErrorCode EVALUATION_INVALID = new ErrorCode(1_061_005_006, "测评设置不合法：{}");
    ErrorCode SETTING_MAX_RECORD_COUNT_LESS_THAN_COLLECTED = new ErrorCode(1_061_005_007, "回收上限不能小于已回收数量");

    // ========== 名额 1-061-006-000 ==========
    ErrorCode QUOTA_NOT_EXISTS = new ErrorCode(1_061_006_000, "名额不存在");
    ErrorCode QUOTA_LIMIT_LESS_THAN_USED = new ErrorCode(1_061_006_001, "名额不能小于已占用数量（{}）");
    ErrorCode QUOTA_EXISTS = new ErrorCode(1_061_006_002, "该选项或时段已设置名额");
    ErrorCode QUOTA_USED_CANNOT_DELETE = new ErrorCode(1_061_006_003, "名额已被占用，不能删除");
    ErrorCode QUOTA_FULL = new ErrorCode(1_061_006_004, "第 {} 题「{}」名额已满，请重新选择");
    ErrorCode QUOTA_RECONCILE_NOT_PAUSED = new ErrorCode(1_061_006_005, "请先暂停收集，再校准名额");
    ErrorCode QUOTA_BOOKING_SLOT_EXCEEDED = new ErrorCode(1_061_006_006, "单题最多生成 {} 个预约时段");
    ErrorCode QUOTA_QUESTION_INVALID = new ErrorCode(1_061_006_007, "题目不支持设置名额");
    ErrorCode BOOKING_SLOT_EXPIRED = new ErrorCode(1_061_006_008, "第 {} 题所选时段已截止预约，请重新选择");
    ErrorCode QUOTA_BOOKING_REQUEST_EXCEEDED = new ErrorCode(1_061_006_009, "单次最多生成 {} 个预约时段，请缩短日期范围");
    ErrorCode QUOTA_LIMIT_TOO_SMALL = new ErrorCode(1_061_006_010, "名额不能小于已占用数量");

    // ========== 填报对象 1-061-007-000 ==========
    ErrorCode TARGET_NOT_EXISTS = new ErrorCode(1_061_007_000, "填报对象不存在");
    ErrorCode TARGET_KEY_DUPLICATE = new ErrorCode(1_061_007_001, "凭证已存在：{}");
    ErrorCode TARGET_IMPORT_EMPTY = new ErrorCode(1_061_007_002, "导入数据为空");
    ErrorCode TARGET_KEY_INVALID = new ErrorCode(1_061_007_003, "凭证格式不正确：{}");
    ErrorCode TARGET_ANONYMOUS_NOT_ALLOWED = new ErrorCode(1_061_007_004, "匿名问卷不支持{}");
    ErrorCode TARGET_REMIND_EMPTY = new ErrorCode(1_061_007_005, "没有可催填的对象");
    ErrorCode TARGET_NAME_REQUIRED = new ErrorCode(1_061_007_006, "已开启姓名核对，请填写姓名");
    ErrorCode TARGET_REMIND_FREQUENT = new ErrorCode(1_061_007_007, "十分钟内已催填过，请稍后再试");
    ErrorCode TARGET_RESTORE_LIMIT_EXCEEDED = new ErrorCode(1_061_007_008, "填报对象已达到每人限填次数，不能恢复");
    ErrorCode TARGET_TOO_MANY = new ErrorCode(1_061_007_009, "单次最多处理 {} 个填报对象");
    ErrorCode TARGET_INITIAL_VALUES_INVALID = new ErrorCode(1_061_007_010, "专属预填值不合法：{}");
    ErrorCode TARGET_EMAIL_INVALID = new ErrorCode(1_061_007_011, "邮箱格式不正确：{}");

    // ========== Webhook 1-061-008-000 ==========
    ErrorCode WEBHOOK_NOT_EXISTS = new ErrorCode(1_061_008_000, "Webhook 不存在");
    ErrorCode WEBHOOK_URL_INVALID = new ErrorCode(1_061_008_001, "推送地址不合法：{}");
    ErrorCode WEBHOOK_URL_FORBIDDEN = new ErrorCode(1_061_008_002, "不允许访问内网或保留地址");
    ErrorCode WEBHOOK_LOG_NOT_EXISTS = new ErrorCode(1_061_008_003, "投递记录不存在");
    ErrorCode WEBHOOK_LOG_SENDING = new ErrorCode(1_061_008_004, "投递正在进行中");
    ErrorCode WEBHOOK_EXCEEDED = new ErrorCode(1_061_008_005, "最多配置 {} 个 Webhook");
    ErrorCode WEBHOOK_LOG_RECORD_DELETED = new ErrorCode(1_061_008_006, "答卷已删除，不能重新推送");
    ErrorCode WEBHOOK_LOG_SUCCESS = new ErrorCode(1_061_008_007, "投递已成功，不能重新推送");
    ErrorCode WEBHOOK_LOG_PRESET_CHANGED = new ErrorCode(1_061_008_008, "订阅的渠道预设已变更，不能重新推送");

    // ========== 答卷 1-061-009-000 ==========
    ErrorCode RECORD_NOT_EXISTS = new ErrorCode(1_061_009_000, "答卷不存在");
    ErrorCode RECORD_REVISION_CONFLICT = new ErrorCode(1_061_009_001, "答卷已被修改，请刷新后重试");
    ErrorCode RECORD_SCREENED_CANNOT_RESTORE = new ErrorCode(1_061_009_002, "甄别淘汰的答卷不能恢复");
    ErrorCode RECORD_RESTORE_TOTAL_FULL = new ErrorCode(1_061_009_003, "已达到回收上限，不能恢复");
    ErrorCode RECORD_FILTER_INVALID = new ErrorCode(1_061_009_004, "筛选条件不合法：{}");
    ErrorCode RECORD_ANONYMOUS_FORBIDDEN = new ErrorCode(1_061_009_005, "匿名问卷不支持按答卷查看文本");
    ErrorCode MOCK_NOT_PUBLISHED = new ErrorCode(1_061_009_006, "请先发布问卷，再生成模拟答卷");

    // ========== 统计 1-061-010-000 ==========
    ErrorCode STATISTICS_QUESTION_INVALID = new ErrorCode(1_061_010_000, "题目不支持统计：{}");
    ErrorCode STATISTICS_CROSS_INVALID = new ErrorCode(1_061_010_001, "交叉分析条件不合法：{}");
    ErrorCode STATISTICS_CROSS_TOO_LARGE = new ErrorCode(1_061_010_002, "交叉分析结果过大，请减少题目或选项");
    ErrorCode STATISTICS_CROSS_SAMPLE_EXCEEDED = new ErrorCode(1_061_010_003, "有效答卷超过 {} 份，暂不支持交叉分析");
    ErrorCode STATISTICS_TREND_INVALID = new ErrorCode(1_061_010_004, "趋势查询条件不合法：{}");
    ErrorCode STATISTICS_TIMEOUT = new ErrorCode(1_061_010_005, "统计超时，请减少题目后重试");

    // ========== 模板 1-061-011-000 ==========
    ErrorCode TEMPLATE_NOT_EXISTS = new ErrorCode(1_061_011_000, "模板不存在");
    ErrorCode TEMPLATE_PRESET_READONLY = new ErrorCode(1_061_011_001, "平台预置模板不能修改");
    ErrorCode TEMPLATE_DISABLED = new ErrorCode(1_061_011_002, "模板已停用");
    ErrorCode TEMPLATE_CONTENT_INVALID = new ErrorCode(1_061_011_003, "模板内容不合法：{}");
    ErrorCode TEMPLATE_NO_PERMISSION = new ErrorCode(1_061_011_004, "您没有该模板的操作权限");

    // ========== 全局设置 1-061-012-000 ==========
    ErrorCode CONFIG_INVALID = new ErrorCode(1_061_012_000, "全局设置不合法：{}");

    // ========== 公开填报 1-061-013-000 ==========
    ErrorCode PUBLIC_CODE_INVALID = new ErrorCode(1_061_013_000, "链接无效或已失效");
    ErrorCode PUBLIC_NOT_OPEN = new ErrorCode(1_061_013_001, "{}");
    ErrorCode PUBLIC_PASSWORD_ERROR = new ErrorCode(1_061_013_002, "访问密码不正确");
    ErrorCode PUBLIC_PASSWORD_CHANGED = new ErrorCode(1_061_013_003, "访问密码已更改，请重新输入");
    ErrorCode PUBLIC_IDENTITY_INVALID = new ErrorCode(1_061_013_004, "身份信息不匹配，请核对后重试");
    ErrorCode PUBLIC_VERSION_OUTDATED = new ErrorCode(1_061_013_005, "问卷已更新，请刷新后重新填写");
    ErrorCode PUBLIC_LIMIT_EXCEEDED = new ErrorCode(1_061_013_006, "您已提交过，不能重复填写");
    ErrorCode PUBLIC_IP_LIMIT_EXCEEDED = new ErrorCode(1_061_013_007, "提交过于频繁，请稍后再试");
    ErrorCode PUBLIC_CAPTCHA_ERROR = new ErrorCode(1_061_013_008, "滑块验证失败，请重试");
    ErrorCode PUBLIC_SMS_LIMIT_EXCEEDED = new ErrorCode(1_061_013_009, "验证码发送过于频繁，请稍后再试");
    ErrorCode ANSWER_INVALID = new ErrorCode(1_061_013_010, "{}");
    ErrorCode RECORD_TOTAL_FULL = new ErrorCode(1_061_013_011, "问卷已达到回收上限");
    ErrorCode PUBLIC_UPLOAD_INVALID = new ErrorCode(1_061_013_012, "文件不符合要求：{}");
    ErrorCode PUBLIC_UPLOAD_EXCEEDED = new ErrorCode(1_061_013_013, "该问卷今日上传容量已用完");
    ErrorCode INTERNAL_NOT_TARGET = new ErrorCode(1_061_013_014, "您不在该问卷的填报范围内");
    ErrorCode PUBLIC_RATE_LIMITED = new ErrorCode(1_061_013_015, "请求过于频繁，请稍后重试");

    // ========== 公开查询 1-061-014-000 ==========
    ErrorCode PUBLIC_QUERY_INVALID = new ErrorCode(1_061_014_000, "查询链接无效或已关闭");
    ErrorCode PUBLIC_QUERY_PASSWORD_ERROR = new ErrorCode(1_061_014_001, "查询密码不正确");
    ErrorCode PUBLIC_QUERY_CONDITION_REQUIRED = new ErrorCode(1_061_014_002, "请填写全部查询条件");
    ErrorCode PUBLIC_QUERY_RECEIPT_INVALID = new ErrorCode(1_061_014_003, "回执码或查询密码不正确");
    ErrorCode PUBLIC_QUERY_UPDATE_FORBIDDEN = new ErrorCode(1_061_014_004, "该查询不支持修改答卷");
    ErrorCode PUBLIC_QUERY_REVISION_CONFLICT = new ErrorCode(1_061_014_005, "答卷已被修改，请重新查询后再试");
    ErrorCode PUBLIC_QUERY_FIELD_FORBIDDEN = new ErrorCode(1_061_014_006, "包含不允许修改的题目");
    ErrorCode PUBLIC_QUERY_VERSION_CHANGED = new ErrorCode(1_061_014_007, "所改题目影响了问卷逻辑，请联系问卷负责人处理");

    // ========== 邮件 1-061-015-000 ==========
    ErrorCode MAIL_INVITE_EMPTY = new ErrorCode(1_061_015_000, "没有可发送的收件人");
    ErrorCode MAIL_INVITE_DAILY_LIMIT = new ErrorCode(1_061_015_001, "今日邮件发送量已达上限");
    ErrorCode MAIL_INVITE_ADDRESS_INVALID = new ErrorCode(1_061_015_002, "邮箱格式不正确：{}");
    ErrorCode MAIL_INVITE_TOO_MANY = new ErrorCode(1_061_015_003, "单次最多发送 {} 封");
    ErrorCode MAIL_INVITE_NOT_IN_LIST = new ErrorCode(1_061_015_004, "邮箱不在未填写的外部名单中：{}");
    ErrorCode MAIL_SEND_BUSY = new ErrorCode(1_061_015_005, "发送任务较多，请稍后重试");
    ErrorCode MAIL_INVITE_INTERNAL_MANUAL = new ErrorCode(1_061_015_006, "内部员工问卷不支持手工填写邮箱，请选择未填写的员工");

    // ========== AI 1-061-016-000 ==========
    ErrorCode AI_DISABLED = new ErrorCode(1_061_016_000, "尚未启用 AI 生题");
    ErrorCode AI_CONFIG_INVALID = new ErrorCode(1_061_016_001, "AI 配置不完整，请检查地址、模型与密钥");
    ErrorCode AI_CALL_FAIL = new ErrorCode(1_061_016_002, "AI 生成失败，请稍后重试");
    ErrorCode AI_RESULT_INVALID = new ErrorCode(1_061_016_003, "AI 返回的内容无法识别，请调整描述后重试");
    ErrorCode AI_DAILY_LIMIT = new ErrorCode(1_061_016_004, "今日 AI 生成次数已达上限，请明天再试");

    // ========== 导入导出 1-061-017-000 ==========
    ErrorCode IMPORT_FILE_INVALID = new ErrorCode(1_061_017_000, "导入文件不合法：{}");
    ErrorCode EXPORT_TOO_LARGE = new ErrorCode(1_061_017_002, "导出数据过多，请缩小筛选范围");
    ErrorCode EXPORT_ATTACHMENT_EMPTY = new ErrorCode(1_061_017_003, "没有可导出的附件");

}
