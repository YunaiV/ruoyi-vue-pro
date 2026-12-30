package cn.iocoder.yudao.module.lms.service.study;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.note.LmsPortalNoteCreateReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.note.LmsPortalNoteUpdateReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsLessonNoteDO;
import cn.iocoder.yudao.module.lms.dal.mysql.study.LmsLessonNoteMapper;
import cn.iocoder.yudao.module.lms.enums.study.LmsEnrollmentStatusEnum;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseLessonService;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;

/**
 * LMS 课时学习笔记 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class LmsLessonNoteServiceImpl implements LmsLessonNoteService {

    /**
     * 允许的高亮颜色
     */
    // TODO @AI：枚举里把。
    private static final Set<String> COLORS = Collections.unmodifiableSet(
            new HashSet<>(Arrays.asList("yellow", "green", "blue", "pink", "purple")));
    /**
     * 划词摘录未指定颜色时的默认高亮颜色
     */
    // TODO @AI：枚举里把。
    private static final String DEFAULT_COLOR = "yellow";

    @Resource
    private LmsLessonNoteMapper lessonNoteMapper;

    @Resource
    private LmsEnrollmentService enrollmentService;
    @Resource
    private LmsCourseLessonService courseLessonService;

    @Override
    public List<LmsLessonNoteDO> getLessonNoteList(Long userId, Long courseId, Long lessonId) {
        return lessonNoteMapper.selectListByUserIdAndCourseId(userId, courseId, lessonId);
    }

    @Override
    public Long createLessonNote(LmsPortalNoteCreateReqVO reqVO, Long userId) {
        // 1.1 校验选课与课时
        LmsCourseLessonDO lesson = validateEnrollmentAndLesson(reqVO.getEnrollmentId(), reqVO.getLessonId(), userId);
        // 1.2 校验笔记内容与划词摘录不能同时为空
        String content = StrUtil.trimToEmpty(reqVO.getContent());
        String quoteText = StrUtil.trimToEmpty(reqVO.getQuoteText());
        if (StrUtil.isAllBlank(content, quoteText)) {
            throw exception(LESSON_NOTE_CONTENT_EMPTY);
        }

        // 2. 插入笔记；划词摘录未指定颜色时，默认黄色高亮
        String color = normalizeColor(reqVO.getColor());
        if (StrUtil.isNotEmpty(quoteText) && StrUtil.isEmpty(color)) {
            color = DEFAULT_COLOR;
        }
        LmsLessonNoteDO note = new LmsLessonNoteDO().setUserId(userId).setCourseId(lesson.getCourseId())
                .setLessonId(lesson.getId()).setContent(content).setQuoteText(quoteText).setColor(color)
                .setVideoTime(Math.max(ObjUtil.defaultIfNull(reqVO.getVideoTime(), 0), 0));
        lessonNoteMapper.insert(note);
        return note.getId();
    }

    @Override
    public void updateLessonNote(LmsPortalNoteUpdateReqVO reqVO, Long userId) {
        // 1.1 校验笔记存在且归属本人
        LmsLessonNoteDO note = validateLessonNoteOwner(reqVO.getId(), userId);
        // 1.2 校验修改后的笔记内容与划词摘录不能同时为空
        String content = StrUtil.trimToEmpty(reqVO.getContent());
        if (StrUtil.isAllBlank(content, note.getQuoteText())) {
            throw exception(LESSON_NOTE_CONTENT_EMPTY);
        }

        // 2. 更新笔记内容；传入颜色时，同时更新高亮颜色
        LmsLessonNoteDO updateObj = new LmsLessonNoteDO().setId(note.getId()).setContent(content);
        if (reqVO.getColor() != null) {
            updateObj.setColor(normalizeColor(reqVO.getColor()));
        }
        lessonNoteMapper.updateById(updateObj);
    }

    @Override
    public void deleteLessonNote(Long id, Long userId) {
        // 1. 校验笔记存在且归属本人
        validateLessonNoteOwner(id, userId);

        // 2. 删除笔记
        lessonNoteMapper.deleteById(id);
    }

    @VisibleForTesting
    LmsCourseLessonDO validateEnrollmentAndLesson(Long enrollmentId, Long lessonId, Long userId) {
        // 1. 校验选课存在、归属本人且未退课；他人的选课与学员视角试学按不存在处理
        LmsEnrollmentDO enrollment = enrollmentService.getEnrollment(enrollmentId);
        if (enrollment == null || ObjUtil.notEqual(enrollment.getUserId(), userId)
                || enrollment.getPlanId() < LmsEnrollmentDO.PLAN_ID_NONE) {
            throw exception(ENROLLMENT_NOT_EXISTS);
        }
        if (LmsEnrollmentStatusEnum.WITHDRAWN.getStatus().equals(enrollment.getStatus())) {
            throw exception(ENROLLMENT_WITHDRAWN);
        }
        // 2. 校验课时属于该课程
        LmsCourseLessonDO lesson = courseLessonService.getLesson(lessonId);
        if (lesson == null || ObjUtil.notEqual(lesson.getCourseId(), enrollment.getCourseId())) {
            throw exception(LESSON_NOT_EXISTS);
        }
        return lesson;
    }

    @VisibleForTesting
    LmsLessonNoteDO validateLessonNoteOwner(Long id, Long userId) {
        LmsLessonNoteDO note = lessonNoteMapper.selectById(id);
        // 他人的笔记按不存在处理
        if (note == null || ObjUtil.notEqual(note.getUserId(), userId)) {
            throw exception(LESSON_NOTE_NOT_EXISTS);
        }
        return note;
    }

    /**
     * 规范化高亮颜色；不在允许范围内时置为空串，表示无高亮
     *
     * @param color 高亮颜色
     * @return 规范化后的高亮颜色
     */
    private static String normalizeColor(String color) {
        String value = StrUtil.trimToEmpty(color);
        return COLORS.contains(value) ? value : "";
    }

}
