package cn.iocoder.yudao.module.lms.service.teaching;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.util.JdbcUtils;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.qa.LmsPortalQaCreateReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.qa.LmsPortalQaPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa.LmsTeachingQaHideReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa.LmsTeachingQaPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa.LmsTeachingQaReplyReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa.LmsTeachingQaTopReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.teaching.LmsCourseQaDO;
import cn.iocoder.yudao.module.lms.dal.mysql.teaching.LmsCourseQaMapper;
import cn.iocoder.yudao.module.lms.enums.LmsNotifyTemplateConstants;
import cn.iocoder.yudao.module.lms.enums.LmsPermissionConstants;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import cn.iocoder.yudao.module.lms.service.permission.LmsTeachingPermissionService;
import cn.iocoder.yudao.module.lms.service.study.LmsLearnService;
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
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.anyMatch;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;

/**
 * LMS 课程答疑 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class LmsCourseQaServiceImpl implements LmsCourseQaService {

    @Resource
    private LmsCourseQaMapper courseQaMapper;

    @Resource
    private LmsCourseService courseService;
    @Resource
    private LmsLearnService learnService;
    @Resource
    private LmsTeachingPermissionService teachingPermissionService;

    @Resource
    private NotifyMessageSendApi notifyMessageSendApi;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createQuestion(LmsPortalQaCreateReqVO createReqVO, Long userId) {
        // 1.1 校验选课；课时级提问还需校验课时
        LmsEnrollmentDO enrollment = learnService.validateEnrollmentAccess(createReqVO.getEnrollmentId(), userId);
        Long lessonId = ObjUtil.defaultIfNull(createReqVO.getLessonId(), 0L);
        if (lessonId > 0) {
            learnService.validateLessonAccess(enrollment.getId(), lessonId, userId);
        }
        // 1.2 追问时，校验是本人在该课程的提问
        LmsCourseQaDO parent = null;
        if (ObjUtil.defaultIfNull(createReqVO.getParentId(), LmsCourseQaDO.PARENT_ID_ROOT) > 0) {
            parent = validateOwnQaExists(createReqVO.getParentId(), userId);
            if (ObjUtil.notEqual(parent.getCourseId(), enrollment.getCourseId())) {
                throw exception(QA_NOT_EXISTS);
            }
            validateQuestionVisible(parent);
        }

        // 2. 插入提问或追问
        LocalDateTime now = LocalDateTime.now();
        LmsCourseQaDO qa = new LmsCourseQaDO().setCourseId(enrollment.getCourseId())
                .setLessonId(parent == null ? lessonId : parent.getLessonId())
                .setParentId(parent == null ? LmsCourseQaDO.PARENT_ID_ROOT : parent.getId())
                .setUserId(userId).setContent(createReqVO.getContent()).setPicUrls(createReqVO.getPicUrls())
                .setLecturerReply(false).setReplied(false).setReplyCount(0).setTop(false).setHidden(false)
                .setLastAskTime(parent == null ? now : null);
        courseQaMapper.insert(qa);

        // 3. 追问后，原提问重新待回复
        if (parent != null) {
            LmsCourseQaDO updateObj = new LmsCourseQaDO().setId(parent.getId()).setReplied(false).setLastAskTime(now);
            courseQaMapper.updateById(updateObj);
        }
        return qa.getId();
    }

    @VisibleForTesting
    LmsCourseQaDO validateOwnQaExists(Long id, Long userId) {
        // 1. 校验存在
        LmsCourseQaDO qa = courseQaMapper.selectById(id);
        if (qa == null) {
            throw exception(QA_NOT_EXISTS);
        }
        // 2. 校验归属本人；他人的答疑按不存在处理
        if (ObjUtil.notEqual(qa.getUserId(), userId)) {
            throw exception(QA_NOT_EXISTS);
        }
        return qa;
    }

    @VisibleForTesting
    static void validateQuestion(LmsCourseQaDO qa) {
        if (ObjUtil.notEqual(qa.getParentId(), LmsCourseQaDO.PARENT_ID_ROOT)) {
            throw exception(QA_NOT_QUESTION);
        }
    }

    @VisibleForTesting
    static void validateQuestionVisible(LmsCourseQaDO question) {
        validateQuestion(question);
        if (Boolean.TRUE.equals(question.getHidden())) {
            throw exception(QA_HIDDEN);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteQuestion(Long id, Long userId) {
        // 1.1 校验是本人的提问
        LmsCourseQaDO question = validateOwnQaExists(id, userId);
        validateQuestion(question);
        // 1.2 校验没有教学方回复
        List<LmsCourseQaDO> replies = courseQaMapper.selectListByParentIds(Collections.singleton(id));
        if (anyMatch(replies, reply -> Boolean.TRUE.equals(reply.getLecturerReply()))) {
            throw exception(QA_DELETE_REPLIED);
        }

        // 2.1 删除提问；按没有回复的条件删除，避免删除时教学方刚好回复
        int deleteCount = courseQaMapper.deleteByIdAndReplyCount(id, 0);
        if (deleteCount == 0) {
            throw exception(QA_DELETE_REPLIED);
        }
        // 2.2 删除追问
        if (CollUtil.isNotEmpty(replies)) {
            courseQaMapper.deleteByIds(convertSet(replies, LmsCourseQaDO::getId));
        }
    }

    @Override
    public PageResult<LmsCourseQaDO> getPortalQaPage(LmsPortalQaPageReqVO pageReqVO, Long userId) {
        LmsEnrollmentDO enrollment = learnService.validateEnrollmentAccess(pageReqVO.getEnrollmentId(), userId);
        return courseQaMapper.selectPageByCourseIdAndParentId(pageReqVO, enrollment.getCourseId(),
                LmsCourseQaDO.PARENT_ID_ROOT);
    }

    @Override
    public PageResult<LmsCourseQaDO> getTeachingQaPage(LmsTeachingQaPageReqVO pageReqVO, Long userId) {
        Set<Long> courseIds = teachingPermissionService.getCourseIds(pageReqVO.getQueryAll(),
                LmsPermissionConstants.TEACHING_QA_QUERY_ALL, userId);
        if (courseIds != null && courseIds.isEmpty()) {
            return PageResult.empty();
        }
        return courseQaMapper.selectPageByParentId(pageReqVO, LmsCourseQaDO.PARENT_ID_ROOT, courseIds);
    }

    @Override
    public List<LmsCourseQaDO> getQaListByParentIds(Collection<Long> parentIds) {
        if (CollUtil.isEmpty(parentIds)) {
            return Collections.emptyList();
        }
        return courseQaMapper.selectListByParentIds(parentIds);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long replyQuestion(LmsTeachingQaReplyReqVO replyReqVO, Long userId) {
        // 1. 校验归属与状态
        LmsCourseQaDO question = validateQaForTeaching(replyReqVO.getId(), userId);
        validateQuestionVisible(question);

        // 2.1 插入回复
        LmsCourseQaDO reply = new LmsCourseQaDO().setCourseId(question.getCourseId()).setLessonId(question.getLessonId())
                .setParentId(question.getId()).setUserId(userId).setContent(replyReqVO.getContent())
                .setPicUrls(replyReqVO.getPicUrls()).setLecturerReply(true).setReplied(true)
                .setTop(false).setHidden(false);
        courseQaMapper.insert(reply);
        // 2.2 更新提问为已答复，并累加回复数；提问刚好被删除时，回滚回复
        int updateCount = courseQaMapper.updateReplyCountIncr(question.getId(), 1);
        if (updateCount == 0) {
            throw exception(QA_NOT_EXISTS);
        }

        // 3. 提交后通知提问人
        if (ObjUtil.notEqual(question.getUserId(), userId)) {
            JdbcUtils.executeAfterCommit(() -> sendReplyMessage(question));
        }
        return reply.getId();
    }

    @VisibleForTesting
    LmsCourseQaDO validateQaForTeaching(Long id, Long userId) {
        // 1. 校验存在
        LmsCourseQaDO qa = courseQaMapper.selectById(id);
        if (qa == null) {
            throw exception(QA_NOT_EXISTS);
        }
        // 2. 校验课程归属
        teachingPermissionService.validateCourseOwner(qa.getCourseId(), LmsPermissionConstants.TEACHING_QA_QUERY_ALL, userId);
        return qa;
    }

    /**
     * 发送回复站内信，通知提问人；发送失败只记录日志，不影响回复
     *
     * @param question 提问
     */
    private void sendReplyMessage(LmsCourseQaDO question) {
        try {
            LmsCourseDO course = courseService.getCourse(question.getCourseId());
            notifyMessageSendApi.sendSingleMessageToAdmin(new NotifySendSingleToUserReqDTO().setUserId(question.getUserId())
                    .setTemplateCode(LmsNotifyTemplateConstants.QA_REPLY)
                    .setTemplateParams(MapUtil.<String, Object>builder("courseName", course == null ? "" : course.getName())
                            .put("question", StrUtil.maxLength(question.getContent(), 50)).build()));
        } catch (Exception ex) {
            log.error("[sendReplyMessage][提问({}) 学员({}) 发送回复站内信失败]", question.getId(), question.getUserId(), ex);
        }
    }

    @Override
    public void updateQuestionTop(LmsTeachingQaTopReqVO topReqVO, Long userId) {
        // 1. 校验归属与状态
        LmsCourseQaDO question = validateQaForTeaching(topReqVO.getId(), userId);
        validateQuestionVisible(question);

        // 2. 更新置顶
        LmsCourseQaDO updateObj = new LmsCourseQaDO().setId(question.getId()).setTop(topReqVO.getTop());
        courseQaMapper.updateById(updateObj);
    }

    @Override
    public void updateQuestionHidden(LmsTeachingQaHideReqVO hideReqVO, Long userId) {
        // 1. 校验归属，且为提问
        LmsCourseQaDO question = validateQaForTeaching(hideReqVO.getId(), userId);
        validateQuestion(question);

        // 2. 更新隐藏状态，同时取消置顶
        if (Boolean.TRUE.equals(hideReqVO.getHidden())) {
            courseQaMapper.updateHiddenById(question.getId(), true, userId, LocalDateTime.now());
        } else {
            courseQaMapper.updateHiddenById(question.getId(), false, null, null);
        }
    }

    @Override
    public Long getCourseQaCountByCourseId(Long courseId) {
        return courseQaMapper.selectCountByCourseId(courseId);
    }

}
