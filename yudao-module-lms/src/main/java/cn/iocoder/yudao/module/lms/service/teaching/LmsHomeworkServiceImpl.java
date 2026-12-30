package cn.iocoder.yudao.module.lms.service.teaching;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.mybatis.core.util.JdbcUtils;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.homework.LmsPortalHomeworkSubmitReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.homework.LmsTeachingHomeworkApproveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.homework.LmsTeachingHomeworkPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.homework.LmsTeachingHomeworkRejectReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsLessonRecordDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.teaching.LmsHomeworkRecordDO;
import cn.iocoder.yudao.module.lms.dal.mysql.teaching.LmsHomeworkRecordMapper;
import cn.iocoder.yudao.module.lms.enums.LmsNotifyTemplateConstants;
import cn.iocoder.yudao.module.lms.enums.LmsPermissionConstants;
import cn.iocoder.yudao.module.lms.enums.course.LmsLessonTypeEnum;
import cn.iocoder.yudao.module.lms.enums.study.LmsEnrollmentStatusEnum;
import cn.iocoder.yudao.module.lms.enums.teaching.LmsHomeworkStatusEnum;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseLessonService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import cn.iocoder.yudao.module.lms.service.permission.LmsTeachingPermissionService;
import cn.iocoder.yudao.module.lms.service.study.LmsEnrollmentService;
import cn.iocoder.yudao.module.lms.service.study.LmsLearnService;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsLessonAccessRespBO;
import cn.iocoder.yudao.module.lms.service.teaching.bo.LmsMyHomeworkRespBO;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.notify.dto.NotifySendSingleToUserReqDTO;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;

/**
 * LMS 作业 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class LmsHomeworkServiceImpl implements LmsHomeworkService {

    @Resource
    private LmsHomeworkRecordMapper homeworkRecordMapper;

    @Resource
    private LmsLearnService learnService;
    @Resource
    private LmsEnrollmentService enrollmentService;
    @Resource
    private LmsCourseService courseService;
    @Resource
    private LmsCourseLessonService courseLessonService;
    @Resource
    private LmsTeachingPermissionService teachingPermissionService;

    @Resource
    private NotifyMessageSendApi notifyMessageSendApi;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long submitHomework(LmsPortalHomeworkSubmitReqVO submitReqVO, Long userId) {
        // 1. 校验课时可访问，且为作业
        LmsLessonAccessRespBO access = validateHomeworkLesson(submitReqVO.getEnrollmentId(), submitReqVO.getLessonId(), userId);

        // 2. 校验允许提交
        LmsEnrollmentDO enrollment = access.getEnrollment();
        LmsLessonRecordDO record = learnService.getOrCreateLessonRecord(enrollment, access.getLesson());
        LmsHomeworkRecordDO latest = homeworkRecordMapper.selectByLessonRecordIdAndLatest(record.getId());
        if (!canSubmit(record, latest)) {
            throw exception(HOMEWORK_CANNOT_SUBMIT);
        }

        // 3. 提交作业
        LmsCourseLessonDO lesson = access.getLesson();
        Long homeworkId;
        if (latest != null && LmsHomeworkStatusEnum.PENDING.getStatus().equals(latest.getStatus())) {
            // 3.1 待批改时原地改答，不新增轮次；条件更新，避免与批改并发
            LmsHomeworkRecordDO updateObj = new LmsHomeworkRecordDO().setQuestion(lesson.getContent())
                    .setContent(StrUtil.nullToEmpty(submitReqVO.getContent()))
                    .setAttachments(CollUtil.emptyIfNull(BeanUtils.toBean(submitReqVO.getAttachments(), LmsCourseDO.Attachment.class)))
                    .setSubmitTime(LocalDateTime.now());
            int updateCount = homeworkRecordMapper.updateSubmitByIdAndLatestAndPending(latest.getId(), updateObj);
            if (updateCount == 0) {
                throw exception(HOMEWORK_STATUS_NOT_PENDING);
            }
            homeworkId = latest.getId();
        } else {
            // 3.2 插入新一轮提交，旧记录不再是最新
            if (latest != null) {
                LmsHomeworkRecordDO updateObj = new LmsHomeworkRecordDO().setId(latest.getId()).setLatest(false);
                homeworkRecordMapper.updateById(updateObj);
            }
            LmsHomeworkRecordDO homework = new LmsHomeworkRecordDO().setLessonRecordId(record.getId()).setUserId(userId)
                    .setCourseId(enrollment.getCourseId()).setLessonId(lesson.getId())
                    .setAttemptIndex(latest == null ? 1 : latest.getAttemptIndex() + 1).setLatest(true)
                    .setQuestion(lesson.getContent()).setContent(submitReqVO.getContent())
                    .setAttachments(BeanUtils.toBean(submitReqVO.getAttachments(), LmsCourseDO.Attachment.class))
                    .setSubmitTime(LocalDateTime.now()).setStatus(LmsHomeworkStatusEnum.PENDING.getStatus())
                    .setPlanId(enrollment.getPlanId());
            homeworkRecordMapper.insert(homework);
            homeworkId = homework.getId();
        }

        // 4. 提交即完课时，置课时完成；讲师仍可批改打分，但不允许退回
        if (Boolean.TRUE.equals(lesson.getCompleteOnSubmit()) && Boolean.FALSE.equals(record.getFinished())) {
            learnService.finishLessonRecord(record);
        }

        // 5. 记录最近学习，并刷新选课进度
        enrollmentService.refreshEnrollmentProgress(enrollment.getId(), lesson.getId());
        return homeworkId;
    }

    /**
     * 判断是否允许提交作业：课时未完成，且没有提交过、最新一轮待批改（原地改答）或被退回
     *
     * @param record 课时学习记录，未学习时为空
     * @param latest 最新一轮提交，未提交时为空
     * @return 是否允许提交
     */
    private static boolean canSubmit(LmsLessonRecordDO record, LmsHomeworkRecordDO latest) {
        if (record != null && Boolean.TRUE.equals(record.getFinished())) {
            return false;
        }
        return latest == null || LmsHomeworkStatusEnum.PENDING.getStatus().equals(latest.getStatus())
                || LmsHomeworkStatusEnum.REJECTED.getStatus().equals(latest.getStatus());
    }

    @VisibleForTesting
    LmsLessonAccessRespBO validateHomeworkLesson(Long enrollmentId, Long lessonId, Long userId) {
        LmsLessonAccessRespBO access = learnService.validateLessonAccess(enrollmentId, lessonId, userId);
        if (ObjUtil.notEqual(access.getLesson().getType(), LmsLessonTypeEnum.HOMEWORK.getType())) {
            throw exception(LESSON_NOT_EXISTS);
        }
        return access;
    }

    @Override
    public LmsMyHomeworkRespBO getMyHomework(Long enrollmentId, Long lessonId, Long userId) {
        // 1. 校验课时可访问，且为作业
        LmsLessonAccessRespBO access = validateHomeworkLesson(enrollmentId, lessonId, userId);

        // 2. 查询提交记录
        LmsLessonRecordDO record = access.getRecord();
        List<LmsHomeworkRecordDO> histories = record == null ? Collections.emptyList()
                : getHomeworkListByLessonRecordId(record.getId());
        return new LmsMyHomeworkRespBO(access.getLesson(), canSubmit(record, CollUtil.getFirst(histories)), histories);
    }

    @Override
    public PageResult<LmsHomeworkRecordDO> getHomeworkPage(LmsTeachingHomeworkPageReqVO pageReqVO, Long userId) {
        Set<Long> courseIds = teachingPermissionService.getCourseIds(pageReqVO.getQueryAll(),
                LmsPermissionConstants.TEACHING_HOMEWORK_QUERY_ALL, userId);
        if (courseIds != null && courseIds.isEmpty()) {
            return PageResult.empty();
        }
        return homeworkRecordMapper.selectPage(pageReqVO, courseIds);
    }

    @Override
    public LmsHomeworkRecordDO getHomework(Long id, Long userId) {
        // 学员视角试学的作业不进入批改，按不存在处理
        LmsHomeworkRecordDO homework = homeworkRecordMapper.selectById(id);
        if (homework == null || LmsEnrollmentDO.PLAN_ID_PREVIEW.equals(homework.getPlanId())) {
            throw exception(HOMEWORK_NOT_EXISTS);
        }
        teachingPermissionService.validateCourseOwner(homework.getCourseId(), LmsPermissionConstants.TEACHING_HOMEWORK_QUERY_ALL, userId);
        return homework;
    }

    @Override
    public List<LmsHomeworkRecordDO> getHomeworkListByLessonRecordId(Long lessonRecordId) {
        return homeworkRecordMapper.selectListByLessonRecordId(lessonRecordId);
    }

    @Override
    public void deletePreviewHomeworkRecordsByLessonRecordIds(Collection<Long> lessonRecordIds) {
        deleteHomeworkListByLessonRecordIds(lessonRecordIds, LmsEnrollmentDO.PLAN_ID_PREVIEW);
    }

    @Override
    public void deleteHomeworkListByLessonRecordIds(Collection<Long> lessonRecordIds, Long planId) {
        if (CollUtil.isEmpty(lessonRecordIds)) {
            return;
        }
        homeworkRecordMapper.deleteListByLessonRecordIdsAndPlanId(lessonRecordIds, planId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void approveHomework(LmsTeachingHomeworkApproveReqVO approveReqVO, Long userId) {
        // 1. 校验归属，以及课时学习记录与选课
        LmsHomeworkRecordDO homework = getHomework(approveReqVO.getId(), userId);
        LmsLessonRecordDO record = validateHomeworkLessonRecord(homework);

        // 2. 更新批改结果；只更新最新且待批改的一轮
        LmsHomeworkRecordDO updateObj = new LmsHomeworkRecordDO().setStatus(LmsHomeworkStatusEnum.APPROVED.getStatus())
                .setScore(approveReqVO.getScore()).setComment(StrUtil.nullToEmpty(approveReqVO.getComment()))
                .setGraderUserId(userId).setGradeTime(LocalDateTime.now());
        updateHomeworkGrade(homework.getId(), approveReqVO.getSubmitTime(), updateObj);

        // 3. 置课时完成，并刷新选课进度
        if (Boolean.FALSE.equals(record.getFinished())) {
            learnService.finishLessonRecord(record);
        }
        enrollmentService.refreshEnrollmentProgress(record.getEnrollmentId(), null);
    }

    /**
     * 校验作业所属的课时学习记录存在，且选课未退课
     *
     * @param homework 作业记录
     * @return 课时学习记录
     */
    @VisibleForTesting
    LmsLessonRecordDO validateHomeworkLessonRecord(LmsHomeworkRecordDO homework) {
        // 1. 校验课时学习记录存在
        LmsLessonRecordDO record = learnService.getLessonRecord(homework.getLessonRecordId());
        if (record == null) {
            throw exception(HOMEWORK_NOT_EXISTS);
        }

        // 2. 校验选课存在且未退课
        LmsEnrollmentDO enrollment = enrollmentService.validateEnrollmentExists(record.getEnrollmentId());
        if (LmsEnrollmentStatusEnum.WITHDRAWN.getStatus().equals(enrollment.getStatus())) {
            throw exception(ENROLLMENT_WITHDRAWN);
        }
        return record;
    }

    /**
     * 更新作业的批改结果；不是最新一轮、已批改，或学员已改答（提交时间不一致）时，抛出异常
     *
     * @param id         作业记录编号
     * @param submitTime 讲师批改时看到的学员提交时间，为空时不校验
     * @param updateObj  批改结果
     */
    private void updateHomeworkGrade(Long id, LocalDateTime submitTime, LmsHomeworkRecordDO updateObj) {
        int updateCount = homeworkRecordMapper.updateGradeByIdAndLatestAndPending(id, submitTime, updateObj);
        if (updateCount == 0) {
            throw exception(HOMEWORK_STATUS_NOT_PENDING);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void rejectHomework(LmsTeachingHomeworkRejectReqVO rejectReqVO, Long userId) {
        // 1.1 校验归属，以及课时学习记录与选课
        LmsHomeworkRecordDO homework = getHomework(rejectReqVO.getId(), userId);
        validateHomeworkLessonRecord(homework);
        // 1.2 提交即完课时，课时已完成并可能已结算学分、证书，不允许退回
        LmsCourseLessonDO lesson = courseLessonService.getLesson(homework.getLessonId());
        if (lesson != null && Boolean.TRUE.equals(lesson.getCompleteOnSubmit())) {
            throw exception(HOMEWORK_COMPLETE_ON_SUBMIT_CANNOT_REJECT);
        }

        // 2. 更新批改结果；只更新最新且待批改的一轮
        LmsHomeworkRecordDO updateObj = new LmsHomeworkRecordDO().setStatus(LmsHomeworkStatusEnum.REJECTED.getStatus())
                .setComment(rejectReqVO.getComment()).setGraderUserId(userId).setGradeTime(LocalDateTime.now());
        updateHomeworkGrade(homework.getId(), rejectReqVO.getSubmitTime(), updateObj);

        // 3. 提交后通知学员
        JdbcUtils.executeAfterCommit(() -> sendRejectMessage(homework, rejectReqVO.getComment()));
    }

    /**
     * 发送作业退回站内信，通知学员；发送失败只记录日志，不影响批改
     *
     * @param homework 作业记录
     * @param comment  批改评语
     */
    private void sendRejectMessage(LmsHomeworkRecordDO homework, String comment) {
        try {
            LmsCourseDO course = courseService.getCourse(homework.getCourseId());
            LmsCourseLessonDO lesson = courseLessonService.getLesson(homework.getLessonId());
            notifyMessageSendApi.sendSingleMessageToAdmin(new NotifySendSingleToUserReqDTO().setUserId(homework.getUserId())
                    .setTemplateCode(LmsNotifyTemplateConstants.HOMEWORK_REJECT)
                    .setTemplateParams(MapUtil.<String, Object>builder("courseName", course == null ? "" : course.getName())
                            .put("lessonName", lesson == null ? "" : lesson.getName()).put("comment", comment).build()));
        } catch (Exception ex) {
            log.error("[sendRejectMessage][作业({}) 学员({}) 发送驳回站内信失败]", homework.getId(), homework.getUserId(), ex);
        }
    }

}
