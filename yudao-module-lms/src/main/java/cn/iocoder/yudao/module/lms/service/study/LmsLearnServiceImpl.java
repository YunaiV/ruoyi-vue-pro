package cn.iocoder.yudao.module.lms.service.study;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.number.NumberUtils;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.learn.LmsPortalHeartbeatReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.lesson.LmsLessonRecordPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.lesson.LmsLessonRecordResetReqVO;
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
import cn.iocoder.yudao.module.lms.service.study.bo.LmsLearnRespBO;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsLessonAccessRespBO;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsLessonRecordStatRespBO;
import cn.iocoder.yudao.module.lms.service.teaching.LmsHomeworkService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.google.common.annotations.VisibleForTesting;
import com.google.common.collect.Lists;
import com.mzt.logapi.context.LogRecordContext;
import com.mzt.logapi.starter.annotation.LogRecord;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.findFirst;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.lms.enums.LmsLogRecordConstants.*;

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
    /**
     * 按课时统计学习记录时，每批查询的选课数量
     */
    private static final int STAT_BATCH_SIZE = 500;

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
    @Resource
    @Lazy // 延迟，避免循环依赖报错
    private LmsHomeworkService homeworkService;

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private DeptApi deptApi;

    @Override
    public LmsEnrollmentDO validateEnrollmentAccess(Long enrollmentId, Long userId) {
        // 1. 校验归属本人且未退课；他人的选课按不存在处理
        LmsEnrollmentDO enrollment = enrollmentService.getEnrollment(enrollmentId);
        if (enrollment == null || ObjUtil.notEqual(enrollment.getUserId(), userId)) {
            throw exception(ENROLLMENT_NOT_EXISTS);
        }
        if (LmsEnrollmentStatusEnum.WITHDRAWN.getStatus().equals(enrollment.getStatus())) {
            throw exception(ENROLLMENT_WITHDRAWN);
        }

        // 2. 计划内的选课，校验学员状态与课程顺序；自主选课与学员视角试学不校验
        if (enrollment.getPlanId() > 0) {
            validatePlanAccess(enrollment);
        }
        return enrollment;
    }

    @VisibleForTesting
    void validatePlanAccess(LmsEnrollmentDO enrollment) {
        // 1. 校验学员状态
        LmsPlanDO plan = planService.getPlan(enrollment.getPlanId());
        LmsPlanUserDO planUser = planUserService.getPlanUserByPlanIdAndUserId(enrollment.getPlanId(), enrollment.getUserId());
        if (plan == null || planUser == null
                || LmsPlanUserStatusEnum.QUIT.getStatus().equals(planUser.getStatus())) {
            throw exception(PLAN_USER_NOT_EXISTS);
        }

        // 2. 校验必修课程顺序：前面的必修课程都已完成，选修课程不受限制
        if (Boolean.FALSE.equals(plan.getEnforceCourseOrder())) {
            return;
        }
        List<LmsPlanCourseDO> planCourses = planService.getPlanCourseListByPlanIds(Collections.singleton(plan.getId()));
        List<LmsPlanCourseDO> requiredCourses = filterList(planCourses, planCourse -> Boolean.TRUE.equals(planCourse.getRequired()));
        int index = CollUtil.indexOf(requiredCourses, planCourse -> planCourse.getCourseId().equals(enrollment.getCourseId()));
        if (index <= 0) {
            return;
        }
        List<LmsEnrollmentDO> planEnrollments = enrollmentService.getEnrollmentListByUserIdAndPlanIds(enrollment.getUserId(),
                Collections.singleton(plan.getId()));
        Set<Long> finishedCourseIds = convertSet(planEnrollments, LmsEnrollmentDO::getCourseId,
                item -> LmsEnrollmentStatusEnum.FINISHED.getStatus().equals(item.getStatus()));
        List<Long> previousCourseIds = convertList(requiredCourses.subList(0, index), LmsPlanCourseDO::getCourseId);
        if (!finishedCourseIds.containsAll(previousCourseIds)) {
            throw exception(LESSON_RECORD_COURSE_LOCKED);
        }
    }

    @Override
    public LmsLessonAccessRespBO validateLessonAccess(Long enrollmentId, Long lessonId, Long userId) {
        // 1. 校验选课
        LmsEnrollmentDO enrollment = validateEnrollmentAccess(enrollmentId, userId);
        LmsCourseDO course = courseService.validateCourseExists(enrollment.getCourseId());

        // 2. 校验课时属于该课程且已发布，且已解锁
        List<LmsCourseLessonDO> lessons = courseLessonService.getPublishedLessonListByCourseId(course.getId());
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
     *
     * @param course     课程
     * @param enrollment 选课
     * @param lessons    课时列表，按大纲顺序排列
     * @param recordMap  课时学习记录 Map，KEY 为课时编号
     * @return 未解锁的课时编号
     */
    private static Set<Long> getLockedLessonIds(LmsCourseDO course, LmsEnrollmentDO enrollment, List<LmsCourseLessonDO> lessons,
                                                Map<Long, LmsLessonRecordDO> recordMap) {
        Set<Long> lockedIds = new HashSet<>();
        if (Boolean.FALSE.equals(course.getSequential())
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

    /**
     * 判断课时是否已完成
     *
     * @param record 课时学习记录，未学习时为空
     * @return 是否已完成
     */
    private static boolean isFinished(LmsLessonRecordDO record) {
        return record != null && Boolean.TRUE.equals(record.getFinished());
    }

    @Override
    public LmsLearnRespBO getLearn(Long enrollmentId, Long userId) {
        // 1. 校验选课
        LmsEnrollmentDO enrollment = validateEnrollmentAccess(enrollmentId, userId);
        LmsCourseDO course = courseService.validateCourseExists(enrollment.getCourseId());

        // 2. 查询大纲与学习记录；只返回已发布课时
        List<LmsCourseChapterDO> chapters = courseChapterService.getChapterListByCourseId(course.getId());
        List<LmsCourseLessonDO> lessons = courseLessonService.getPublishedLessonListByCourseId(course.getId());
        List<LmsLessonRecordDO> records = lessonRecordMapper.selectListByEnrollmentId(enrollmentId);
        Map<Long, LmsLessonRecordDO> recordMap = convertMap(records, LmsLessonRecordDO::getLessonId);

        // 3. 计算未解锁的课时
        Set<Long> lockedLessonIds = getLockedLessonIds(course, enrollment, lessons, recordMap);
        return new LmsLearnRespBO(enrollment, course, chapters, lessons, records, lockedLessonIds);
    }

    @Override
    @LogRecord(type = LMS_COURSE_ATTACHMENT_TYPE, subType = LMS_COURSE_ATTACHMENT_DOWNLOAD_SUB_TYPE,
            bizNo = "{{#courseId}}", success = LMS_COURSE_ATTACHMENT_DOWNLOAD_SUCCESS,
            condition = "{{#recordLog}}")
    public void recordAttachmentDownload(Long enrollmentId, String url, Long userId) {
        // 1.1 校验选课
        LmsEnrollmentDO enrollment = validateEnrollmentAccess(enrollmentId, userId);
        LmsCourseDO course = courseService.validateCourseExists(enrollment.getCourseId());
        // 1.2 校验附件属于该课程，避免伪造地址刷日志
        LmsCourseDO.Attachment attachment = findFirst(course.getAttachments(), item -> ObjUtil.equal(item.getUrl(), url));
        if (attachment == null) {
            throw exception(COURSE_ATTACHMENT_NOT_EXISTS);
        }

        // 2. 记录操作日志上下文；学员视角试学不记录，避免污染真实下载日志
        String fileName = StrUtil.isNotBlank(attachment.getName()) ? attachment.getName()
                : StrUtil.blankToDefault(StrUtil.subAfter(url, '/', true), url);
        LogRecordContext.putVariable("courseId", course.getId());
        LogRecordContext.putVariable("courseName", course.getName());
        LogRecordContext.putVariable("fileName", fileName);
        LogRecordContext.putVariable("recordLog", !LmsEnrollmentDO.PLAN_ID_PREVIEW.equals(enrollment.getPlanId()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public LmsLessonAccessRespBO heartbeat(LmsPortalHeartbeatReqVO heartbeatReqVO, Long userId) {
        // 1.1 校验课时可访问，且不是作业
        LmsLessonAccessRespBO access = validateLessonAccess(heartbeatReqVO.getEnrollmentId(), heartbeatReqVO.getLessonId(), userId);
        LmsCourseDO course = access.getCourse();
        LmsCourseLessonDO lesson = access.getLesson();
        if (LmsLessonTypeEnum.HOMEWORK.getType().equals(lesson.getType())) {
            throw exception(LESSON_RECORD_TYPE_NOT_MEDIA);
        }
        // 1.2 获得课时记录
        LmsEnrollmentDO enrollment = access.getEnrollment();
        LmsLessonRecordDO record = getOrCreateLessonRecord(enrollment, lesson);
        // 1.3 PDF、图文、外链课时：只累计停留时长并记录 PDF 页码，不自动完课，由学员申请完课
        if (!LmsLessonTypeEnum.isMedia(lesson.getType())) {
            LmsLessonRecordDO updateObj = buildDwellHeartbeatRecord(record, lesson, heartbeatReqVO, LocalDateTime.now());
            lessonRecordMapper.updateById(updateObj);
            enrollment = enrollmentService.updateEnrollmentLastStudy(enrollment, lesson.getId());
            // 补齐未更新的字段，用于返回
            updateObj.setMaxWatchedPosition(ObjUtil.defaultIfNull(updateObj.getMaxWatchedPosition(), record.getMaxWatchedPosition()))
                    .setProgress(ObjUtil.defaultIfNull(updateObj.getProgress(), record.getProgress()))
                    .setFinished(isFinished(record));
            return new LmsLessonAccessRespBO(enrollment, course, lesson, updateObj);
        }

        // 2. 更新课时记录，按本次允许推进的最大秒数截断
        LocalDateTime now = LocalDateTime.now();
        int maxStep = getMaxStep(record.getLastHeartbeatTime(), now, heartbeatReqVO.getWatchedSeconds(),
                Boolean.TRUE.equals(course.getAllowSpeed()));
        LmsLessonRecordDO updateObj = buildHeartbeatRecord(record, lesson.getDuration(), heartbeatReqVO, maxStep,
                Boolean.TRUE.equals(course.getAllowDrag()));
        updateObj.setLastHeartbeatTime(now);
        boolean oldFinished = isFinished(record);
        boolean firstFinished = !oldFinished && updateObj.getProgress().compareTo(FINISH_PROGRESS) >= 0;
        if (firstFinished) {
            updateObj.setFinished(true).setFinishTime(now);
        }
        lessonRecordMapper.updateById(updateObj);

        // 3. 课时首次完成时，重算选课进度并联动结算；否则只更新最近学习时间
        if (firstFinished) {
            enrollment = enrollmentService.refreshEnrollmentProgress(enrollment.getId(), lesson.getId());
        } else {
            enrollment = enrollmentService.updateEnrollmentLastStudy(enrollment, lesson.getId());
        }

        // 4. 返回更新后的选课与课时记录
        updateObj.setFinished(oldFinished || firstFinished);
        return new LmsLessonAccessRespBO(enrollment, course, lesson, updateObj);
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
        // 情况一：首次心跳，按上报的观看秒数计算
        if (lastHeartbeatTime == null) {
            int firstDelta = Math.min(Math.max(watchedSeconds, 0), HEARTBEAT_FIRST_DELTA_SECONDS);
            return firstDelta * (allowSpeed ? HEARTBEAT_MAX_SPEED : 1);
        }

        // 情况二：按距离上次心跳的秒数计算；向下取整，避免高频上报时每次多计半秒；时钟回拨时按 0 处理，避免有效时长倒退
        long wallDelta = Math.max(0L, Duration.between(lastHeartbeatTime, now).toMillis() / 1000L);
        return (int) Math.min(wallDelta, HEARTBEAT_MAX_DELTA_SECONDS) * (allowSpeed ? HEARTBEAT_MAX_SPEED : 1);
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

        // 2. 计算学习进度：取有效学习时长与最远观看位置的较小值，避免拖到片尾或累加容差加速完课
        int learnedSeconds = Math.min(duration, Math.min(effectiveDuration, maxWatchedPosition));
        BigDecimal progress = BigDecimal.valueOf(learnedSeconds * 100L)
                .divide(BigDecimal.valueOf(Math.max(duration, 1)), 2, RoundingMode.DOWN);
        if (Boolean.TRUE.equals(record.getFinished())) {
            progress = progress.max(record.getProgress());
        }
        return new LmsLessonRecordDO().setId(record.getId()).setDuration(duration).setEffectiveDuration(effectiveDuration)
                .setMaxWatchedPosition(maxWatchedPosition).setLastPosition(position).setProgress(progress);
    }

    /**
     * 构建 PDF、图文、外链课时心跳后的课时记录：按服务端墙钟累计停留时长，PDF 记录阅读页码
     *
     * @param record         当前课时记录
     * @param lesson         课时，时长为最低停留时长，0 表示不限制
     * @param heartbeatReqVO 心跳信息，PDF 的播放位置为页码
     * @param now            当前时间
     * @return 更新对象，只包含变化的字段
     */
    private static LmsLessonRecordDO buildDwellHeartbeatRecord(LmsLessonRecordDO record, LmsCourseLessonDO lesson,
                                                               LmsPortalHeartbeatReqVO heartbeatReqVO, LocalDateTime now) {
        // 1.1 计算本次允许累计的最大秒数：首次心跳只启动计时，避免首次上报任意秒数绕过停留要求；固定 1 倍速；时钟回拨时按 0 处理
        int maxStep = 0;
        if (record.getLastHeartbeatTime() != null) {
            long wallDelta = Math.max(0L, Duration.between(record.getLastHeartbeatTime(), now).toMillis() / 1000L);
            maxStep = (int) Math.min(wallDelta, HEARTBEAT_MAX_DELTA_SECONDS);
        }
        // 1.2 累加有效停留时长
        int step = Math.min(Math.max(heartbeatReqVO.getWatchedSeconds(), 0), maxStep);
        int effectiveDuration = ObjUtil.defaultIfNull(record.getEffectiveDuration(), 0) + step;
        LmsLessonRecordDO updateObj = new LmsLessonRecordDO().setId(record.getId()).setEffectiveDuration(effectiveDuration);
        // 1.3 首次心跳启动计时，或本次累计了停留时长时，才推进计时起点；
        // 翻页等 0 秒心跳保留原起点，避免起点被重置后，多次向下取整丢失秒数
        if (record.getLastHeartbeatTime() == null || step > 0) {
            updateObj.setLastHeartbeatTime(now);
        }

        // 2. 计算学习进度：未完课时最高 99%，需要学员申请完课；已完课或未设置最低停留时长时，进度不变
        int duration = ObjUtil.defaultIfNull(lesson.getDuration(), 0);
        if (!isFinished(record) && duration > 0) {
            updateObj.setProgress(BigDecimal.valueOf(Math.min(99L, effectiveDuration * 100L / duration)));
        }

        // 3. PDF 记录阅读页码；页码为 0 时保留原有页码，避免只上报停留时长的心跳覆盖已有页码
        Integer position = heartbeatReqVO.getPosition();
        if (LmsLessonTypeEnum.PDF.getType().equals(lesson.getType()) && position > 0) {
            updateObj.setLastPosition(position)
                    .setMaxWatchedPosition(Math.max(ObjUtil.defaultIfNull(record.getMaxWatchedPosition(), 0), position));
        }
        return updateObj;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void completeLesson(Long enrollmentId, Long lessonId, Long userId) {
        // 1. 校验课时可访问，且为 PDF、图文或外链
        LmsLessonAccessRespBO access = validateLessonAccess(enrollmentId, lessonId, userId);
        LmsCourseLessonDO lesson = access.getLesson();
        Integer type = lesson.getType();
        if (LmsLessonTypeEnum.isMedia(type) || LmsLessonTypeEnum.HOMEWORK.getType().equals(type)) {
            throw exception(LESSON_RECORD_TYPE_CANNOT_COMPLETE);
        }

        // 2.1 获得课时记录；重复点击已完成的课时，直接幂等返回
        LmsLessonRecordDO record = getOrCreateLessonRecord(access.getEnrollment(), lesson);
        if (isFinished(record)) {
            return;
        }
        // 2.2 设置了最低停留时长时，校验累计停留已达标
        if (lesson.getDuration() != null && lesson.getDuration() > 0) {
            int effective = ObjUtil.defaultIfNull(record.getEffectiveDuration(), 0);
            if (effective < lesson.getDuration()) {
                throw exception(LESSON_RECORD_DWELL_NOT_ENOUGH, lesson.getDuration() - effective);
            }
        }
        // 2.3 完成课时记录
        finishLessonRecord(record);

        // 3. 刷新选课进度
        enrollmentService.refreshEnrollmentProgress(enrollmentId, lessonId);
    }

    @Override
    public void finishLessonRecord(LmsLessonRecordDO record) {
        LmsLessonRecordDO updateObj = new LmsLessonRecordDO().setId(record.getId()).setFinished(true)
                .setFinishTime(LocalDateTime.now()).setProgress(NumberUtils.ONE_HUNDRED);
        lessonRecordMapper.updateById(updateObj);
    }

    @Override
    public LmsLessonRecordDO getOrCreateLessonRecord(LmsEnrollmentDO enrollment, LmsCourseLessonDO lesson) {
        // 1. 已有学习记录时，直接返回
        LmsLessonRecordDO record = lessonRecordMapper.selectByEnrollmentIdAndLessonId(enrollment.getId(), lesson.getId());
        if (record != null) {
            return record;
        }

        // 2. 插入学习记录
        record = new LmsLessonRecordDO().setEnrollmentId(enrollment.getId()).setUserId(enrollment.getUserId())
                .setCourseId(enrollment.getCourseId()).setLessonId(lesson.getId()).setDuration(lesson.getDuration())
                .setMaxWatchedPosition(0).setEffectiveDuration(0).setProgress(BigDecimal.ZERO).setLastPosition(0).setFinished(false)
                .setPlanId(enrollment.getPlanId());
        lessonRecordMapper.insert(record);
        return record;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void verifyLessonRecord(LmsLessonRecordVerifyReqVO verifyReqVO, Long userId) {
        // 1.1 校验选课存在且未退课
        LmsEnrollmentDO enrollment = enrollmentService.validateEnrollmentExists(verifyReqVO.getEnrollmentId());
        if (LmsEnrollmentStatusEnum.WITHDRAWN.getStatus().equals(enrollment.getStatus())) {
            throw exception(ENROLLMENT_WITHDRAWN);
        }
        // 1.2 校验课时属于该课程
        LmsCourseLessonDO lesson = courseLessonService.getLesson(verifyReqVO.getLessonId());
        if (lesson == null || ObjUtil.notEqual(lesson.getCourseId(), enrollment.getCourseId())) {
            throw exception(LESSON_NOT_EXISTS);
        }
        // 1.3 校验课时未完成
        LmsLessonRecordDO record = getOrCreateLessonRecord(enrollment, lesson);
        if (isFinished(record)) {
            throw exception(LESSON_RECORD_ALREADY_FINISHED);
        }

        // 2. 核销课时；保留真实的学习进度与有效时长
        LocalDateTime now = LocalDateTime.now();
        LmsLessonRecordDO updateObj = new LmsLessonRecordDO().setId(record.getId()).setFinished(true).setFinishTime(now)
                .setVerifyUserId(userId).setVerifyTime(now).setVerifyReason(verifyReqVO.getReason());
        lessonRecordMapper.updateById(updateObj);

        // 3. 刷新选课进度
        enrollmentService.refreshEnrollmentProgress(enrollment.getId(), null);
    }

    @Override
    public void deletePreviewLessonRecordsByEnrollmentId(Long enrollmentId) {
        deleteLessonRecordsByEnrollmentId(enrollmentId, LmsEnrollmentDO.PLAN_ID_PREVIEW);
    }

    @Override
    public void deleteLessonRecordsByEnrollmentId(Long enrollmentId, Long planId) {
        // 1. 查询选课下的课时记录
        List<LmsLessonRecordDO> records = lessonRecordMapper.selectListByEnrollmentId(enrollmentId);
        if (CollUtil.isEmpty(records)) {
            return;
        }

        // 2. 先删除关联的作业记录，再删除课时记录；均按计划归属过滤，避免误删其他归属的记录
        homeworkService.deleteHomeworkListByLessonRecordIds(convertSet(records, LmsLessonRecordDO::getId), planId);
        lessonRecordMapper.deleteListByEnrollmentIdAndPlanId(enrollmentId, planId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resetLessonRecord(LmsLessonRecordResetReqVO reqVO) {
        // 1.1 校验选课存在，学员视角试学按不存在处理
        LmsEnrollmentDO enrollment = enrollmentService.validateEnrollmentExists(reqVO.getEnrollmentId());
        if (LmsEnrollmentDO.PLAN_ID_PREVIEW.equals(enrollment.getPlanId())) {
            throw exception(ENROLLMENT_NOT_EXISTS);
        }
        // 1.2 校验未退课
        if (LmsEnrollmentStatusEnum.WITHDRAWN.getStatus().equals(enrollment.getStatus())) {
            throw exception(ENROLLMENT_WITHDRAWN);
        }
        // 1.3 没有学习记录时，直接幂等返回
        LmsLessonRecordDO record = lessonRecordMapper.selectByEnrollmentIdAndLessonId(enrollment.getId(), reqVO.getLessonId());
        if (record == null) {
            return;
        }

        // 2. 先删除关联的作业记录，再删除课时记录
        homeworkService.deleteHomeworkListByLessonRecordIds(Collections.singleton(record.getId()), enrollment.getPlanId());
        lessonRecordMapper.deleteById(record.getId());

        // 3. 重算选课进度
        enrollmentService.refreshEnrollmentProgressAfterReset(enrollment.getId());
    }

    @Override
    public List<LmsCourseLessonDO> getLessonListByEnrollmentId(Long enrollmentId) {
        LmsEnrollmentDO enrollment = enrollmentService.validateEnrollmentExists(enrollmentId);
        return courseLessonService.getLessonListByCourseId(enrollment.getCourseId());
    }

    @Override
    public List<LmsLessonRecordDO> getLessonRecordListByEnrollmentId(Long enrollmentId) {
        return lessonRecordMapper.selectListByEnrollmentId(enrollmentId);
    }

    @Override
    public PageResult<LmsLessonRecordDO> getLessonRecordPage(LmsLessonRecordPageReqVO pageReqVO) {
        // 1.1 按昵称过滤学员
        Set<Long> userIds = null;
        if (StrUtil.isNotBlank(pageReqVO.getNickname())) {
            List<AdminUserRespDTO> users = adminUserApi.getUserListByNickname(pageReqVO.getNickname());
            userIds = convertSet(users, AdminUserRespDTO::getId);
        }
        // 1.2 按部门过滤学员，包含子部门；课时记录没有冗余部门，按部门下的用户过滤，与昵称同时传入时取交集
        if (pageReqVO.getDeptId() != null) {
            List<DeptRespDTO> childDepts = deptApi.getChildDeptList(pageReqVO.getDeptId());
            Set<Long> deptIds = convertSet(childDepts, DeptRespDTO::getId);
            deptIds.add(pageReqVO.getDeptId());
            Set<Long> deptUserIds = convertSet(adminUserApi.getUserListByDeptIds(deptIds), AdminUserRespDTO::getId);
            if (userIds == null) {
                userIds = deptUserIds;
            } else {
                userIds.retainAll(deptUserIds);
            }
        }
        if (userIds != null && userIds.isEmpty()) {
            return PageResult.empty();
        }

        // 2. 查询课时观看记录分页
        return lessonRecordMapper.selectPage(pageReqVO, userIds);
    }

    @Override
    public LmsLessonRecordDO getLessonRecord(Long id) {
        return lessonRecordMapper.selectById(id);
    }

    @Override
    public LmsLessonRecordDO getLessonRecordByEnrollmentIdAndLessonId(Long enrollmentId, Long lessonId) {
        return lessonRecordMapper.selectByEnrollmentIdAndLessonId(enrollmentId, lessonId);
    }

    @Override
    public Long getLessonRecordCountByLessonId(Long lessonId) {
        return lessonRecordMapper.selectCountByLessonId(lessonId);
    }

    @Override
    public Long getEffectiveDurationSum(LocalDateTime beginTime) {
        return lessonRecordMapper.selectSumEffectiveDurationByCreateTime(beginTime);
    }

    @Override
    public Map<LocalDate, Integer> getDailyActivityCountMapByUserId(Long userId, LocalDateTime beginTime) {
        List<LmsLessonRecordDO> records = lessonRecordMapper.selectListByUserIdAndActiveTime(userId, beginTime);
        Map<LocalDate, Integer> countMap = new TreeMap<>();
        for (LmsLessonRecordDO record : records) {
            // 同一课时记录在学习心跳日、完课日各计 1 次，同一天只计 1 次
            Set<LocalDate> dates = new HashSet<>();
            if (record.getLastHeartbeatTime() != null && !record.getLastHeartbeatTime().isBefore(beginTime)) {
                dates.add(record.getLastHeartbeatTime().toLocalDate());
            }
            if (record.getFinishTime() != null && !record.getFinishTime().isBefore(beginTime)) {
                dates.add(record.getFinishTime().toLocalDate());
            }
            dates.forEach(date -> countMap.merge(date, 1, Integer::sum));
        }
        return countMap;
    }

    // TODO @AI：链式调用？
    @Override
    public Map<Long, LmsLessonRecordStatRespBO> getLessonRecordStatMapByCourseIdAndEnrollmentIds(Long courseId,
                                                                                                Collection<Long> enrollmentIds) {
        if (CollUtil.isEmpty(enrollmentIds)) {
            return Collections.emptyMap();
        }
        // 分批统计，避免 IN 条件过长；同一课时的多批结果累加合并
        Map<Long, LmsLessonRecordStatRespBO> statMap = new HashMap<>();
        for (List<Long> ids : Lists.partition(new ArrayList<>(enrollmentIds), STAT_BATCH_SIZE)) {
            lessonRecordMapper.selectStatGroupByLessonId(courseId, ids).forEach(stat ->
                    statMap.merge(stat.getLessonId(), stat, (oldStat, newStat) -> {
                        oldStat.setStartedCount(oldStat.getStartedCount() + newStat.getStartedCount());
                        oldStat.setFinishedCount(oldStat.getFinishedCount() + newStat.getFinishedCount());
                        return oldStat;
                    }));
        }
        return statMap;
    }

}
