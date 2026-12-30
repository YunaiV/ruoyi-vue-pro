package cn.iocoder.yudao.module.lms.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * LMS 错误码枚举类
 *
 * LMS 系统，使用 1-081-000-000 段
 *
 * @author 芋道源码
 */
public interface ErrorCodeConstants {

    // ========== 分类与讲师 1-081-000-000 ==========
    ErrorCode CATEGORY_NOT_EXISTS = new ErrorCode(1_081_000_000, "课程分类不存在");
    ErrorCode CATEGORY_NAME_DUPLICATE = new ErrorCode(1_081_000_001, "同级分类下已存在该名称");
    ErrorCode CATEGORY_HAS_CHILDREN = new ErrorCode(1_081_000_002, "存在子分类，无法删除");
    ErrorCode CATEGORY_PARENT_NOT_EXISTS = new ErrorCode(1_081_000_003, "父分类不存在");
    ErrorCode CATEGORY_PARENT_IS_SELF_OR_CHILD = new ErrorCode(1_081_000_004, "不能选择自己或下级分类作为父分类");
    ErrorCode CATEGORY_USED_BY_COURSE = new ErrorCode(1_081_000_006, "分类下存在课程，无法删除");
    ErrorCode CATEGORY_USED_BY_PLAN = new ErrorCode(1_081_000_007, "分类已被培训计划使用，无法删除");
    ErrorCode CATEGORY_DISABLED = new ErrorCode(1_081_000_008, "课程分类【{}】已停用");
    ErrorCode LECTURER_NOT_EXISTS = new ErrorCode(1_081_000_100, "讲师不存在");
    ErrorCode LECTURER_USER_DUPLICATE = new ErrorCode(1_081_000_101, "该用户已绑定讲师【{}】");
    ErrorCode LECTURER_USED_BY_COURSE = new ErrorCode(1_081_000_102, "讲师已关联课程，无法删除");
    ErrorCode LECTURER_USED_BY_SCHEDULE = new ErrorCode(1_081_000_103, "讲师已有排课，无法删除");
    ErrorCode LECTURER_DISABLED = new ErrorCode(1_081_000_104, "讲师【{}】已停用");

    // ========== 课程、章节、课时 1-081-001-000 ==========
    ErrorCode COURSE_NOT_EXISTS = new ErrorCode(1_081_001_000, "课程不存在");
    ErrorCode COURSE_STATUS_TRANSITION_INVALID = new ErrorCode(1_081_001_001, "当前课程状态不允许执行该操作");
    ErrorCode COURSE_PUBLISH_NO_LESSON = new ErrorCode(1_081_001_002, "课程没有课时，无法发布");
    ErrorCode COURSE_DELETE_PUBLISHED = new ErrorCode(1_081_001_003, "课程已发布，请先下架再删除");
    ErrorCode COURSE_USED_BY_PLAN = new ErrorCode(1_081_001_004, "课程已被培训计划使用，无法删除");
    ErrorCode COURSE_USED_BY_ENROLLMENT = new ErrorCode(1_081_001_005, "课程已有选课记录，无法删除");
    ErrorCode COURSE_USED_BY_SCHEDULE = new ErrorCode(1_081_001_006, "课程已被排课使用，无法删除");
    ErrorCode COURSE_USED_BY_QA = new ErrorCode(1_081_001_007, "课程已有答疑记录，无法删除");
    ErrorCode COURSE_NOT_PUBLISHED = new ErrorCode(1_081_001_008, "课程【{}】未发布");
    ErrorCode COURSE_OUTLINE_CHANGED = new ErrorCode(1_081_001_009, "课程大纲已变化，请刷新后重试");
    ErrorCode CHAPTER_NOT_EXISTS = new ErrorCode(1_081_001_100, "课程章节不存在");
    ErrorCode CHAPTER_HAS_LESSON = new ErrorCode(1_081_001_101, "章节下存在课时，无法删除");
    ErrorCode CHAPTER_COURSE_MISMATCH = new ErrorCode(1_081_001_102, "章节不属于该课程");
    ErrorCode LESSON_NOT_EXISTS = new ErrorCode(1_081_001_200, "课时不存在");
    ErrorCode LESSON_HAS_RECORD_CANNOT_DELETE = new ErrorCode(1_081_001_201, "课时已有学习记录，无法删除。需要大改时请复制课程");
    ErrorCode LESSON_HAS_RECORD_CANNOT_CHANGE_TYPE = new ErrorCode(1_081_001_202, "课时已有学习记录，无法修改课时类型");
    ErrorCode LESSON_DURATION_REQUIRED = new ErrorCode(1_081_001_204, "音视频课时【{}】必须填写时长");
    ErrorCode LESSON_NOT_PREVIEWABLE = new ErrorCode(1_081_001_205, "该课时未开放试看");
    ErrorCode LESSON_HAS_RECORD_CANNOT_CHANGE_COMPLETE_POLICY = new ErrorCode(1_081_001_206, "课时已有学习记录，无法修改作业完课方式");
    ErrorCode COURSE_ATTACHMENT_NOT_EXISTS = new ErrorCode(1_081_001_207, "课程附件不存在");
    ErrorCode COURSE_PACKAGE_INVALID = new ErrorCode(1_081_001_208, "课程包格式无效：{}");
    ErrorCode COURSE_PACKAGE_TOO_LARGE = new ErrorCode(1_081_001_209, "课程包内容过大，请勿超过 10 MB");

    // ========== 培训计划 1-081-002-000 ==========
    ErrorCode PLAN_NOT_EXISTS = new ErrorCode(1_081_002_000, "培训计划不存在");
    ErrorCode PLAN_STATUS_NOT_DRAFT = new ErrorCode(1_081_002_002, "只有草稿状态的培训计划允许执行该操作");
    ErrorCode PLAN_STATUS_NOT_PUBLISHED = new ErrorCode(1_081_002_003, "培训计划不在进行中，无法执行该操作");
    ErrorCode PLAN_STATUS_CANNOT_CANCEL = new ErrorCode(1_081_002_004, "培训计划已结束或已取消，无法取消");
    ErrorCode PLAN_STATUS_CANNOT_UPDATE = new ErrorCode(1_081_002_005, "培训计划已结束或已取消，无法修改");
    ErrorCode PLAN_PUBLISH_NO_FINISH_CONDITION = new ErrorCode(1_081_002_006, "培训计划没有必修课程或必到场次，无法发布");
    ErrorCode PLAN_LOCKED_FIELD = new ErrorCode(1_081_002_008, "培训计划已发布，不允许修改开始时间、入班方式、人群范围、解锁方式与结业证书");
    ErrorCode PLAN_MAX_COUNT_LESS_THAN_ENROLLED = new ErrorCode(1_081_002_009, "名额上限不能小于已入班人数");
    ErrorCode PLAN_FULL = new ErrorCode(1_081_002_010, "培训计划名额不足");
    ErrorCode PLAN_DELETE_HAS_USER = new ErrorCode(1_081_002_011, "培训计划存在学员，无法删除");
    ErrorCode PLAN_END_TIME_PASSED = new ErrorCode(1_081_002_013, "培训计划已过结束时间");
    ErrorCode PLAN_CHANGED = new ErrorCode(1_081_002_016, "培训计划的状态或已入班人数已变化，请刷新后重试");
    ErrorCode PLAN_USER_NOT_EXISTS = new ErrorCode(1_081_002_100, "培训计划学员不存在");
    ErrorCode PLAN_USER_CANNOT_QUIT = new ErrorCode(1_081_002_101, "只有在训的学员允许退班");
    ErrorCode PLAN_USER_ALREADY_JOINED = new ErrorCode(1_081_002_102, "已加入该培训计划");
    ErrorCode PLAN_USER_REMIND_TOO_OFTEN = new ErrorCode(1_081_002_103, "所选学员 24 小时内已催学过");
    ErrorCode PLAN_USER_URGE_FAILED = new ErrorCode(1_081_002_104, "催学站内信发送失败，请稍后重试");
    ErrorCode SCHEDULE_NOT_EXISTS = new ErrorCode(1_081_002_200, "排课不存在");
    ErrorCode SCHEDULE_HAS_ATTENDANCE = new ErrorCode(1_081_002_203, "排课已有签到记录，只能取消不能删除");
    ErrorCode SCHEDULE_CANCELLED = new ErrorCode(1_081_002_204, "排课已取消");
    ErrorCode SCHEDULE_COURSE_NOT_IN_PLAN = new ErrorCode(1_081_002_206, "关联课程不在培训计划内");
    ErrorCode ATTENDANCE_USER_NOT_IN_PLAN = new ErrorCode(1_081_002_300, "该用户不是培训计划的在训学员");
    ErrorCode ATTENDANCE_SIGN_NOT_OPEN = new ErrorCode(1_081_002_301, "当前不在签到时间内");
    ErrorCode ATTENDANCE_SIGN_CODE_INVALID = new ErrorCode(1_081_002_302, "签到口令不正确，或已失效");
    ErrorCode ATTENDANCE_ALREADY_SIGNED = new ErrorCode(1_081_002_304, "已签到，请勿重复签到");
    ErrorCode PLAN_NOTICE_NOT_EXISTS = new ErrorCode(1_081_002_400, "培训计划公告不存在");
    ErrorCode PLAN_DISCUSSION_NOT_EXISTS = new ErrorCode(1_081_002_500, "培训计划讨论不存在");
    ErrorCode PLAN_DISCUSSION_NOT_TOPIC = new ErrorCode(1_081_002_501, "只能对讨论主题执行该操作");
    ErrorCode PLAN_DISCUSSION_HIDDEN = new ErrorCode(1_081_002_502, "该讨论已被隐藏");
    ErrorCode PLAN_DISCUSSION_DELETE_DENIED = new ErrorCode(1_081_002_503, "只能删除本人发布的讨论");
    ErrorCode PLAN_DISCUSSION_NO_ACCESS = new ErrorCode(1_081_002_504, "仅本培训计划的学员可参与班级讨论");

    // ========== 教学管理 1-081-003-000 ==========
    ErrorCode HOMEWORK_NOT_EXISTS = new ErrorCode(1_081_003_000, "作业提交记录不存在");
    ErrorCode HOMEWORK_STATUS_NOT_PENDING = new ErrorCode(1_081_003_001, "作业已批改或已有新的提交，请刷新后重试");
    ErrorCode HOMEWORK_CANNOT_SUBMIT = new ErrorCode(1_081_003_002, "作业已通过或课时已完成，无法再次提交");
    ErrorCode QA_NOT_EXISTS = new ErrorCode(1_081_003_100, "答疑不存在");
    ErrorCode QA_NOT_QUESTION = new ErrorCode(1_081_003_101, "只能对提问执行该操作");
    ErrorCode QA_DELETE_REPLIED = new ErrorCode(1_081_003_103, "提问已有回复，无法删除");
    ErrorCode QA_HIDDEN = new ErrorCode(1_081_003_104, "该提问已被隐藏");
    ErrorCode TEACHING_QUERY_ALL_DENIED = new ErrorCode(1_081_003_200, "没有查看全部教学数据的权限");
    ErrorCode TEACHING_NOT_OWNER = new ErrorCode(1_081_003_201, "只能操作本人负责的课程或场次");
    ErrorCode HOMEWORK_COMPLETE_ON_SUBMIT_CANNOT_REJECT = new ErrorCode(1_081_003_202, "该作业为提交即完课模式，不支持退回重交");

    // ========== 证书 1-081-004-000 ==========
    ErrorCode CERTIFICATE_TEMPLATE_NOT_EXISTS = new ErrorCode(1_081_004_000, "证书模板不存在");
    ErrorCode CERTIFICATE_TEMPLATE_USED_BY_COURSE = new ErrorCode(1_081_004_003, "证书模板已被课程使用，无法删除");
    ErrorCode CERTIFICATE_TEMPLATE_USED_BY_PLAN = new ErrorCode(1_081_004_004, "证书模板已被培训计划使用，无法删除");
    ErrorCode CERTIFICATE_NOT_EXISTS = new ErrorCode(1_081_004_100, "证书不存在");
    ErrorCode CERTIFICATE_REVOKED = new ErrorCode(1_081_004_101, "证书已撤销");
    ErrorCode CERTIFICATE_NOT_REVOKED = new ErrorCode(1_081_004_102, "只有已撤销的证书允许恢复");
    ErrorCode CERTIFICATE_SOURCE_INVALID = new ErrorCode(1_081_004_103, "该来源未达到发证条件");
    ErrorCode CERTIFICATE_ALREADY_ISSUED = new ErrorCode(1_081_004_105, "该来源已颁发证书，请勿重复颁发");

    // ========== 选课、学习与学分 1-081-005-000 ==========
    ErrorCode ENROLLMENT_NOT_EXISTS = new ErrorCode(1_081_005_000, "选课记录不存在");
    ErrorCode ENROLLMENT_WITHDRAWN = new ErrorCode(1_081_005_001, "已退课，无法继续学习");
    ErrorCode ENROLLMENT_PLAN_CANNOT_WITHDRAW = new ErrorCode(1_081_005_002, "培训计划内的选课请通过计划退班处理");
    ErrorCode ENROLLMENT_CANNOT_WITHDRAW = new ErrorCode(1_081_005_003, "选课已完成或已退课，无法退课");
    ErrorCode ENROLLMENT_ALREADY_EXISTS = new ErrorCode(1_081_005_004, "已选过该课程");
    ErrorCode LESSON_RECORD_LOCKED = new ErrorCode(1_081_005_100, "请先完成前面的课时");
    ErrorCode LESSON_RECORD_COURSE_LOCKED = new ErrorCode(1_081_005_101, "请先完成前面的必修课程");
    ErrorCode LESSON_RECORD_TYPE_NOT_MEDIA = new ErrorCode(1_081_005_102, "作业课时不支持上报学习进度");
    ErrorCode LESSON_RECORD_TYPE_CANNOT_COMPLETE = new ErrorCode(1_081_005_103, "该类型课时不能直接申请完课");
    ErrorCode LESSON_RECORD_ALREADY_FINISHED = new ErrorCode(1_081_005_105, "该课时已完成，无需核销");
    ErrorCode LESSON_RECORD_DWELL_NOT_ENOUGH = new ErrorCode(1_081_005_106, "停留学习时长未达标，还需继续学习 {} 秒");
    ErrorCode ENROLLMENT_CANNOT_UPDATE_DEADLINE = new ErrorCode(1_081_005_107, "选课已完成或已退课，无法修改截止时间");
    ErrorCode ENROLLMENT_ACKNOWLEDGE_NOT_ALLOWED = new ErrorCode(1_081_005_108, "该课程未开启合规承诺或尚未完成全部课时");
    ErrorCode ENROLLMENT_SIGN_OFF_NOT_ALLOWED = new ErrorCode(1_081_005_109, "该课程未开启讲师签字核验或尚未完成全部课时");
    ErrorCode ENROLLMENT_SIGN_OFF_WAIT_ACKNOWLEDGE = new ErrorCode(1_081_005_110, "请等待学员先完成合规承诺确认");
    ErrorCode LESSON_NOTE_NOT_EXISTS = new ErrorCode(1_081_005_111, "学习笔记不存在");
    ErrorCode LESSON_NOTE_CONTENT_EMPTY = new ErrorCode(1_081_005_112, "笔记内容与划词摘录不能同时为空");

    // ========== 学习中心 1-081-006-000 ==========
    ErrorCode PORTAL_COURSE_NOT_OPEN = new ErrorCode(1_081_006_000, "该课程未开放自主选课");
    ErrorCode PORTAL_PLAN_NOT_OPEN = new ErrorCode(1_081_006_001, "该培训计划未开放报名");
    ErrorCode PORTAL_PLAN_ENROLL_ENDED = new ErrorCode(1_081_006_002, "报名已截止");
    ErrorCode PORTAL_PLAN_OUT_OF_SCOPE = new ErrorCode(1_081_006_003, "不在该培训计划的报名范围内");
    ErrorCode PORTAL_PLAN_CANNOT_QUIT = new ErrorCode(1_081_006_004, "只有自主报名且未结业的培训计划允许退班");
    ErrorCode PORTAL_COURSE_OUT_OF_SCOPE = new ErrorCode(1_081_006_005, "不在该课程的可见部门范围内");
    ErrorCode PORTAL_COURSE_UPCOMING = new ErrorCode(1_081_006_006, "该课程即将上线，暂未开放选课");

}
