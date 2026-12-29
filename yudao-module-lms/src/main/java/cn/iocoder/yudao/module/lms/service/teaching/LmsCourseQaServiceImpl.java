package cn.iocoder.yudao.module.lms.service.teaching;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.mybatis.core.util.JdbcUtils;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.qa.LmsPortalQaCreateReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.qa.LmsPortalQaPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa.LmsCourseQaRespVO;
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
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.anyMatch;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;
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
    private AdminUserApi adminUserApi;
    @Resource
    private NotifyMessageSendApi notifyMessageSendApi;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createQuestion(Long userId, LmsPortalQaCreateReqVO createReqVO) {
        // 1.1 校验选课；课时级提问还需校验课时
        LmsEnrollmentDO enrollment = learnService.validateEnrollmentAccess(userId, createReqVO.getEnrollmentId());
        Long lessonId = ObjUtil.defaultIfNull(createReqVO.getLessonId(), 0L);
        if (lessonId > 0) {
            learnService.validateLessonAccess(userId, enrollment.getId(), lessonId);
        }
        // 1.2 追问时，锁定并校验是本人在该课程的提问
        LmsCourseQaDO parent = null;
        if (ObjUtil.defaultIfNull(createReqVO.getParentId(), LmsCourseQaDO.PARENT_ID_ROOT) > 0) {
            parent = courseQaMapper.selectByIdForUpdate(createReqVO.getParentId());
            if (parent == null || ObjUtil.notEqual(parent.getUserId(), userId)
                    || ObjUtil.notEqual(parent.getCourseId(), enrollment.getCourseId())) {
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
                .setLecturerReply(false).setReplied(false)
                .setLastAskTime(parent == null ? now : null);
        courseQaMapper.insert(qa);

        // 3. 追问后，原提问重新待回复
        if (parent != null) {
            courseQaMapper.updateById(new LmsCourseQaDO().setId(parent.getId())
                    .setReplied(false).setLastAskTime(now));
        }
        return qa.getId();
    }

    @VisibleForTesting
    static void validateQuestionVisible(LmsCourseQaDO question) {
        if (ObjUtil.notEqual(question.getParentId(), LmsCourseQaDO.PARENT_ID_ROOT)) {
            throw exception(QA_NOT_QUESTION);
        }
        if (Boolean.TRUE.equals(question.getHidden())) {
            throw exception(QA_HIDDEN);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteQuestion(Long userId, Long id) {
        // 1.1 锁定并校验是本人的提问
        LmsCourseQaDO question = courseQaMapper.selectByIdForUpdate(id);
        if (question == null || ObjUtil.notEqual(question.getUserId(), userId)) {
            throw exception(QA_NOT_EXISTS);
        }
        if (ObjUtil.notEqual(question.getParentId(), LmsCourseQaDO.PARENT_ID_ROOT)) {
            throw exception(QA_NOT_QUESTION);
        }
        // 1.2 校验没有教学方回复
        List<LmsCourseQaDO> replies = courseQaMapper.selectListByParentIds(Collections.singleton(id));
        if (anyMatch(replies, reply -> Boolean.TRUE.equals(reply.getLecturerReply()))) {
            throw exception(QA_DELETE_REPLIED);
        }

        // 2. 删除提问与追问
        courseQaMapper.deleteById(id);
        if (CollUtil.isNotEmpty(replies)) {
            courseQaMapper.deleteByIds(convertSet(replies, LmsCourseQaDO::getId));
        }
    }

    @Override
    public PageResult<LmsCourseQaDO> getPortalQaPage(Long userId, LmsPortalQaPageReqVO pageReqVO) {
        LmsEnrollmentDO enrollment = learnService.validateEnrollmentAccess(userId, pageReqVO.getEnrollmentId());
        return courseQaMapper.selectPageByCourseId(pageReqVO, enrollment.getCourseId());
    }

    @Override
    public PageResult<LmsCourseQaDO> getTeachingQaPage(Long userId, LmsTeachingQaPageReqVO pageReqVO) {
        Set<Long> courseIds = teachingPermissionService.getCourseIds(userId, pageReqVO.getQueryAll(),
                LmsPermissionConstants.TEACHING_QA_QUERY_ALL);
        if (courseIds != null && courseIds.isEmpty()) {
            return PageResult.empty();
        }
        return courseQaMapper.selectPageByParentId(pageReqVO, LmsCourseQaDO.PARENT_ID_ROOT, courseIds);
    }

    @Override
    public List<LmsCourseQaRespVO> buildQaList(List<LmsCourseQaDO> questions) {
        if (CollUtil.isEmpty(questions)) {
            return Collections.emptyList();
        }
        // 1. 查询回复与发布人
        List<LmsCourseQaDO> replies = courseQaMapper.selectListByParentIds(convertSet(questions, LmsCourseQaDO::getId));
        Map<Long, List<LmsCourseQaDO>> replyMap = convertMultiMap(replies, LmsCourseQaDO::getParentId);
        Set<Long> userIds = convertSet(questions, LmsCourseQaDO::getUserId);
        userIds.addAll(convertSet(replies, LmsCourseQaDO::getUserId));
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(userIds);

        // 2. 拼接数据
        return convertList(questions, question -> buildQa(question, userMap)
                .setReplies(convertList(replyMap.get(question.getId()), reply -> buildQa(reply, userMap))));
    }

    private static LmsCourseQaRespVO buildQa(LmsCourseQaDO qa, Map<Long, AdminUserRespDTO> userMap) {
        return BeanUtils.toBean(qa, LmsCourseQaRespVO.class, respVO ->
                MapUtils.findAndThen(userMap, qa.getUserId(), user -> respVO.setNickname(user.getNickname())));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long replyQuestion(Long userId, LmsTeachingQaReplyReqVO replyReqVO) {
        // 1. 锁定提问，校验归属与状态
        LmsCourseQaDO question = lockQaForTeaching(userId, replyReqVO.getId());
        validateQuestionVisible(question);

        // 2.1 插入回复
        LmsCourseQaDO reply = new LmsCourseQaDO().setCourseId(question.getCourseId()).setLessonId(question.getLessonId())
                .setParentId(question.getId()).setUserId(userId).setContent(replyReqVO.getContent())
                .setPicUrls(replyReqVO.getPicUrls()).setLecturerReply(true).setReplied(true);
        courseQaMapper.insert(reply);
        // 2.2 更新提问为已答复；提问已锁定，回复数直接累加
        courseQaMapper.updateById(new LmsCourseQaDO().setId(question.getId()).setReplied(true)
                .setReplyCount(ObjUtil.defaultIfNull(question.getReplyCount(), 0) + 1));

        // 3. 提交后通知提问人
        if (ObjUtil.notEqual(question.getUserId(), userId)) {
            JdbcUtils.executeAfterCommit(() -> sendReplyMessage(question));
        }
        return reply.getId();
    }

    private LmsCourseQaDO lockQaForTeaching(Long userId, Long id) {
        LmsCourseQaDO qa = courseQaMapper.selectByIdForUpdate(id);
        if (qa == null) {
            throw exception(QA_NOT_EXISTS);
        }
        teachingPermissionService.validateCourseOwner(userId, qa.getCourseId(), LmsPermissionConstants.TEACHING_QA_QUERY_ALL);
        return qa;
    }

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
    @Transactional(rollbackFor = Exception.class)
    public void updateQuestionTop(Long userId, LmsTeachingQaTopReqVO topReqVO) {
        // 1. 锁定提问，校验归属与状态
        LmsCourseQaDO question = lockQaForTeaching(userId, topReqVO.getId());
        validateQuestionVisible(question);

        // 2. 更新置顶
        courseQaMapper.updateById(new LmsCourseQaDO().setId(question.getId()).setTop(topReqVO.getTop()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void hideQuestion(Long userId, LmsTeachingQaHideReqVO hideReqVO) {
        // 1. 锁定提问，校验归属
        LmsCourseQaDO question = lockQaForTeaching(userId, hideReqVO.getId());
        if (ObjUtil.notEqual(question.getParentId(), LmsCourseQaDO.PARENT_ID_ROOT)) {
            throw exception(QA_NOT_QUESTION);
        }

        // 2. 更新隐藏状态，同时取消置顶
        boolean hidden = Boolean.TRUE.equals(hideReqVO.getHidden());
        courseQaMapper.updateHiddenById(question.getId(), hidden, hidden ? userId : null, hidden ? LocalDateTime.now() : null);
    }

    @Override
    public Long getCourseQaCountByCourseId(Long courseId) {
        return courseQaMapper.selectCountByCourseId(courseId);
    }

}
