package cn.iocoder.yudao.module.lms.service.study;

import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.learn.LmsPortalHeartbeatReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.learn.LmsPortalHeartbeatRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.learn.LmsPortalLearnRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.learn.LmsPortalLessonRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.lesson.LmsLessonRecordVerifyReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsLessonRecordDO;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsLessonAccessRespBO;

import java.time.LocalDateTime;
import java.util.List;

/**
 * LMS 课时学习 Service 接口
 *
 * @author 芋道源码
 */
public interface LmsLearnService {

    /**
     * 学员访问选课的统一校验：归属、退课、计划学员状态与必修课程顺序
     *
     * @param userId       学员用户编号
     * @param enrollmentId 选课编号
     * @return 选课
     */
    LmsEnrollmentDO validateEnrollmentAccess(Long userId, Long enrollmentId);

    /**
     * 学员访问课时的统一校验：在选课校验的基础上，校验课时归属与解锁
     *
     * @param userId       学员用户编号
     * @param enrollmentId 选课编号
     * @param lessonId     课时编号
     * @return 校验结果
     */
    LmsLessonAccessRespBO validateLessonAccess(Long userId, Long enrollmentId, Long lessonId);

    /**
     * 查询学习页的初始化信息
     *
     * @param userId       学员用户编号
     * @param enrollmentId 选课编号
     * @return 初始化信息
     */
    LmsPortalLearnRespVO getLearn(Long userId, Long enrollmentId);

    /**
     * 查询课时详情
     *
     * @param userId       学员用户编号
     * @param enrollmentId 选课编号
     * @param lessonId     课时编号
     * @return 课时详情
     */
    LmsPortalLessonRespVO getLesson(Long userId, Long enrollmentId, Long lessonId);

    /**
     * 上报音视频学习心跳；单次推进的秒数按距离上次心跳的真实时间封顶
     *
     * @param userId         学员用户编号
     * @param heartbeatReqVO 心跳信息
     * @return 最新的学习进度
     */
    LmsPortalHeartbeatRespVO heartbeat(Long userId, LmsPortalHeartbeatReqVO heartbeatReqVO);

    /**
     * 非媒体课时申请完课，不支持音视频与作业课时
     *
     * @param userId       学员用户编号
     * @param enrollmentId 选课编号
     * @param lessonId     课时编号
     */
    void completeLesson(Long userId, Long enrollmentId, Long lessonId);

    /**
     * 获得课时学习记录并加锁，不存在则创建；需在读已提交的事务中，先锁定选课再调用，避免并发重复创建
     *
     * @param enrollment 已锁定的选课
     * @param lesson     课时
     * @return 课时学习记录
     */
    LmsLessonRecordDO getOrCreateLessonRecordForUpdate(LmsEnrollmentDO enrollment, LmsCourseLessonDO lesson);

    /**
     * 将课时学习记录置为完成；不刷新选课进度，由调用方处理
     *
     * @param record 课时学习记录
     */
    void finishLessonRecord(LmsLessonRecordDO record);

    /**
     * 管理员人工核销课时完课
     *
     * @param operatorId  核销人用户编号
     * @param verifyReqVO 核销信息
     */
    void verifyLessonRecord(Long operatorId, LmsLessonRecordVerifyReqVO verifyReqVO);

    /**
     * 查询选课的课时学习记录
     *
     * @param enrollmentId 选课编号
     * @return 课时学习记录列表
     */
    List<LmsLessonRecordDO> getLessonRecordList(Long enrollmentId);

    /**
     * 查询课时学习记录
     *
     * @param id 课时学习记录编号
     * @return 课时学习记录
     */
    LmsLessonRecordDO getLessonRecord(Long id);

    /**
     * 查询课时学习记录并加锁，需在事务中调用
     *
     * @param id 课时学习记录编号
     * @return 课时学习记录
     */
    LmsLessonRecordDO getLessonRecordForUpdate(Long id);

    /**
     * 查询课时的学习记录数量
     *
     * @param lessonId 课时编号
     * @return 学习记录数量
     */
    Long getLessonRecordCountByLessonId(Long lessonId);

    /**
     * 统计指定时间之后创建的学习记录的有效学习时长
     *
     * @param beginTime 开始时间
     * @return 有效学习时长，单位：秒
     */
    Long getEffectiveDurationSum(LocalDateTime beginTime);

}
