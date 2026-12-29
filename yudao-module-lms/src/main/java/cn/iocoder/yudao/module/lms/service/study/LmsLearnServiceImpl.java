package cn.iocoder.yudao.module.lms.service.study;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.file.LmsFileRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.learn.LmsPortalHeartbeatReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.learn.LmsPortalHeartbeatRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.learn.LmsPortalLearnRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.learn.LmsPortalLessonRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.lesson.LmsLessonRecordVerifyReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseChapterDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanUserDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsLessonRecordDO;
import cn.iocoder.yudao.module.lms.dal.mysql.study.LmsLessonRecordMapper;
import cn.iocoder.yudao.module.lms.enums.course.LmsLessonTypeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanUserStatusEnum;
import cn.iocoder.yudao.module.lms.enums.study.LmsEnrollmentStatusEnum;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseChapterService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseLessonService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanUserService;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsLessonAccessRespBO;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.findFirst;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;

/**
 * LMS 课时学习 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class LmsLearnServiceImpl implements LmsLearnService {

    /**
     * 完课的学习进度百分比
     */
    private static final BigDecimal FINISH_PROGRESS = new BigDecimal("90");
    /**
     * 允许倍速时的最高倍速
     */
    private static final int HEARTBEAT_MAX_SPEED = 2;
    /**
     * 首次心跳的最大时间增量，单位：秒
     */
    private static final int HEARTBEAT_FIRST_DELTA_SECONDS = 30;
    /**
     * 单次心跳的最大时间增量，单位：秒
     */
    private static final int HEARTBEAT_MAX_DELTA_SECONDS = 60;
    /**
     * 不允许拖动时，播放位置的容差，单位：秒
     */
    private static final int HEARTBEAT_POSITION_TOLERANCE_SECONDS = 5;

    @Resource
    private LmsLessonRecordMapper lessonRecordMapper;

    @Resource
    private LmsEnrollmentService enrollmentService;
    @Resource
    private LmsCourseService courseService;
    @Resource
    private LmsCourseChapterService courseChapterService;
    @Resource
    private LmsCourseLessonService courseLessonService;
    @Resource
    private LmsPlanService planService;
    @Resource
    private LmsPlanUserService planUserService;

    @Override
    public LmsEnrollmentDO validateEnrollmentAccess(Long userId, Long enrollmentId) {
        // 1. 校验归属本人且未退课；他人的选课按不存在处理
        LmsEnrollmentDO enrollment = enrollmentService.getEnrollment(enrollmentId);
        if (enrollment == null || ObjUtil.notEqual(enrollment.getUserId(), userId)) {
            throw exception(ENROLLMENT_NOT_EXISTS);
        }
        if (LmsEnrollmentStatusEnum.WITHDRAWN.getStatus().equals(enrollment.getStatus())) {
            throw exception(ENROLLMENT_WITHDRAWN);
        }

        // 2. 计划内的选课，校验学员状态与课程顺序
        if (ObjUtil.notEqual(enrollment.getPlanId(), LmsEnrollmentDO.PLAN_ID_NONE)) {
            validatePlanAccess(enrollment);
        }
        return enrollment;
    }

    @VisibleForTesting
    void validatePlanAccess(LmsEnrollmentDO enrollment) {
        // 1. 校验学员状态
        LmsPlanDO plan = planService.getPlan(enrollment.getPlanId());
        LmsPlanUserDO planUser = planUserService.getPlanUser(enrollment.getPlanId(), enrollment.getUserId());
        if (plan == null || planUser == null
                || LmsPlanUserStatusEnum.QUIT.getStatus().equals(planUser.getStatus())) {
            throw exception(PLAN_USER_NOT_EXISTS);
        }

        // 2. 校验必修课程顺序：前面的必修课程都已完成，选修课程不受限制
        // TODO @AI：“!Boolean.TRUE.equals(plan.getEnforceCourseOrder())” 类似这种，应该都不用取反吧，都检查下；
        if (!Boolean.TRUE.equals(plan.getEnforceCourseOrder())) {
            return;
        }
        List<LmsPlanCourseDO> planCourses = planService.getPlanCourseList(Collections.singleton(plan.getId()));
        List<LmsPlanCourseDO> requiredCourses = filterList(planCourses, planCourse -> Boolean.TRUE.equals(planCourse.getRequired()));
        int index = CollUtil.indexOf(requiredCourses, planCourse -> planCourse.getCourseId().equals(enrollment.getCourseId()));
        if (index <= 0) {
            return;
        }
        List<LmsEnrollmentDO> planEnrollments = enrollmentService.getPlanEnrollmentList(enrollment.getUserId(),
                Collections.singleton(plan.getId()));
        Set<Long> finishedCourseIds = convertSet(planEnrollments, LmsEnrollmentDO::getCourseId,
                item -> LmsEnrollmentStatusEnum.FINISHED.getStatus().equals(item.getStatus()));
        if (!finishedCourseIds.containsAll(convertList(requiredCourses.subList(0, index), LmsPlanCourseDO::getCourseId))) {
            throw exception(LESSON_RECORD_COURSE_LOCKED);
        }
    }

    @Override
    public LmsLessonAccessRespBO validateLessonAccess(Long userId, Long enrollmentId, Long lessonId) {
        // 1. 校验选课
        LmsEnrollmentDO enrollment = validateEnrollmentAccess(userId, enrollmentId);
        LmsCourseDO course = courseService.validateCourseExists(enrollment.getCourseId());

        // 2. 校验课时属于该课程，且已解锁
        List<LmsCourseLessonDO> lessons = courseLessonService.getLessonList(course.getId());
        LmsCourseLessonDO lesson = findFirst(lessons, item -> item.getId().equals(lessonId));
        if (lesson == null) {
            throw exception(LESSON_NOT_EXISTS);
        }
        List<LmsLessonRecordDO> records = lessonRecordMapper.selectListByEnrollmentId(enrollmentId);
        Map<Long, LmsLessonRecordDO> recordMap = convertMap(records, LmsLessonRecordDO::getLessonId);
        if (getLockedLessonIds(course, enrollment, lessons, recordMap).contains(lessonId)) {
            throw exception(LESSON_RECORD_LOCKED);
        }
        return new LmsLessonAccessRespBO(enrollment, course, lesson, recordMap.get(lessonId));
    }

    /**
     * 计算未解锁的课时：按顺序学习的课程，前面有未完成的课时则后面未完成的课时都锁定
     */
    private static Set<Long> getLockedLessonIds(LmsCourseDO course, LmsEnrollmentDO enrollment, List<LmsCourseLessonDO> lessons,
                                                Map<Long, LmsLessonRecordDO> recordMap) {
        Set<Long> lockedIds = new HashSet<>();
        if (!Boolean.TRUE.equals(course.getSequential())
                || LmsEnrollmentStatusEnum.FINISHED.getStatus().equals(enrollment.getStatus())) {
            return lockedIds;
        }
        boolean locked = false;
        for (LmsCourseLessonDO lesson : lessons) {
            if (isFinished(recordMap.get(lesson.getId()))) {
                continue;
            }
            if (locked) {
                lockedIds.add(lesson.getId());
            }
            locked = true;
        }
        return lockedIds;
    }

    private static boolean isFinished(LmsLessonRecordDO record) {
        return record != null && Boolean.TRUE.equals(record.getFinished());
    }

    @Override
    public LmsPortalLearnRespVO getLearn(Long userId, Long enrollmentId) {
        // 1. 校验选课
        LmsEnrollmentDO enrollment = validateEnrollmentAccess(userId, enrollmentId);
        LmsCourseDO course = courseService.validateCourseExists(enrollment.getCourseId());

        // 2. 查询大纲与学习记录
        List<LmsCourseChapterDO> chapters = courseChapterService.getChapterList(course.getId());
        List<LmsCourseLessonDO> lessons = courseLessonService.getLessonList(course.getId());
        List<LmsLessonRecordDO> records = lessonRecordMapper.selectListByEnrollmentId(enrollmentId);
        Map<Long, LmsLessonRecordDO> recordMap = convertMap(records, LmsLessonRecordDO::getLessonId);
        Set<Long> lockedIds = getLockedLessonIds(course, enrollment, lessons, recordMap);
        Map<Long, List<LmsCourseLessonDO>> lessonMap = convertMultiMap(lessons, LmsCourseLessonDO::getChapterId);

        // 3. 拼装返回
        return BeanUtils.toBean(course, LmsPortalLearnRespVO.class)
                .setEnrollmentId(enrollment.getId()).setPlanId(enrollment.getPlanId())
                .setCourseId(course.getId()).setCourseName(course.getName())
                .setStatus(enrollment.getStatus()).setProgress(enrollment.getProgress())
                .setLastLessonId(enrollment.getLastLessonId())
                .setAttachments(BeanUtils.toBean(course.getAttachments(), LmsFileRespVO.class))
                .setChapters(convertList(chapters, chapter -> new LmsPortalLearnRespVO.Chapter()
                        .setId(chapter.getId()).setName(chapter.getName())
                        .setLessons(convertList(lessonMap.get(chapter.getId()), lesson -> {
                            LmsLessonRecordDO record = recordMap.get(lesson.getId());
                            return BeanUtils.toBean(lesson, LmsPortalLearnRespVO.Lesson.class)
                                    .setProgress(record == null ? BigDecimal.ZERO : record.getProgress())
                                    .setFinished(isFinished(record))
                                    .setLocked(lockedIds.contains(lesson.getId()));
                        }))));
    }

    @Override
    public LmsPortalLessonRespVO getLesson(Long userId, Long enrollmentId, Long lessonId) {
        // 1. 校验课时
        LmsLessonAccessRespBO access = validateLessonAccess(userId, enrollmentId, lessonId);
        LmsCourseLessonDO lesson = access.getLesson();
        LmsLessonRecordDO record = access.getRecord();

        // 2. 拼装返回
        return BeanUtils.toBean(lesson, LmsPortalLessonRespVO.class)
                .setMaxWatchedPosition(record == null ? 0 : record.getMaxWatchedPosition())
                .setLastPosition(record == null ? 0 : record.getLastPosition())
                .setProgress(record == null ? BigDecimal.ZERO : record.getProgress())
                .setFinished(isFinished(record));
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public LmsPortalHeartbeatRespVO heartbeat(Long userId, LmsPortalHeartbeatReqVO heartbeatReqVO) {
        // 1.1 校验课时可访问，且为音视频
        LmsLessonAccessRespBO access = validateLessonAccess(userId, heartbeatReqVO.getEnrollmentId(), heartbeatReqVO.getLessonId());
        LmsCourseLessonDO lesson = access.getLesson();
        if (!LmsLessonTypeEnum.isMedia(lesson.getType())) {
            throw exception(LESSON_RECORD_TYPE_NOT_MEDIA);
        }
        // 1.2 锁定选课与课时记录
        LmsEnrollmentDO enrollment = enrollmentService.validateEnrollmentForUpdate(access.getEnrollment().getId());
        LmsLessonRecordDO record = getOrCreateLessonRecordForUpdate(enrollment, lesson);

        // 2. 更新课时记录，按本次允许推进的最大秒数截断
        LocalDateTime now = LocalDateTime.now();
        int maxStep = getMaxStep(record.getLastHeartbeatTime(), now, heartbeatReqVO.getWatchedSeconds(),
                !Boolean.FALSE.equals(access.getCourse().getAllowSpeed()));
        LmsLessonRecordDO updateObj = buildHeartbeatRecord(record, lesson.getDuration(), heartbeatReqVO, maxStep,
                !Boolean.FALSE.equals(access.getCourse().getAllowDrag())).setLastHeartbeatTime(now);
        boolean firstFinished = !isFinished(record) && updateObj.getProgress().compareTo(FINISH_PROGRESS) >= 0;
        if (firstFinished) {
            updateObj.setFinished(true).setFinishTime(now);
        }
        lessonRecordMapper.updateById(updateObj);

        // 3. 课时首次完成时，重算选课进度并联动结算；否则只更新最近学习时间
        enrollment = firstFinished ? enrollmentService.refreshEnrollmentProgress(enrollment.getId(), lesson.getId())
                : enrollmentService.updateEnrollmentLastStudy(enrollment, lesson.getId());
        return new LmsPortalHeartbeatRespVO().setMaxWatchedPosition(updateObj.getMaxWatchedPosition())
                .setProgress(updateObj.getProgress()).setFinished(firstFinished || isFinished(record))
                .setEnrollmentProgress(enrollment.getProgress()).setEnrollmentStatus(enrollment.getStatus());
    }

    /**
     * 计算本次心跳允许推进的最大秒数
     *
     * @param lastHeartbeatTime 该课时的最近心跳时间；首次心跳为空
     * @param now               当前时间
     * @param watchedSeconds    本次上报的观看秒数
     * @param allowSpeed        是否允许倍速
     * @return 允许推进的最大秒数
     */
    private static int getMaxStep(LocalDateTime lastHeartbeatTime, LocalDateTime now, Integer watchedSeconds, boolean allowSpeed) {
        long wallDelta = lastHeartbeatTime == null ? Math.min(watchedSeconds, HEARTBEAT_FIRST_DELTA_SECONDS)
                : Math.min(Math.round(Duration.between(lastHeartbeatTime, now).toMillis() / 1000D), HEARTBEAT_MAX_DELTA_SECONDS);
        return (int) wallDelta * (allowSpeed ? HEARTBEAT_MAX_SPEED : 1);
    }

    /**
     * 构建心跳后的课时记录，按允许推进的最大秒数截断；已完成的进度不回退
     *
     * @param record         当前课时记录
     * @param duration       课时时长，单位：秒
     * @param heartbeatReqVO 心跳信息
     * @param maxStep        允许推进的最大秒数
     * @param allowDrag      是否允许拖动
     * @return 更新对象
     */
    private static LmsLessonRecordDO buildHeartbeatRecord(LmsLessonRecordDO record, Integer duration,
                                                          LmsPortalHeartbeatReqVO heartbeatReqVO, int maxStep, boolean allowDrag) {
        // 1.1 累加有效学习时长
        int effectiveDuration = Math.min(duration, record.getEffectiveDuration()
                + Math.min(Math.max(heartbeatReqVO.getWatchedSeconds(), 0), maxStep));
        // 1.2 计算最远观看位置；不允许拖动时，超出允许推进范围的位置会被截断，容差不超过允许推进的秒数，避免高频上报累加容差
        int position = Math.min(duration, heartbeatReqVO.getPosition());
        if (!allowDrag) {
            position = Math.min(position, record.getMaxWatchedPosition() + maxStep
                    + Math.min(maxStep, HEARTBEAT_POSITION_TOLERANCE_SECONDS));
        }
        int maxWatchedPosition = Math.max(record.getMaxWatchedPosition(), position);

        // 2. 计算学习进度；允许拖动时，需同时满足有效学习时长，避免直接拖到片尾完课
        int learnedSeconds = Math.min(duration, allowDrag ? Math.min(effectiveDuration, maxWatchedPosition) : maxWatchedPosition);
        BigDecimal progress = BigDecimal.valueOf(learnedSeconds * 100L)
                .divide(BigDecimal.valueOf(Math.max(duration, 1)), 2, RoundingMode.DOWN);
        if (Boolean.TRUE.equals(record.getFinished())) {
            progress = progress.max(record.getProgress());
        }
        return new LmsLessonRecordDO().setId(record.getId()).setDuration(duration).setEffectiveDuration(effectiveDuration)
                .setMaxWatchedPosition(maxWatchedPosition).setLastPosition(position).setProgress(progress);
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void completeLesson(Long userId, Long enrollmentId, Long lessonId) {
        // 1. 校验课时可访问，且为 PDF、图文或外链
        LmsLessonAccessRespBO access = validateLessonAccess(userId, enrollmentId, lessonId);
        Integer type = access.getLesson().getType();
        if (LmsLessonTypeEnum.isMedia(type) || LmsLessonTypeEnum.HOMEWORK.getType().equals(type)) {
            throw exception(LESSON_RECORD_TYPE_CANNOT_COMPLETE);
        }

        // 2. 锁定选课后，更新课时记录；重复点击已完成的课时，直接幂等返回
        LmsEnrollmentDO enrollment = enrollmentService.validateEnrollmentForUpdate(enrollmentId);
        LmsLessonRecordDO record = getOrCreateLessonRecordForUpdate(enrollment, access.getLesson());
        if (isFinished(record)) {
            return;
        }
        finishLessonRecord(record);

        // 3. 刷新选课进度
        enrollmentService.refreshEnrollmentProgress(enrollmentId, lessonId);
    }

    @Override
    public void finishLessonRecord(LmsLessonRecordDO record) {
        lessonRecordMapper.updateById(new LmsLessonRecordDO().setId(record.getId()).setFinished(true)
                .setFinishTime(LocalDateTime.now()).setProgress(new BigDecimal("100")));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public LmsLessonRecordDO getOrCreateLessonRecordForUpdate(LmsEnrollmentDO enrollment, LmsCourseLessonDO lesson) {
        LmsLessonRecordDO record = lessonRecordMapper.selectByEnrollmentIdAndLessonId(enrollment.getId(), lesson.getId());
        if (record != null) {
            return lessonRecordMapper.selectByIdForUpdate(record.getId());
        }
        record = new LmsLessonRecordDO().setEnrollmentId(enrollment.getId()).setUserId(enrollment.getUserId())
                .setCourseId(enrollment.getCourseId()).setLessonId(lesson.getId()).setDuration(lesson.getDuration())
                .setMaxWatchedPosition(0).setEffectiveDuration(0).setProgress(BigDecimal.ZERO).setLastPosition(0).setFinished(false);
        lessonRecordMapper.insert(record);
        return record;
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void verifyLessonRecord(Long operatorId, LmsLessonRecordVerifyReqVO verifyReqVO) {
        // 1.1 校验选课存在且未退课
        LmsEnrollmentDO enrollment = enrollmentService.validateEnrollmentForUpdate(verifyReqVO.getEnrollmentId());
        // 1.2 校验课时属于该课程
        LmsCourseLessonDO lesson = courseLessonService.getLesson(verifyReqVO.getLessonId());
        if (lesson == null || ObjUtil.notEqual(lesson.getCourseId(), enrollment.getCourseId())) {
            throw exception(LESSON_NOT_EXISTS);
        }
        // 1.3 校验课时未完成
        LmsLessonRecordDO record = getOrCreateLessonRecordForUpdate(enrollment, lesson);
        if (isFinished(record)) {
            throw exception(LESSON_RECORD_ALREADY_FINISHED);
        }

        // 2. 核销课时；保留真实的学习进度与有效时长
        LocalDateTime now = LocalDateTime.now();
        lessonRecordMapper.updateById(new LmsLessonRecordDO().setId(record.getId()).setFinished(true).setFinishTime(now)
                .setVerifyUserId(operatorId).setVerifyTime(now).setVerifyReason(verifyReqVO.getReason()));

        // 3. 刷新选课进度
        enrollmentService.refreshEnrollmentProgress(enrollment.getId(), null);
    }

    @Override
    public List<LmsLessonRecordDO> getLessonRecordList(Long enrollmentId) {
        return lessonRecordMapper.selectListByEnrollmentId(enrollmentId);
    }

    @Override
    public LmsLessonRecordDO getLessonRecord(Long id) {
        return lessonRecordMapper.selectById(id);
    }

    @Override
    public LmsLessonRecordDO getLessonRecordForUpdate(Long id) {
        return lessonRecordMapper.selectByIdForUpdate(id);
    }

    @Override
    public Long getLessonRecordCountByLessonId(Long lessonId) {
        return lessonRecordMapper.selectCountByLessonId(lessonId);
    }

    @Override
    public Long getEffectiveDurationSum(LocalDateTime beginTime) {
        return lessonRecordMapper.selectSumEffectiveDuration(beginTime);
    }

}
