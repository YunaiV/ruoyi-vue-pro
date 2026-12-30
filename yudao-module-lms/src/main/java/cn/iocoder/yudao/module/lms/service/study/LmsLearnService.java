package cn.iocoder.yudao.module.lms.service.study;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.learn.LmsPortalHeartbeatReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.lesson.LmsLessonRecordPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.lesson.LmsLessonRecordResetReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.lesson.LmsLessonRecordVerifyReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsLessonRecordDO;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsLearnRespBO;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsLessonAccessRespBO;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsLessonRecordStatRespBO;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * LMS 课时学习 Service 接口
 *
 * @author 芋道源码
 */
public interface LmsLearnService {

    /**
     * 学员访问选课的统一校验：归属、退课、计划学员状态与必修课程顺序
     *
     * @param enrollmentId 选课编号
     * @param userId       学员用户编号
     * @return 选课
     */
    LmsEnrollmentDO validateEnrollmentAccess(Long enrollmentId, Long userId);

    /**
     * 学员访问课时的统一校验：在选课校验的基础上，校验课时归属与解锁
     *
     * @param enrollmentId 选课编号
     * @param lessonId     课时编号
     * @param userId       学员用户编号
     * @return 校验结果
     */
    LmsLessonAccessRespBO validateLessonAccess(Long enrollmentId, Long lessonId, Long userId);

    /**
     * 查询学习页的初始化信息
     *
     * @param enrollmentId 选课编号
     * @param userId       学员用户编号
     * @return 初始化信息
     */
    LmsLearnRespBO getLearn(Long enrollmentId, Long userId);

    /**
     * 上报音视频学习心跳；单次推进的秒数按距离上次心跳的真实时间封顶
     *
     * @param heartbeatReqVO 心跳信息
     * @param userId         学员用户编号
     * @return 更新后的选课与课时记录
     */
    LmsLessonAccessRespBO heartbeat(LmsPortalHeartbeatReqVO heartbeatReqVO, Long userId);

    /**
     * 非媒体课时申请完课，不支持音视频与作业课时
     *
     * @param enrollmentId 选课编号
     * @param lessonId     课时编号
     * @param userId       学员用户编号
     */
    void completeLesson(Long enrollmentId, Long lessonId, Long userId);

    /**
     * 记录课程附件下载日志；附件需属于选课所属课程，学员视角试学不记录
     *
     * @param enrollmentId 选课编号
     * @param url          附件地址
     * @param userId       学员用户编号
     */
    void recordAttachmentDownload(Long enrollmentId, String url, Long userId);

    /**
     * 查询课时学习记录，不存在则创建
     *
     * @param enrollment 选课
     * @param lesson     课时
     * @return 课时学习记录
     */
    LmsLessonRecordDO getOrCreateLessonRecord(LmsEnrollmentDO enrollment, LmsCourseLessonDO lesson);

    /**
     * 将课时学习记录置为完成；不刷新选课进度，由调用方处理
     *
     * @param record 课时学习记录
     */
    void finishLessonRecord(LmsLessonRecordDO record);

    /**
     * 管理员人工核销课时完课
     *
     * @param verifyReqVO 核销信息
     * @param userId      核销人用户编号
     */
    void verifyLessonRecord(LmsLessonRecordVerifyReqVO verifyReqVO, Long userId);

    /**
     * 删除选课下的学员视角试学课时记录，以及关联的试学作业记录；正式记录不受影响
     *
     * @param enrollmentId 选课编号
     */
    void deletePreviewLessonRecordsByEnrollmentId(Long enrollmentId);

    /**
     * 删除选课下指定计划归属的课时记录，以及关联的作业记录，用于重置学习记录
     *
     * @param enrollmentId 选课编号
     * @param planId       计划编号；自主选课为 0，学员视角试学为 -1
     */
    void deleteLessonRecordsByEnrollmentId(Long enrollmentId, Long planId);

    /**
     * 管理员重置单个课时的学习记录：删除课时记录与关联的作业记录，并重算选课进度；没有学习记录时直接返回
     *
     * @param reqVO 重置信息
     */
    void resetLessonRecord(LmsLessonRecordResetReqVO reqVO);

    /**
     * 查询选课所属课程的课时列表；选课不存在时抛出异常
     *
     * @param enrollmentId 选课编号
     * @return 课时列表，按大纲顺序排列
     */
    List<LmsCourseLessonDO> getLessonListByEnrollmentId(Long enrollmentId);

    /**
     * 查询选课的课时学习记录
     *
     * @param enrollmentId 选课编号
     * @return 课时学习记录列表
     */
    List<LmsLessonRecordDO> getLessonRecordListByEnrollmentId(Long enrollmentId);

    /**
     * 查询课时观看记录分页，不含学员视角试学记录
     *
     * @param pageReqVO 分页查询
     * @return 课时观看记录分页
     */
    PageResult<LmsLessonRecordDO> getLessonRecordPage(LmsLessonRecordPageReqVO pageReqVO);

    /**
     * 查询课时学习记录
     *
     * @param id 课时学习记录编号
     * @return 课时学习记录
     */
    LmsLessonRecordDO getLessonRecord(Long id);

    /**
     * 查询选课下指定课时的学习记录
     *
     * @param enrollmentId 选课编号
     * @param lessonId     课时编号
     * @return 课时学习记录
     */
    LmsLessonRecordDO getLessonRecordByEnrollmentIdAndLessonId(Long enrollmentId, Long lessonId);

    /**
     * 查询课时的学习记录数量，不含学员视角试学记录
     *
     * @param lessonId 课时编号
     * @return 学习记录数量
     */
    Long getLessonRecordCountByLessonId(Long lessonId);

    /**
     * 统计指定时间之后创建的学习记录的有效学习时长，不含学员视角试学记录
     *
     * @param beginTime 开始时间
     * @return 有效学习时长，单位：秒
     */
    Long getEffectiveDurationSum(LocalDateTime beginTime);

    /**
     * 按日期统计学员的学习活跃课时数，不含学员视角试学记录
     *
     * 同一课时记录在学习心跳日、完课日各计 1 次，同一天只计 1 次
     *
     * @param userId    学员用户编号
     * @param beginTime 开始时间
     * @return 活跃课时数 Map，KEY 为日期；没有活跃的日期不返回
     */
    Map<LocalDate, Integer> getDailyActivityCountMapByUserId(Long userId, LocalDateTime beginTime);

    /**
     * 按课时统计指定选课在课程下的开始学习人数与完成人数
     *
     * @param courseId      课程编号
     * @param enrollmentIds 选课编号列表
     * @return 统计 Map，KEY 为课时编号；没有学习记录的课时不返回
     */
    Map<Long, LmsLessonRecordStatRespBO> getLessonRecordStatMapByCourseIdAndEnrollmentIds(Long courseId,
                                                                                         Collection<Long> enrollmentIds);

}
