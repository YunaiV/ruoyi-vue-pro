package cn.iocoder.yudao.module.lms.service.study;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.course.LmsPortalMyCoursePageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentAssignReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentFunnelReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentMatrixPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentRiskPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment.LmsEnrollmentUpdateDeadlineReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsEnrollmentFunnelRespBO;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsEnrollmentGroupStatRespBO;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsEnrollmentMatrixRespBO;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsEnrollmentRiskRespBO;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsEnrollmentUserRankRespBO;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsEnrollmentUserSummaryRespBO;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * LMS 选课 Service 接口
 *
 * @author 芋道源码
 */
public interface LmsEnrollmentService {

    /**
     * 自主选课；已退课的原行复活
     *
     * @param courseId 课程编号
     * @param userId   学员用户编号
     * @return 选课编号
     */
    Long joinCourse(Long courseId, Long userId);

    /**
     * 讲师或管理员以学员视角试学课程；已有试学选课时直接复用，草稿、已下架的课程也允许试学
     *
     * @param courseId 课程编号
     * @param userId   用户编号
     * @return 试学选课编号
     */
    Long joinCoursePreview(Long courseId, Long userId);

    /**
     * 重置本人的试学体验进度：删除试学课时与作业记录，选课恢复为未学习；没有试学选课时直接返回
     *
     * @param courseId 课程编号
     * @param userId   用户编号
     */
    void resetCoursePreview(Long courseId, Long userId);

    /**
     * 为培训计划学员展开选课；已退课的原行复活，已存在的跳过
     *
     * @param plan        培训计划
     * @param planCourses 计划课程列表
     * @param userDeptMap 学员部门 Map，KEY 为学员用户编号，VALUE 为部门编号
     */
    void createPlanEnrollments(LmsPlanDO plan, List<LmsPlanCourseDO> planCourses, Map<Long, Long> userDeptMap);

    /**
     * 退出培训计划时，退掉学员未完成的计划选课
     *
     * @param planId 计划编号
     * @param userId 学员用户编号
     */
    void withdrawPlanEnrollments(Long planId, Long userId);

    /**
     * 管理员退课，只允许未完成的自主选课
     *
     * @param id 选课编号
     */
    void withdrawEnrollment(Long id);

    /**
     * 更新计划课程下未完成选课的截止时间
     *
     * @param planId   计划编号
     * @param courseId 课程编号
     * @param deadline 截止时间，允许为空
     */
    void updateEnrollmentListDeadlineByPlanIdAndCourseId(Long planId, Long courseId, LocalDateTime deadline);

    /**
     * 管理员为单课程批量指派学员，生成自主选课；已退课的原行复活，已有有效选课的跳过
     *
     * @param reqVO 指派信息
     * @return 新增与复活的选课数量
     */
    Integer assignCourseUsers(LmsEnrollmentAssignReqVO reqVO);

    /**
     * 管理员修改选课的截止时间，只允许未完成的选课
     *
     * @param reqVO 修改信息
     */
    void updateEnrollmentDeadline(LmsEnrollmentUpdateDeadlineReqVO reqVO);

    /**
     * 管理员批量重置选课：删除课时与作业记录，选课恢复为未学习；已退课与学员视角试学的选课跳过
     *
     * 已入账的学分、已颁发的证书不回收
     *
     * @param ids 选课编号列表
     * @return 实际重置的选课数量
     */
    Integer resetEnrollments(Collection<Long> ids);

    /**
     * 删除部分课时记录后，按剩余的课时记录重算选课进度；已退课与学员视角试学的选课不处理
     *
     * @param id 选课编号
     */
    void refreshEnrollmentProgressAfterReset(Long id);

    /**
     * 学员确认完课合规承诺；已确认时直接返回
     *
     * @param id     选课编号
     * @param userId 学员用户编号
     */
    void acknowledgeEnrollment(Long id, Long userId);

    /**
     * 讲师当面签字核验学员完课；已核验时直接返回
     *
     * @param id             选课编号
     * @param operatorUserId 核验人用户编号
     */
    void signOffEnrollment(Long id, Long operatorUserId);

    /**
     * 校验选课存在
     *
     * @param id 选课编号
     * @return 选课
     */
    LmsEnrollmentDO validateEnrollmentExists(Long id);

    /**
     * 更新选课的最近学习课时与时间，不重算进度
     *
     * @param enrollment   选课
     * @param lastLessonId 最近学习的课时编号
     * @return 更新后的选课
     */
    LmsEnrollmentDO updateEnrollmentLastStudy(LmsEnrollmentDO enrollment, Long lastLessonId);

    /**
     * 按课时学习记录刷新选课进度；完课时在同一事务内入账学分、发证并重算培训计划
     *
     * @param id           选课编号
     * @param lastLessonId 最近学习的课时编号；为空时不更新学习时间
     * @return 刷新后的选课
     */
    LmsEnrollmentDO refreshEnrollmentProgress(Long id, Long lastLessonId);

    /**
     * 分批刷新课程下学习中的选课进度，用于课时删除后；需在删除课时的事务提交后调用
     *
     * @param courseId 课程编号
     */
    void refreshEnrollmentListProgressByCourseId(Long courseId);

    /**
     * 查询选课
     *
     * @param id 选课编号
     * @return 选课
     */
    LmsEnrollmentDO getEnrollment(Long id);

    /**
     * 查询本人自主选课的编号，不包含已退课
     *
     * @param userId    学员用户编号
     * @param courseIds 课程编号列表
     * @return 选课编号 Map，KEY 为课程编号
     */
    Map<Long, Long> getSelfEnrollmentIdMap(Long userId, Collection<Long> courseIds);

    /**
     * 查询本人在指定课程中的有效选课编号，不包含已退课；包含自主选课与计划选课
     *
     * 同一课程同时有自主选课与计划选课时，优先返回自主选课
     *
     * @param userId    学员用户编号
     * @param courseIds 课程编号列表
     * @return 选课编号 Map，KEY 为课程编号
     */
    Map<Long, Long> getActiveEnrollmentIdMap(Long userId, Collection<Long> courseIds);

    /**
     * 查询本人有效选课的课程编号列表，不包含已退课与试学；包含自主选课与计划选课
     *
     * @param userId 学员用户编号
     * @return 课程编号列表，已去重
     */
    List<Long> getActiveCourseIdListByUserId(Long userId);

    /**
     * 查询本人在多个计划内的选课
     *
     * @param userId  学员用户编号
     * @param planIds 计划编号列表
     * @return 选课列表
     */
    List<LmsEnrollmentDO> getEnrollmentListByUserIdAndPlanIds(Long userId, Collection<Long> planIds);

    /**
     * 查询多个学员在计划内的选课
     *
     * @param planId  计划编号
     * @param userIds 学员用户编号列表
     * @return 选课列表
     */
    List<LmsEnrollmentDO> getEnrollmentListByPlanIdAndUserIds(Long planId, Collection<Long> userIds);

    /**
     * 查询选课分页
     *
     * @param pageReqVO 分页查询
     * @return 选课分页
     */
    PageResult<LmsEnrollmentDO> getEnrollmentPage(LmsEnrollmentPageReqVO pageReqVO);

    /**
     * 查询部门学员 × 课程的学习进度矩阵分页；只包含启用的学员，按部门、编号排序后在内存中分页
     *
     * @param pageReqVO 分页查询；pageSize 为 {@link cn.iocoder.yudao.framework.common.pojo.PageParam#PAGE_SIZE_NONE} 时不分页
     * @return 学习进度矩阵
     */
    LmsEnrollmentMatrixRespBO getEnrollmentMatrixPage(LmsEnrollmentMatrixPageReqVO pageReqVO);

    /**
     * 查询完课转化漏斗，以及逐课时流失分布或计划内逐课程完课分布；不含退课与试学
     *
     * @param reqVO 查询条件
     * @return 完课转化漏斗
     */
    LmsEnrollmentFunnelRespBO getEnrollmentFunnel(LmsEnrollmentFunnelReqVO reqVO);

    /**
     * 查询静默与风险学员分页，即命中静默未学、已逾期或临期预警的未完成选课；不含退课与试学
     *
     * @param pageReqVO 分页查询
     * @return 风险学员分页
     */
    PageResult<LmsEnrollmentRiskRespBO> getEnrollmentRiskPage(LmsEnrollmentRiskPageReqVO pageReqVO);

    /**
     * 查询学员本人的选课分页
     *
     * @param pageReqVO 分页查询
     * @param userId    学员用户编号
     * @return 选课分页
     */
    PageResult<LmsEnrollmentDO> getMyEnrollmentPage(LmsPortalMyCoursePageReqVO pageReqVO, Long userId);

    /**
     * 查询学员的学习总览，不含退课与试学
     *
     * @param userId 学员用户编号
     * @return 学习总览；没有选课时各项为 0
     */
    LmsEnrollmentUserSummaryRespBO getEnrollmentUserSummary(Long userId);

    /**
     * 查询课程的选课数量
     *
     * @param courseId 课程编号
     * @return 选课数量
     */
    Long getEnrollmentCountByCourseId(Long courseId);

    /**
     * 按完课日期统计完课人次
     *
     * @param beginTime 开始时间
     * @return 完课人次 Map，KEY 为完课日期；没有数据的日期不返回
     */
    Map<LocalDate, Long> getEnrollmentFinishCountMapGroupByDate(LocalDateTime beginTime);

    /**
     * 按选课日期统计选课人次
     *
     * @param beginTime 开始时间
     * @return 选课人次 Map，KEY 为选课日期；没有数据的日期不返回
     */
    Map<LocalDate, Long> getEnrollmentCreateCountMapGroupByDate(LocalDateTime beginTime);

    /**
     * 按部门统计选课人次与完课人次，不含退课
     *
     * @return 统计结果，分组编号为部门编号
     */
    List<LmsEnrollmentGroupStatRespBO> getEnrollmentCountGroupByDeptId();

    /**
     * 按课程统计选课人次与完课人次，不含退课；只返回选课人次最多的前几门课程
     *
     * @param limit 课程数量
     * @return 统计结果，分组编号为课程编号，按选课人次倒序
     */
    List<LmsEnrollmentGroupStatRespBO> getTopEnrollmentCountGroupByCourseId(int limit);

    /**
     * 按学员统计有效学习时长，不含退课与试学；只返回学习时长最多的前几名学员
     *
     * @param limit 学员数量
     * @return 统计结果，按学习时长倒序
     */
    List<LmsEnrollmentUserRankRespBO> getTopDurationUserList(int limit);

    /**
     * 查询学员未完成的有效选课，不含退课与试学；按最近学习时间倒序
     *
     * @param userId 学员用户编号
     * @param limit  数量
     * @return 选课列表
     */
    List<LmsEnrollmentDO> getActiveUnfinishedListByUserId(Long userId, int limit);

}
