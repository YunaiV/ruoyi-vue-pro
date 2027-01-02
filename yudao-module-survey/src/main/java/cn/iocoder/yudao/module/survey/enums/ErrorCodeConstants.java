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
    ErrorCode SURVEY_DRAFT_CONFLICT = new ErrorCode(1_061_002_019, "问卷草稿已被他人修改，请刷新加载最新版本");

    // ========== 版本 1-061-003-000 ==========
    ErrorCode VERSION_NOT_EXISTS = new ErrorCode(1_061_003_000, "问卷版本不存在");

    // ========== 协作者 1-061-004-000 ==========
    ErrorCode PERMISSION_NOT_EXISTS = new ErrorCode(1_061_004_000, "协作者不存在");
    ErrorCode PERMISSION_USER_IS_OWNER = new ErrorCode(1_061_004_001, "负责人无需添加为协作者");
    ErrorCode PERMISSION_EXISTS = new ErrorCode(1_061_004_002, "所选用户已是协作者");

    // ========== 投放设置 1-061-005-000 ==========
    ErrorCode SETTING_INVALID = new ErrorCode(1_061_005_001, "投放设置不合法：{}");
    ErrorCode SETTING_PASSWORD_REQUIRED = new ErrorCode(1_061_005_002, "密码访问需要设置访问密码");
    ErrorCode SETTING_ANONYMOUS_NOT_ALLOWED = new ErrorCode(1_061_005_004, "匿名问卷不支持{}");
    ErrorCode SETTING_MAX_ANSWER_COUNT_TOO_SMALL = new ErrorCode(1_061_005_005, "回收上限不能小于已回收数量（{}）");
    ErrorCode EVALUATION_INVALID = new ErrorCode(1_061_005_006, "测评设置不合法：{}");

    // ========== 名额 1-061-006-000 ==========
    ErrorCode QUOTA_NOT_EXISTS = new ErrorCode(1_061_006_000, "名额不存在");
    ErrorCode QUOTA_EXISTS = new ErrorCode(1_061_006_002, "该选项或时段已设置名额");
    ErrorCode QUOTA_USED_CANNOT_DELETE = new ErrorCode(1_061_006_003, "名额已被占用，不能删除");
    ErrorCode QUOTA_FULL = new ErrorCode(1_061_006_004, "第 {} 题「{}」名额已满，请重新选择");
    ErrorCode QUOTA_RECONCILE_NOT_PAUSED = new ErrorCode(1_061_006_005, "请先暂停收集，再校准名额");
    ErrorCode QUOTA_QUESTION_INVALID = new ErrorCode(1_061_006_007, "题目不支持设置名额");
    ErrorCode BOOKING_SLOT_EXPIRED = new ErrorCode(1_061_006_008, "第 {} 题所选时段已截止预约，请重新选择");
    ErrorCode QUOTA_CROSS_QUESTION_INVALID = new ErrorCode(1_061_006_009, "交叉配额须选择两道不同的单选、多选或下拉题，且选项存在");
    ErrorCode QUOTA_CROSS_KEY_TOO_LONG = new ErrorCode(1_061_006_010, "两道题目的标识合计不能超过 {} 个字符，暂不支持设置交叉配额");
    ErrorCode QUOTA_CROSS_FULL = new ErrorCode(1_061_006_011, "第 {} 题「{}」与第 {} 题「{}」的组合名额已满，请重新选择");

    // ========== 填报对象 1-061-007-000 ==========
    ErrorCode RESPONDENT_NOT_EXISTS = new ErrorCode(1_061_007_000, "填报对象不存在");
    ErrorCode RESPONDENT_KEY_DUPLICATE = new ErrorCode(1_061_007_001, "凭证已存在：{}");
    ErrorCode RESPONDENT_IMPORT_EMPTY = new ErrorCode(1_061_007_002, "导入数据为空");
    ErrorCode RESPONDENT_KEY_INVALID = new ErrorCode(1_061_007_003, "凭证格式不正确：{}");
    ErrorCode RESPONDENT_ANONYMOUS_NOT_ALLOWED = new ErrorCode(1_061_007_004, "匿名问卷不支持{}");
    ErrorCode RESPONDENT_REMIND_EMPTY = new ErrorCode(1_061_007_005, "没有可催填的对象");
    ErrorCode RESPONDENT_RESTORE_LIMIT_EXCEEDED = new ErrorCode(1_061_007_008, "填报对象已达到每人限填次数，不能恢复");
    ErrorCode RESPONDENT_EMAIL_INVALID = new ErrorCode(1_061_007_011, "邮箱格式不正确：{}");
    ErrorCode RESPONDENT_TYPE_NOT_SUPPORTED = new ErrorCode(1_061_007_012, "微信用户由系统自动登记，不支持查询与导出");

    // ========== Webhook 1-061-008-000 ==========
    ErrorCode WEBHOOK_NOT_EXISTS = new ErrorCode(1_061_008_000, "Webhook 不存在");
    ErrorCode WEBHOOK_URL_INVALID = new ErrorCode(1_061_008_001, "推送地址不合法：{}");
    ErrorCode WEBHOOK_LOG_NOT_EXISTS = new ErrorCode(1_061_008_003, "投递记录不存在");
    ErrorCode WEBHOOK_LOG_SENDING = new ErrorCode(1_061_008_004, "投递正在进行中");
    ErrorCode WEBHOOK_LOG_ANSWER_DELETED = new ErrorCode(1_061_008_006, "答卷已删除，不能重新推送");
    ErrorCode WEBHOOK_LOG_SUCCESS = new ErrorCode(1_061_008_007, "投递已成功，不能重新推送");
    ErrorCode WEBHOOK_LOG_PRESET_CHANGED = new ErrorCode(1_061_008_008, "订阅的渠道预设已变更，不能重新推送");

    // ========== 答卷 1-061-009-000 ==========
    ErrorCode ANSWER_NOT_EXISTS = new ErrorCode(1_061_009_000, "答卷不存在");
    ErrorCode ANSWER_SCREENED_CANNOT_RESTORE = new ErrorCode(1_061_009_002, "甄别淘汰的答卷不能恢复");
    ErrorCode ANSWER_RESTORE_TOTAL_FULL = new ErrorCode(1_061_009_003, "已达到回收上限，不能恢复");
    ErrorCode ANSWER_FILTER_INVALID = new ErrorCode(1_061_009_004, "筛选条件不合法：{}");
    ErrorCode ANSWER_EXISTS = new ErrorCode(1_061_009_006, "答卷已提交，请勿重复提交");
    ErrorCode ANSWER_UPDATE_NOT_VALID = new ErrorCode(1_061_009_007, "只能编辑有效的答卷，已作废或甄别淘汰的答卷不能编辑");
    ErrorCode ANSWER_UPDATE_SCREENED = new ErrorCode(1_061_009_008, "修改后的答案会被甄别淘汰，不能保存，请调整答案");
    ErrorCode ANSWER_STATUS_CHANGED = new ErrorCode(1_061_009_009, "答卷状态已发生变化，请刷新后重试");
    ErrorCode ANSWER_NOT_RECYCLED = new ErrorCode(1_061_009_010, "答卷不在回收站中");
    ErrorCode ANSWER_RESTORE_EXISTS = new ErrorCode(1_061_009_011, "该答卷已被重新提交，不能恢复");
    ErrorCode ANSWER_AUDIT_NOT_VALID = new ErrorCode(1_061_009_012, "只能审核有效的答卷，已作废或甄别淘汰的答卷不能审核");
    ErrorCode ANSWER_CHECK_IN_CODE_NOT_EXISTS = new ErrorCode(1_061_009_013, "核销码不存在，请核对后重试");
    ErrorCode ANSWER_CHECK_IN_NOT_VALID = new ErrorCode(1_061_009_014, "只能核销有效的答卷，已作废或甄别淘汰的答卷不能核销");
    ErrorCode ANSWER_CHECK_IN_NOT_SUPPORTED = new ErrorCode(1_061_009_015, "匿名答卷，或没有开启签到核销的答卷不能核销");
    ErrorCode ANSWER_CHECK_IN_REPEATED = new ErrorCode(1_061_009_016, "该答卷已于 {} 核销，请勿重复核销");
    ErrorCode ANSWER_CHECK_IN_CODE_GENERATE_FAIL = new ErrorCode(1_061_009_017, "核销码生成失败，请重新提交");
    ErrorCode ANSWER_CHECK_IN_NOT_APPROVED = new ErrorCode(1_061_009_018, "答卷待审核或审核不通过，不能核销");
    ErrorCode ANSWER_AUDIT_CHECKED_IN = new ErrorCode(1_061_009_019, "已核销的答卷不能审核为不通过");
    ErrorCode ANSWER_UPDATE_UNDRAWN = new ErrorCode(1_061_009_020, "不能填写没有抽中的题目「{}」");

    // ========== 统计 1-061-010-000 ==========
    ErrorCode STATISTICS_QUESTION_INVALID = new ErrorCode(1_061_010_000, "题目不支持统计：{}");
    ErrorCode STATISTICS_CROSS_INVALID = new ErrorCode(1_061_010_001, "交叉分析条件不合法：{}");
    ErrorCode STATISTICS_CROSS_TOO_LARGE = new ErrorCode(1_061_010_002, "交叉分析结果过大，请减少题目或选项");
    ErrorCode STATISTICS_TREND_INVALID = new ErrorCode(1_061_010_004, "趋势查询条件不合法：{}");

    // ========== 模板 1-061-011-000 ==========
    ErrorCode TEMPLATE_NOT_EXISTS = new ErrorCode(1_061_011_000, "模板不存在");
    ErrorCode TEMPLATE_DISABLED = new ErrorCode(1_061_011_002, "模板已停用");
    ErrorCode TEMPLATE_CONTENT_INVALID = new ErrorCode(1_061_011_003, "模板内容不合法：{}");

    // ========== 公开填报 1-061-013-000 ==========
    ErrorCode SHARE_CODE_INVALID = new ErrorCode(1_061_013_000, "链接无效或已失效");
    ErrorCode SHARE_NOT_OPEN = new ErrorCode(1_061_013_001, "{}");
    ErrorCode SHARE_PASSWORD_ERROR = new ErrorCode(1_061_013_002, "访问密码不正确");
    ErrorCode SHARE_PASSWORD_CHANGED = new ErrorCode(1_061_013_003, "访问密码已更改，请重新输入");
    ErrorCode SHARE_IDENTITY_INVALID = new ErrorCode(1_061_013_004, "身份信息不匹配，请核对后重试");
    ErrorCode SHARE_VERSION_OUTDATED = new ErrorCode(1_061_013_005, "问卷已更新，请刷新后重新填写");
    ErrorCode SHARE_LIMIT_EXCEEDED = new ErrorCode(1_061_013_006, "您已提交过，不能重复填写");
    ErrorCode SHARE_IP_LIMIT_EXCEEDED = new ErrorCode(1_061_013_007, "提交过于频繁，请稍后再试");
    ErrorCode SHARE_CAPTCHA_ERROR = new ErrorCode(1_061_013_008, "滑块验证失败，请重试");
    ErrorCode ANSWER_INVALID = new ErrorCode(1_061_013_010, "{}");
    ErrorCode ANSWER_TOTAL_FULL = new ErrorCode(1_061_013_011, "问卷已达到回收上限");
    ErrorCode SHARE_UPLOAD_INVALID = new ErrorCode(1_061_013_012, "文件不符合要求：{}");
    ErrorCode INTERNAL_NOT_RESPONDENT = new ErrorCode(1_061_013_014, "您不在该问卷的填报范围内");
    ErrorCode SHARE_RATE_LIMITED = new ErrorCode(1_061_013_015, "请求过于频繁，请稍后重试");
    ErrorCode SHARE_DRAFT_DISABLED = new ErrorCode(1_061_013_016, "该问卷未开启云端暂存");
    ErrorCode SHARE_DURATION_TOO_SHORT = new ErrorCode(1_061_013_017, "作答时间过短，请至少认真填写 {} 秒");
    ErrorCode OPEN_SYNC_API_UNAUTHORIZED = new ErrorCode(1_061_013_018, "数据同步 API 未开启或密钥无效");
    ErrorCode SHARE_DEVICE_LIMIT_EXCEEDED = new ErrorCode(1_061_013_019, "当前设备已达到填写次数上限");
    ErrorCode ANSWER_DUPLICATE_VALUE = new ErrorCode(1_061_013_020, "第 {} 题「{}」的答案已被提交过，不能重复填写");
    ErrorCode SHARE_REPORT_CLOSED = new ErrorCode(1_061_013_021, "公开统计报表未开启或链接无效");
    ErrorCode ANSWER_SMS_CODE_REQUIRED = new ErrorCode(1_061_013_022, "请填写第 {} 题的短信验证码");
    ErrorCode ANSWER_SMS_QUESTION_INVALID = new ErrorCode(1_061_013_023, "该题目没有开启短信验证码校验");
    ErrorCode ANSWER_ORGANIZATION_INVALID = new ErrorCode(1_061_013_024, "第 {} 题所选的{}不存在或已停用，请重新选择");
    ErrorCode ANSWER_RANDOM_NUMBER_GENERATE_FAIL = new ErrorCode(1_061_013_025, "编号生成失败，请重新提交");
    ErrorCode SHARE_QUESTION_NOT_SUPPORTED = new ErrorCode(1_061_013_026, "问卷包含仅限内部员工填写的题目，不支持公开填写");
    ErrorCode SHARE_CHANNEL_DISABLED = new ErrorCode(1_061_013_027, "该投放渠道已暂停收集");
    ErrorCode SHARE_TOKEN_INVALID = new ErrorCode(1_061_013_028, "访问凭证已失效，请重新验证");
    ErrorCode SURVEY_WECHAT_ONLY = new ErrorCode(1_061_013_029, "请在微信中打开问卷填写");
    ErrorCode SURVEY_WECHAT_AUTH_REQUIRED = new ErrorCode(1_061_013_030, "请先完成微信授权");
    ErrorCode SURVEY_WECHAT_LIMIT_EXCEEDED = new ErrorCode(1_061_013_031, "当前微信号已达到填写次数上限");
    ErrorCode SURVEY_WECHAT_NOT_CONFIGURED = new ErrorCode(1_061_013_032, "微信公众号未配置或暂不可用，请联系问卷负责人");
    ErrorCode SURVEY_WECHAT_URL_INVALID = new ErrorCode(1_061_013_033, "页面地址不合法");
    ErrorCode SHARE_UPLOAD_QUOTA_EXCEEDED = new ErrorCode(1_061_013_034, "该问卷的附件总大小已达到 {} MB 上限，请联系问卷负责人");
    ErrorCode SHARE_ANSWER_TIMEOUT = new ErrorCode(1_061_013_035, "已超过答题限时 {} 分钟，不能再提交");
    ErrorCode ANSWER_RANDOM_DRAW_INVALID = new ErrorCode(1_061_013_036, "抽题结果已失效，请刷新页面后重新填写");

    // ========== 公开查询 1-061-014-000 ==========
    ErrorCode SHARE_QUERY_INVALID = new ErrorCode(1_061_014_000, "查询链接无效或已关闭");
    ErrorCode SHARE_QUERY_CONDITION_REQUIRED = new ErrorCode(1_061_014_002, "请填写全部查询条件");
    ErrorCode SHARE_QUERY_UPDATE_FORBIDDEN = new ErrorCode(1_061_014_004, "该查询不支持修改答卷");
    ErrorCode SHARE_QUERY_FIELD_FORBIDDEN = new ErrorCode(1_061_014_006, "包含不允许修改的题目");
    ErrorCode SHARE_QUERY_VERSION_CHANGED = new ErrorCode(1_061_014_007, "所改题目影响了问卷逻辑，请联系问卷负责人处理");
    ErrorCode SHARE_QUERY_QUOTA_CROSS_FULL = new ErrorCode(1_061_014_008, "所选选项的组合名额已满，请重新选择");

    // ========== 邮件 1-061-015-000 ==========
    ErrorCode MAIL_INVITE_EMPTY = new ErrorCode(1_061_015_000, "没有可发送的收件人");
    ErrorCode MAIL_INVITE_ADDRESS_INVALID = new ErrorCode(1_061_015_002, "邮箱格式不正确：{}");
    ErrorCode MAIL_INVITE_NOT_IN_LIST = new ErrorCode(1_061_015_004, "邮箱不在未填写的外部名单中：{}");
    ErrorCode MAIL_INVITE_INTERNAL_MANUAL = new ErrorCode(1_061_015_006, "内部员工问卷不支持手工填写邮箱，请选择未填写的员工");

    // ========== AI 1-061-016-000 ==========
    ErrorCode AI_DISABLED = new ErrorCode(1_061_016_000, "尚未启用 AI 生题");
    ErrorCode AI_CONFIG_INVALID = new ErrorCode(1_061_016_001, "AI 配置不完整，请检查地址、模型与密钥");
    ErrorCode AI_CALL_FAIL = new ErrorCode(1_061_016_002, "AI 生成失败，请稍后重试");
    ErrorCode AI_RESULT_INVALID = new ErrorCode(1_061_016_003, "AI 返回的内容无法识别，请调整描述后重试");

    // ========== 导入导出 1-061-017-000 ==========
    ErrorCode IMPORT_FILE_INVALID = new ErrorCode(1_061_017_000, "导入文件不合法：{}");
    ErrorCode EXPORT_ATTACHMENT_EMPTY = new ErrorCode(1_061_017_003, "没有可导出的附件");
    ErrorCode IMPORT_QUESTION_EMPTY = new ErrorCode(1_061_017_004, "问卷没有支持导入的题目");
    ErrorCode EXPORT_ANSWER_COUNT_EXCEEDED = new ErrorCode(1_061_017_005, "单次最多导出 {} 份答卷，请缩小提交时间或筛选条件，分批导出");
    ErrorCode EXPORT_ATTACHMENT_COUNT_EXCEEDED = new ErrorCode(1_061_017_006, "单次最多导出 {} 个附件，请缩小提交时间或筛选条件，分批导出");
    ErrorCode EXPORT_ATTACHMENT_SIZE_EXCEEDED = new ErrorCode(1_061_017_007, "单次导出的附件总大小不能超过 {} MB，请缩小提交时间或筛选条件，分批导出");
    ErrorCode WORD_TEMPLATE_INVALID = new ErrorCode(1_061_017_008, "Word 套打模板不合法：{}");
    ErrorCode WORD_TEMPLATE_NOT_CONFIGURED = new ErrorCode(1_061_017_009, "问卷尚未配置 Word 套打模板，请先上传");
    ErrorCode WORD_TEMPLATE_READ_FAIL = new ErrorCode(1_061_017_010, "Word 套打模板读取失败，请重新上传");

    // ========== 敏感词 1-061-018-000 ==========
    ErrorCode SENSITIVE_WORD_NOT_EXISTS = new ErrorCode(1_061_018_000, "敏感词不存在");
    ErrorCode SENSITIVE_WORD_DUPLICATED = new ErrorCode(1_061_018_001, "敏感词 '{}' 已存在");

    // ========== 动态选项 1-061-019-000 ==========
    ErrorCode HTTP_OPTION_FETCH_FAIL = new ErrorCode(1_061_019_000, "外部选项拉取失败：{}");
    ErrorCode OPTION_SEARCH_QUESTION_INVALID = new ErrorCode(1_061_019_001, "题目不存在或不支持搜索选项");

    // ========== OCR 识图填表 1-061-020-000 ==========
    ErrorCode OCR_NOT_CONFIGURED = new ErrorCode(1_061_020_000, "尚未配置 OCR 服务商");
    ErrorCode OCR_CONFIG_INVALID = new ErrorCode(1_061_020_001, "{}的密钥配置不完整");
    ErrorCode OCR_RATE_LIMITED = new ErrorCode(1_061_020_002, "识别过于频繁，请稍后重试");
    ErrorCode OCR_IMAGE_INVALID = new ErrorCode(1_061_020_003, "图片不符合要求：{}");
    ErrorCode OCR_RECOGNIZE_FAILED = new ErrorCode(1_061_020_004, "识别失败：{}");
    ErrorCode OCR_QUESTION_INVALID = new ErrorCode(1_061_020_005, "题目不存在或未开启识图填表");

}
