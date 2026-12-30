package cn.iocoder.yudao.module.exam.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * EXAM 错误码枚举类
 * <p>
 * exam 系统，使用 1-075-000-000 段
 *
 * @author 芋道源码
 */
public interface ErrorCodeConstants {

    // ========== 分类 1-075-000-000 ==========
    ErrorCode CATEGORY_NOT_EXISTS = new ErrorCode(1_075_000_000, "分类不存在");
    ErrorCode CATEGORY_PARENT_NOT_EXISTS = new ErrorCode(1_075_000_001, "父级分类不存在，或与当前分类的类型不同");
    ErrorCode CATEGORY_PARENT_ERROR = new ErrorCode(1_075_000_002, "不能设置自己或自己的下级为父级分类");
    ErrorCode CATEGORY_NAME_DUPLICATE = new ErrorCode(1_075_000_004, "同级下已存在名称为【{}】的分类");
    ErrorCode CATEGORY_HAS_CHILDREN = new ErrorCode(1_075_000_006, "存在下级分类，无法删除");
    ErrorCode CATEGORY_USED = new ErrorCode(1_075_000_007, "分类已被 {} 条数据使用，无法删除");
    ErrorCode CATEGORY_DISABLED = new ErrorCode(1_075_000_008, "分类【{}】已停用");

    // ========== 题库 1-075-001-000 ==========
    ErrorCode BANK_NOT_EXISTS = new ErrorCode(1_075_001_000, "题库不存在");
    ErrorCode BANK_NAME_DUPLICATE = new ErrorCode(1_075_001_001, "已存在名称为【{}】的题库");
    ErrorCode BANK_HAS_QUESTION = new ErrorCode(1_075_001_002, "题库下存在 {} 道试题，无法删除");
    ErrorCode BANK_USED_BY_PAPER = new ErrorCode(1_075_001_003, "题库已被 {} 条试卷抽题规则使用，无法删除");
    ErrorCode BANK_DISABLED = new ErrorCode(1_075_001_004, "题库【{}】已停用");
    ErrorCode BANK_HAS_DOCUMENT = new ErrorCode(1_075_001_005, "题库下存在 {} 份参考资料，无法删除");

    // ========== 试题 1-075-002-000 ==========
    ErrorCode QUESTION_NOT_EXISTS = new ErrorCode(1_075_002_000, "试题不存在");
    ErrorCode QUESTION_INVALID = new ErrorCode(1_075_002_001, "试题内容不正确：{}");
    ErrorCode QUESTION_USED_BY_PAPER = new ErrorCode(1_075_002_002, "试题已被 {} 份试卷使用，无法删除，建议改为停用");
    ErrorCode QUESTION_IMPORT_EMPTY = new ErrorCode(1_075_002_003, "导入内容不能为空");
    ErrorCode QUESTION_IMPORT_EXCEED = new ErrorCode(1_075_002_004, "单次最多导入 {} 道试题");
    ErrorCode QUESTION_IMPORT_FILE_INVALID = new ErrorCode(1_075_002_006, "导入文件无法解析，请使用导入模板");
    ErrorCode EXAM_AI_NOT_CONFIGURED = new ErrorCode(1_075_002_007, "未配置 AI 模型，请先配置 Spring AI ChatModel");
    ErrorCode EXAM_AI_GENERATE_FAILED = new ErrorCode(1_075_002_008, "AI 生成失败，请稍后重试");

    // ========== 试卷 1-075-003-000 ==========
    ErrorCode PAPER_NOT_EXISTS = new ErrorCode(1_075_003_000, "试卷不存在");
    ErrorCode PAPER_NOT_DRAFT = new ErrorCode(1_075_003_001, "只有草稿状态的试卷才能操作");
    ErrorCode PAPER_USED_BY_EXAM = new ErrorCode(1_075_003_003, "试卷已被 {} 场考试使用，无法删除");
    ErrorCode PAPER_NOT_PUBLISHED = new ErrorCode(1_075_003_004, "试卷未发布或已停用");
    ErrorCode PAPER_SECTION_INVALID = new ErrorCode(1_075_003_005, "大题配置不正确：{}");
    ErrorCode PAPER_QUESTION_INVALID = new ErrorCode(1_075_003_006, "试卷试题不正确：{}");
    ErrorCode PAPER_RULE_NOT_ENOUGH = new ErrorCode(1_075_003_007, "抽题规则可用试题不足：{}");
    ErrorCode PAPER_EMPTY = new ErrorCode(1_075_003_008, "试卷没有试题，无法发布");
    ErrorCode PAPER_STATUS_ERROR = new ErrorCode(1_075_003_009, "试卷当前状态不支持该操作");

    // ========== 考试 1-075-004-000 ==========
    ErrorCode EXAM_NOT_EXISTS = new ErrorCode(1_075_004_000, "考试不存在");
    ErrorCode EXAM_NOT_DRAFT = new ErrorCode(1_075_004_001, "只有草稿状态的考试才能操作");
    ErrorCode EXAM_NOT_PUBLISHED = new ErrorCode(1_075_004_002, "只有已发布的考试才能操作");
    ErrorCode EXAM_STATUS_CHANGED = new ErrorCode(1_075_004_003, "考试状态已变化，请刷新后重试");
    ErrorCode EXAM_TIME_INVALID = new ErrorCode(1_075_004_004, "考试时间不正确：{}");
    ErrorCode EXAM_PASS_SCORE_INVALID = new ErrorCode(1_075_004_005, "及格分数不能大于试卷总分 {}");
    ErrorCode EXAM_SCOPE_EMPTY = new ErrorCode(1_075_004_006, "参考范围内没有可用的考生");
    ErrorCode EXAM_MARKER_REQUIRED = new ErrorCode(1_075_004_007, "试卷包含需要人工阅卷的试题，请设置阅卷人");
    ErrorCode EXAM_FIELD_LOCKED = new ErrorCode(1_075_004_008, "考试已发布，不能修改【{}】");
    ErrorCode EXAM_HAS_ANSWER = new ErrorCode(1_075_004_009, "已有考生开考，无法撤回");
    ErrorCode EXAM_ARCHIVE_MARKING = new ErrorCode(1_075_004_010, "还有 {} 份答卷未完成，无法归档");
    ErrorCode EXAM_ARCHIVE_SCORE_NOT_PUBLISHED = new ErrorCode(1_075_004_011, "成绩未公布，无法归档");
    ErrorCode EXAM_SCORE_PUBLISHED = new ErrorCode(1_075_004_012, "成绩已公布，请勿重复操作");
    ErrorCode EXAM_SCORE_PUBLISH_NOT_MANUAL = new ErrorCode(1_075_004_013, "考试不是手动公布成绩");
    ErrorCode EXAM_SCORE_PUBLISH_MARKING = new ErrorCode(1_075_004_014, "还有 {} 份答卷未完成，无法公布成绩");
    ErrorCode EXAM_QUESTION_NOT_EXISTS = new ErrorCode(1_075_004_015, "考试中不存在该试题");
    ErrorCode EXAM_PASSWORD_REQUIRED = new ErrorCode(1_075_004_017, "请填写考场口令");
    ErrorCode EXAM_RANK_NOT_VISIBLE = new ErrorCode(1_075_004_018, "成绩排名未公布，暂时不能查看");
    ErrorCode EXAM_EXAMINATION_PAUSED = new ErrorCode(1_075_004_019, "考试已暂停，请等待恢复后再操作");
    ErrorCode EXAM_NOT_PAUSED = new ErrorCode(1_075_004_020, "考试未暂停，无需恢复");

    // ========== 考生名单 1-075-005-000 ==========
    ErrorCode CANDIDATE_NOT_EXISTS = new ErrorCode(1_075_005_000, "考生不在考试名单中");
    ErrorCode CANDIDATE_HAS_ANSWER = new ErrorCode(1_075_005_001, "考生已开考，无法移出");
    ErrorCode CANDIDATE_USER_INVALID = new ErrorCode(1_075_005_002, "用户不存在或已停用");
    ErrorCode CANDIDATE_NOT_VIOLATION = new ErrorCode(1_075_005_003, "考生未被标记违纪");
    ErrorCode CANDIDATE_END_TIME_INVALID = new ErrorCode(1_075_005_004, "专属截止时间不能早于考试开始时间");
    ErrorCode CANDIDATE_IMPORT_LIST_IS_EMPTY = new ErrorCode(1_075_005_005, "导入考生数据不能为空");

    // ========== 答卷 1-075-006-000 ==========
    ErrorCode ANSWER_NOT_EXISTS = new ErrorCode(1_075_006_000, "答卷不存在");
    ErrorCode ANSWER_EXAM_NOT_STARTED = new ErrorCode(1_075_006_001, "考试未开始");
    ErrorCode ANSWER_EXAM_ENDED = new ErrorCode(1_075_006_002, "考试已结束");
    ErrorCode ANSWER_LATE = new ErrorCode(1_075_006_003, "已超过允许的迟到时间，无法进入考试");
    ErrorCode ATTEMPT_COUNT_EXCEED = new ErrorCode(1_075_006_004, "考试次数已用完");
    ErrorCode ANSWER_VIOLATION = new ErrorCode(1_075_006_005, "因违纪无法参加考试");
    ErrorCode ANSWER_PASSWORD_ERROR = new ErrorCode(1_075_006_006, "考场口令错误");
    ErrorCode ANSWER_MIN_SUBMIT = new ErrorCode(1_075_006_008, "开考 {} 分钟后才能交卷");
    ErrorCode ANSWER_NOT_ANSWERING = new ErrorCode(1_075_006_009, "答卷不在答题中");
    ErrorCode ANSWER_PREVIOUS_NOT_FINISHED = new ErrorCode(1_075_006_010, "上一次答卷还未出分，请稍后再考");
    ErrorCode ANSWER_ATTACHMENT_INVALID = new ErrorCode(1_075_006_011, "附件地址不正确");
    ErrorCode ANSWER_NOT_VISIBLE = new ErrorCode(1_075_006_012, "成绩未公布，暂时不能查看答卷");
    ErrorCode ANSWER_PASSED = new ErrorCode(1_075_006_013, "您已通过考试，无需再考");
    ErrorCode ANSWER_CONTENT_INVALID = new ErrorCode(1_075_006_014, "作答内容不正确");
    ErrorCode ANSWER_AUDIO_PLAY_EXCEED = new ErrorCode(1_075_006_015, "听力音频播放次数已达上限");
    ErrorCode ANSWER_SESSION_INVALID = new ErrorCode(1_075_006_016, "考场会话已失效，请重新进入考场");
    ErrorCode ANSWER_AUDIO_NOT_EXISTS = new ErrorCode(1_075_006_017, "试题没有听力音频");

    // ========== 阅卷 1-075-007-000 ==========
    ErrorCode MARK_NO_PERMISSION = new ErrorCode(1_075_007_000, "没有该考试的阅卷权限");
    ErrorCode MARK_NOT_PENDING = new ErrorCode(1_075_007_001, "答卷不在待阅卷状态");
    ErrorCode MARK_SCORE_INVALID = new ErrorCode(1_075_007_005, "得分必须在 0 到 {} 之间");
    ErrorCode MARK_QUESTION_PENDING = new ErrorCode(1_075_007_006, "还有 {} 道试题未打分");
    ErrorCode MARK_ADJUST_NOT_FINISHED = new ErrorCode(1_075_007_007, "只有已完成的答卷才能改分");
    ErrorCode MARK_SCORE_NOT_CHANGED = new ErrorCode(1_075_007_009, "新的得分和原得分相同");
    ErrorCode EXAM_MARK_NOT_IN_TIME_WINDOW = new ErrorCode(1_075_007_010, "当前不在阅卷时间内，阅卷时间：{} 至 {}");
    ErrorCode EXAM_MARK_POOL_EMPTY = new ErrorCode(1_075_007_011, "没有可领取的待阅答卷");
    ErrorCode EXAM_MARK_CLAIMED_BY_OTHER = new ErrorCode(1_075_007_012, "答卷已被其他阅卷人领取");
    ErrorCode EXAM_MARK_NOT_CLAIMED = new ErrorCode(1_075_007_013, "答卷未被领取，无需退回卷池");
    ErrorCode EXAM_MARK_RETURN_NOT_FINISHED = new ErrorCode(1_075_007_014, "只有已完成人工阅卷的答卷才能退回重阅");
    ErrorCode EXAM_MARK_PUBLISH_NOT_FINISHED = new ErrorCode(1_075_007_015, "只有已完成的答卷才能公布成绩");

    // ========== 证书 1-075-008-000 ==========
    ErrorCode CERTIFICATE_TEMPLATE_NOT_EXISTS = new ErrorCode(1_075_008_000, "证书模板不存在");
    ErrorCode CERTIFICATE_TEMPLATE_USED = new ErrorCode(1_075_008_001, "证书模板已被 {} 场考试使用，无法删除，建议改为停用");
    ErrorCode CERTIFICATE_TEMPLATE_DISABLED = new ErrorCode(1_075_008_002, "证书模板已停用");
    ErrorCode CERTIFICATE_NOT_EXISTS = new ErrorCode(1_075_008_004, "证书不存在");
    ErrorCode CERTIFICATE_STATUS_CHANGED = new ErrorCode(1_075_008_005, "证书状态已变化，请刷新后重试");
    ErrorCode CERTIFICATE_REVOKED = new ErrorCode(1_075_008_006, "证书已吊销，无法下载");
    ErrorCode CERTIFICATE_NOT_PASSED = new ErrorCode(1_075_008_007, "考生没有已公布的及格成绩");
    ErrorCode CERTIFICATE_EXAM_NO_TEMPLATE = new ErrorCode(1_075_008_008, "考试没有关联证书模板");
    ErrorCode CERTIFICATE_ZIP_EMPTY = new ErrorCode(1_075_008_009, "没有可以下载的证书");
    ErrorCode CERTIFICATE_PDF_FONT_INVALID = new ErrorCode(1_075_008_012, "证书字体不可用：{}");
    ErrorCode CERTIFICATE_PDF_FONT_NOT_FOUND = new ErrorCode(1_075_008_013,
            "服务器没有可用的中文字体，请安装 fonts-wqy-microhei，或配置 yudao.exam.certificate.pdf-font-path");
    ErrorCode CERTIFICATE_PDF_FAILED = new ErrorCode(1_075_008_015, "证书 PDF 生成失败");

    // ========== 刷题 1-075-009-000 ==========
    ErrorCode PRACTICE_BANK_NOT_OPEN = new ErrorCode(1_075_009_000, "题库未对您开放刷题");
    ErrorCode PRACTICE_QUESTION_EMPTY = new ErrorCode(1_075_009_001, "没有可以练习的试题");
    ErrorCode PRACTICE_QUESTION_NOT_ACCESSIBLE = new ErrorCode(1_075_009_002, "试题不存在");
    ErrorCode PRACTICE_RECORD_NOT_EXISTS = new ErrorCode(1_075_009_003, "刷题记录不存在，或不需要自评");
    ErrorCode PRACTICE_UNPRACTICED_EMPTY = new ErrorCode(1_075_009_004, "该题库的试题已全部练完");
    ErrorCode PRACTICE_RECITE_ANSWER_NOT_ALLOWED = new ErrorCode(1_075_009_005, "背题模式不支持作答");

    // ========== 参考资料 1-075-010-000 ==========
    ErrorCode BANK_DOCUMENT_NOT_EXISTS = new ErrorCode(1_075_010_000, "参考资料不存在");
    ErrorCode BANK_DOCUMENT_FILE_TYPE_INVALID = new ErrorCode(1_075_010_001, "只支持提取 {} 格式文件的正文");
    ErrorCode BANK_DOCUMENT_FILE_SIZE_EXCEED = new ErrorCode(1_075_010_002, "提取正文的文件不能超过 {} MB");
    ErrorCode BANK_DOCUMENT_FILE_INVALID = new ErrorCode(1_075_010_003, "文件无法解析，可能已损坏或加密，请手动填写正文");
    ErrorCode BANK_DOCUMENT_TEXT_EMPTY = new ErrorCode(1_075_010_004, "文件中没有可以提取的文字，请手动填写正文");

}
