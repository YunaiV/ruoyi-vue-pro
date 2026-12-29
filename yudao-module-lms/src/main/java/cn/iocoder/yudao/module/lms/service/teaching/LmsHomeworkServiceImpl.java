package cn.iocoder.yudao.module.lms.service.teaching;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.mybatis.core.util.JdbcUtils;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.file.LmsFileRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.homework.LmsPortalHomeworkRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.homework.LmsPortalHomeworkSubmitReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.homework.LmsHomeworkRespVO;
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
import cn.iocoder.yudao.module.lms.enums.teaching.LmsHomeworkStatusEnum;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseLessonService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import cn.iocoder.yudao.module.lms.service.permission.LmsTeachingPermissionService;
import cn.iocoder.yudao.module.lms.service.study.LmsEnrollmentService;
import cn.iocoder.yudao.module.lms.service.study.LmsLearnService;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsLessonAccessRespBO;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.notify.dto.NotifySendSingleToUserReqDTO;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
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

    // TODO @AI：大家都有 notify 么？还是这个是我们 yy 出来的？
    @Resource
    private NotifyMessageSendApi notifyMessageSendApi;

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public Long submitHomework(Long userId, LmsPortalHomeworkSubmitReqVO submitReqVO) {
        // 1.1 校验课时可访问，且为作业
        LmsLessonAccessRespBO access = validateHomeworkLesson(userId, submitReqVO.getEnrollmentId(), submitReqVO.getLessonId());
        // 1.2 校验提交内容
        if (StrUtil.isBlank(submitReqVO.getContent()) && CollUtil.isEmpty(submitReqVO.getAttachments())) {
            throw exception(HOMEWORK_CONTENT_REQUIRED);
        }

        // 2. 锁定选课与课时记录后，校验允许提交
        LmsEnrollmentDO enrollment = enrollmentService.validateEnrollmentForUpdate(access.getEnrollment().getId());
        LmsLessonRecordDO record = learnService.getOrCreateLessonRecordForUpdate(enrollment, access.getLesson());
        LmsHomeworkRecordDO latest = homeworkRecordMapper.selectLatestByLessonRecordId(record.getId());
        if (!canSubmit(record, latest)) {
            throw exception(HOMEWORK_CANNOT_SUBMIT);
        }

        // 3. 插入新一轮提交，旧记录不再是最新
        if (latest != null) {
            homeworkRecordMapper.updateById(new LmsHomeworkRecordDO().setId(latest.getId()).setLatest(false));
        }
        LmsHomeworkRecordDO homework = new LmsHomeworkRecordDO().setLessonRecordId(record.getId()).setUserId(userId)
                .setCourseId(enrollment.getCourseId()).setLessonId(access.getLesson().getId())
                .setAttemptIndex(latest == null ? 1 : latest.getAttemptIndex() + 1).setLatest(true)
                .setQuestion(access.getLesson().getContent()).setContent(submitReqVO.getContent())
                .setAttachments(BeanUtils.toBean(submitReqVO.getAttachments(), LmsCourseDO.Attachment.class))
                .setSubmitTime(LocalDateTime.now()).setStatus(LmsHomeworkStatusEnum.PENDING.getStatus());
        homeworkRecordMapper.insert(homework);

        // 4. 记录最近学习
        enrollmentService.refreshEnrollmentProgress(enrollment.getId(), access.getLesson().getId());
        return homework.getId();
    }

    private static boolean canSubmit(LmsLessonRecordDO record, LmsHomeworkRecordDO latest) {
        if (record != null && Boolean.TRUE.equals(record.getFinished())) {
            return false;
        }
        return latest == null || LmsHomeworkStatusEnum.REJECTED.getStatus().equals(latest.getStatus());
    }

    @VisibleForTesting
    LmsLessonAccessRespBO validateHomeworkLesson(Long userId, Long enrollmentId, Long lessonId) {
        LmsLessonAccessRespBO access = learnService.validateLessonAccess(userId, enrollmentId, lessonId);
        if (ObjUtil.notEqual(access.getLesson().getType(), LmsLessonTypeEnum.HOMEWORK.getType())) {
            throw exception(LESSON_NOT_EXISTS);
        }
        return access;
    }

    @Override
    public LmsPortalHomeworkRespVO getMyHomework(Long userId, Long enrollmentId, Long lessonId) {
        // 1. 查询提交记录
        LmsLessonAccessRespBO access = validateHomeworkLesson(userId, enrollmentId, lessonId);
        List<LmsHomeworkRecordDO> histories = access.getRecord() == null ? Collections.emptyList()
                : getHomeworkList(access.getRecord().getId());

        // 2. 拼装返回
        List<LmsHomeworkRespVO> historyVOs = convertList(histories, homework -> BeanUtils.toBean(homework, LmsHomeworkRespVO.class)
                .setAttachments(BeanUtils.toBean(homework.getAttachments(), LmsFileRespVO.class)));
        return new LmsPortalHomeworkRespVO().setQuestion(access.getLesson().getContent())
                .setCanSubmit(canSubmit(access.getRecord(), CollUtil.getFirst(histories)))
                .setLatest(CollUtil.getFirst(historyVOs)).setHistories(historyVOs);
    }

    @Override
    public PageResult<LmsHomeworkRecordDO> getHomeworkPage(Long userId, LmsTeachingHomeworkPageReqVO pageReqVO) {
        Set<Long> courseIds = teachingPermissionService.getCourseIds(userId, pageReqVO.getQueryAll(),
                LmsPermissionConstants.TEACHING_HOMEWORK_QUERY_ALL);
        if (courseIds != null && courseIds.isEmpty()) {
            return PageResult.empty();
        }
        return homeworkRecordMapper.selectPage(pageReqVO, courseIds);
    }

    @Override
    public LmsHomeworkRecordDO getHomework(Long userId, Long id) {
        LmsHomeworkRecordDO homework = homeworkRecordMapper.selectById(id);
        if (homework == null) {
            throw exception(HOMEWORK_NOT_EXISTS);
        }
        teachingPermissionService.validateCourseOwner(userId, homework.getCourseId(), LmsPermissionConstants.TEACHING_HOMEWORK_QUERY_ALL);
        return homework;
    }

    @Override
    public List<LmsHomeworkRecordDO> getHomeworkList(Long lessonRecordId) {
        return homeworkRecordMapper.selectListByLessonRecordId(lessonRecordId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void approveHomework(Long userId, LmsTeachingHomeworkApproveReqVO approveReqVO) {
        // 1. 校验归属，并按“选课、课时记录、作业”的顺序加锁
        LmsHomeworkRecordDO homework = getHomework(userId, approveReqVO.getId());
        LmsLessonRecordDO record = lockLessonRecord(homework);

        // 2. 更新批改结果；只更新最新且待批改的一轮
        gradeHomework(homework.getId(), new LmsHomeworkRecordDO().setStatus(LmsHomeworkStatusEnum.APPROVED.getStatus())
                .setScore(approveReqVO.getScore()).setComment(StrUtil.nullToEmpty(approveReqVO.getComment()))
                .setGraderUserId(userId).setGradeTime(LocalDateTime.now()));

        // 3. 置课时完成，并刷新选课进度
        if (!Boolean.TRUE.equals(record.getFinished())) {
            learnService.finishLessonRecord(record);
        }
        enrollmentService.refreshEnrollmentProgress(record.getEnrollmentId(), null);
    }

    private LmsLessonRecordDO lockLessonRecord(LmsHomeworkRecordDO homework) {
        LmsLessonRecordDO record = learnService.getLessonRecord(homework.getLessonRecordId());
        if (record == null) {
            throw exception(HOMEWORK_NOT_EXISTS);
        }
        enrollmentService.validateEnrollmentForUpdate(record.getEnrollmentId());
        return learnService.getLessonRecordForUpdate(record.getId());
    }

    private void gradeHomework(Long id, LmsHomeworkRecordDO updateObj) {
        if (homeworkRecordMapper.updateGradeById(id, updateObj) == 0) {
            throw exception(HOMEWORK_STATUS_NOT_PENDING);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void rejectHomework(Long userId, LmsTeachingHomeworkRejectReqVO rejectReqVO) {
        // 1. 校验归属，并加锁
        LmsHomeworkRecordDO homework = getHomework(userId, rejectReqVO.getId());
        lockLessonRecord(homework);

        // 2. 更新批改结果
        gradeHomework(homework.getId(), new LmsHomeworkRecordDO().setStatus(LmsHomeworkStatusEnum.REJECTED.getStatus())
                .setComment(rejectReqVO.getComment()).setGraderUserId(userId).setGradeTime(LocalDateTime.now()));

        // 3. 提交后通知学员
        JdbcUtils.executeAfterCommit(() -> sendRejectMessage(homework, rejectReqVO.getComment()));
    }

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
