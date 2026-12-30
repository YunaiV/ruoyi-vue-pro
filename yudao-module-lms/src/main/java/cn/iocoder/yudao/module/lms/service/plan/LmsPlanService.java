package cn.iocoder.yudao.module.lms.service.plan;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.course.LmsPlanCourseSaveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.plan.LmsPlanPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.plan.LmsPlanSaveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.catalog.LmsPortalPlanCatalogPageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * LMS 培训计划 Service 接口
 *
 * @author 芋道源码
 */
public interface LmsPlanService {

    /**
     * 新增培训计划，初始为草稿
     *
     * @param createReqVO 新增信息
     * @param userId      操作人用户编号，未指定负责人时作为负责人
     * @return 计划编号
     */
    Long createPlan(LmsPlanSaveReqVO createReqVO, Long userId);

    /**
     * 更新培训计划；发布后只允许修改展示、公告、时间延长与名额等字段
     *
     * @param updateReqVO 修改信息
     */
    void updatePlan(LmsPlanSaveReqVO updateReqVO);

    /**
     * 发布培训计划：校验结业条件后，展开名单与选课
     *
     * @param id 计划编号
     */
    void publishPlan(Long id);

    /**
     * 结束培训计划，并对在训学员做终态结算
     *
     * @param id 计划编号
     */
    void finishPlan(Long id);

    /**
     * 取消培训计划，保留已展开的选课供自学
     *
     * @param id 计划编号
     */
    void cancelPlan(Long id);

    /**
     * 复制培训计划为新草稿，包含基本信息与课程，不包含公告、排课与学员
     *
     * @param id     来源计划编号
     * @param userId 操作人用户编号，作为新计划的负责人
     * @return 新计划编号
     */
    Long copyPlan(Long id, Long userId);

    /**
     * 删除没有学员的草稿计划
     *
     * @param id 计划编号
     */
    void deletePlan(Long id);

    /**
     * 更新计划的课程列表，数组顺序即学习顺序
     *
     * @param updateReqVO 课程信息
     */
    void updatePlanCourseList(LmsPlanCourseSaveReqVO updateReqVO);

    /**
     * 结算已过结束时间的培训计划，用于定时任务
     *
     * @return 结算的计划数
     */
    int finishExpiredPlans();

    /**
     * 为未来 24 小时内开班的进行中计划发送开班前提醒，每个计划只提醒一次，用于定时任务
     *
     * @return 发送提醒的计划数
     */
    int sendStartRemindPlans();

    /**
     * 占用计划名额；名额不足时抛出异常
     *
     * @param id    计划编号
     * @param count 占用人数
     */
    void updatePlanEnrolledCountIncr(Long id, int count);

    /**
     * 释放计划名额
     *
     * @param id    计划编号
     * @param count 释放人数
     */
    void updatePlanEnrolledCountDecr(Long id, int count);

    /**
     * 更新计划的最新班务公告，兼容单条公告的展示
     *
     * @param id         计划编号
     * @param notice     公告内容，为空时清空公告
     * @param noticeTime 公告发布时间，为空时清空发布时间
     */
    void updatePlanLatestNotice(Long id, String notice, LocalDateTime noticeTime);

    /**
     * 校验培训计划存在
     *
     * @param id 计划编号
     * @return 培训计划
     */
    LmsPlanDO validatePlanExists(Long id);

    /**
     * 查询培训计划
     *
     * @param id 计划编号
     * @return 培训计划
     */
    LmsPlanDO getPlan(Long id);

    /**
     * 查询培训计划分页
     *
     * @param pageReqVO 分页查询
     * @return 培训计划分页
     */
    PageResult<LmsPlanDO> getPlanPage(LmsPlanPageReqVO pageReqVO);

    /**
     * 查询指定范围内未结束的培训计划分页，用于学员端目录
     *
     * @param pageReqVO 分页查询
     * @param ids       计划编号列表
     * @param now       当前时间
     * @return 培训计划分页
     */
    PageResult<LmsPlanDO> getCatalogPlanPage(LmsPortalPlanCatalogPageReqVO pageReqVO, Collection<Long> ids, LocalDateTime now);

    /**
     * 查询开放自主报名且未结束的培训计划列表
     *
     * @param now 当前时间
     * @return 培训计划列表
     */
    List<LmsPlanDO> getCatalogPlanList(LocalDateTime now);

    /**
     * 查询指定状态的培训计划列表
     *
     * @param status 状态
     * @return 培训计划列表
     */
    List<LmsPlanDO> getPlanListByStatus(Integer status);

    /**
     * 查询用户作为协作者/助教的培训计划列表
     *
     * @param userId 用户编号
     * @return 培训计划列表
     */
    List<LmsPlanDO> getPlanListByAssistantUserId(Long userId);

    /**
     * 按编号查询培训计划列表
     *
     * @param ids 计划编号列表
     * @return 培训计划列表
     */
    List<LmsPlanDO> getPlanList(Collection<Long> ids);

    /**
     * 查询培训计划 Map
     *
     * @param ids 计划编号列表
     * @return 培训计划 Map，KEY 为计划编号
     */
    default Map<Long, LmsPlanDO> getPlanMap(Collection<Long> ids) {
        List<LmsPlanDO> plans = getPlanList(ids);
        return convertMap(plans, LmsPlanDO::getId);
    }

    /**
     * 查询单个计划的课程列表，并校验计划存在
     *
     * @param planId 计划编号
     * @return 计划课程列表，按学习顺序排列
     */
    List<LmsPlanCourseDO> getPlanCourseListByPlanId(Long planId);

    /**
     * 查询计划课程列表
     *
     * @param planIds 计划编号列表
     * @return 计划课程列表，按学习顺序排列
     */
    List<LmsPlanCourseDO> getPlanCourseListByPlanIds(Collection<Long> planIds);

    /**
     * 查询分类下的培训计划数量
     *
     * @param categoryId 分类编号
     * @return 培训计划数量
     */
    Long getPlanCountByCategoryId(Long categoryId);

    /**
     * 查询使用证书模板的培训计划数量
     *
     * @param certificateTemplateId 证书模板编号
     * @return 培训计划数量
     */
    Long getPlanCountByCertificateTemplateId(Long certificateTemplateId);

    /**
     * 查询课程被培训计划使用的次数
     *
     * @param courseId 课程编号
     * @return 计划课程数量
     */
    Long getPlanCourseCountByCourseId(Long courseId);

}
