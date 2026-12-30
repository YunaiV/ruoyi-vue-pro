package cn.iocoder.yudao.module.lms.service.plan;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.user.LmsPlanUserAssignReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.user.LmsPlanUserPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.user.LmsPlanUserQuitReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.user.LmsPlanUserUrgeReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.catalog.LmsPortalPlanCatalogPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.plan.LmsPortalPlanPageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanUserDO;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * LMS 培训计划学员 Service 接口
 *
 * @author 芋道源码
 */
public interface LmsPlanUserService {

    /**
     * 发布时展开名单与选课；指定人员的计划不展开，发布后再指派
     *
     * @param plan 已发布的培训计划
     */
    void createPlanUsersForPublish(LmsPlanDO plan);

    /**
     * 指派学员入班，只允许进行中的计划
     *
     * @param assignReqVO 指派信息
     * @return 本次加入的人数
     */
    Integer assignPlanUsers(LmsPlanUserAssignReqVO assignReqVO);

    /**
     * 管理员移出学员
     *
     * @param quitReqVO 退班信息
     */
    void quitPlanUser(LmsPlanUserQuitReqVO quitReqVO);

    /**
     * 站内信催学，24 小时内已催过的学员跳过；发送失败的学员不占用间隔，可以重新催学
     *
     * @param urgeReqVO 催学信息
     * @return 本次发送成功的人数
     */
    Integer urgePlanUsers(LmsPlanUserUrgeReqVO urgeReqVO);

    /**
     * 向在训学员发送计划发布站内信；单个学员发送失败，不影响其他学员
     *
     * @param plan 已发布的培训计划
     */
    void sendPlanPublishNotice(LmsPlanDO plan);

    /**
     * 向在训学员发送开班前提醒站内信；单个学员发送失败，不影响其他学员
     *
     * @param plan 培训计划
     */
    void sendPlanStartRemindNotice(LmsPlanDO plan);

    /**
     * 学员自助报名
     *
     * @param planId 计划编号
     * @param userId 学员用户编号
     */
    void enrollPlan(Long planId, Long userId);

    /**
     * 学员自助退班，只允许自主报名且未结业
     *
     * @param planId 计划编号
     * @param userId 学员用户编号
     */
    void quitPlan(Long planId, Long userId);

    /**
     * 重算学员的结业情况，与触发重算的业务同一事务；达标后置为已结业并发证
     *
     * @param planId 计划编号
     * @param userId 学员用户编号
     */
    void recalculatePlanUser(Long planId, Long userId);

    /**
     * 重算计划下全部在训学员的结业情况，与触发重算的业务同一事务
     *
     * @param planId 计划编号
     */
    void recalculatePlan(Long planId);

    /**
     * 结束计划时，结算在训学员为已结业或未结业
     *
     * @param plan 培训计划
     */
    void settlePlanUsers(LmsPlanDO plan);

    /**
     * 查询计划学员
     *
     * @param planId 计划编号
     * @param userId 学员用户编号
     * @return 计划学员
     */
    LmsPlanUserDO getPlanUserByPlanIdAndUserId(Long planId, Long userId);

    /**
     * 查询计划学员
     *
     * @param id 编号
     * @return 计划学员
     */
    LmsPlanUserDO getPlanUser(Long id);

    /**
     * 查询计划的在训学员列表
     *
     * @param planId 计划编号
     * @return 计划学员列表
     */
    List<LmsPlanUserDO> getTrainingPlanUserList(Long planId);

    /**
     * 查询计划下指定状态的学员列表
     *
     * @param planId 计划编号
     * @param status 学员状态
     * @return 计划学员列表
     */
    List<LmsPlanUserDO> getPlanUserListByPlanIdAndStatus(Long planId, Integer status);

    /**
     * 查询多个学员在计划中的记录列表
     *
     * @param planId  计划编号
     * @param userIds 学员用户编号列表
     * @return 计划学员列表
     */
    List<LmsPlanUserDO> getPlanUserListByPlanIdAndUserIds(Long planId, Collection<Long> userIds);

    /**
     * 查询计划学员分页，并校验计划存在
     *
     * @param pageReqVO 分页查询
     * @return 计划学员分页
     */
    PageResult<LmsPlanUserDO> getPlanUserPage(LmsPlanUserPageReqVO pageReqVO);

    /**
     * 按场次的考勤状态查询计划学员分页，包含未签到的学员
     *
     * @param pageParam        分页参数
     * @param planId           计划编号
     * @param scheduleId       排课编号
     * @param attendanceStatus 考勤状态，0 表示未签到，为空表示全部
     * @param statuses         学员状态列表
     * @return 计划学员分页
     */
    PageResult<LmsPlanUserDO> getAttendancePlanUserPage(PageParam pageParam, Long planId, Long scheduleId,
                                                        Integer attendanceStatus, Collection<Integer> statuses);

    /**
     * 查询学员本人的计划分页，不包含已退班
     *
     * @param pageReqVO 分页查询
     * @param userId    学员用户编号
     * @return 计划学员分页
     */
    PageResult<LmsPlanUserDO> getMyPlanUserPage(LmsPortalPlanPageReqVO pageReqVO, Long userId);

    /**
     * 查询学员可报名的计划分页
     *
     * @param pageReqVO 分页查询
     * @param userId    学员用户编号
     * @return 培训计划分页
     */
    PageResult<LmsPlanDO> getCatalogPlanPage(LmsPortalPlanCatalogPageReqVO pageReqVO, Long userId);

    /**
     * 按名称或说明检索学员可报名的计划，忽略大小写；按开始时间正序、编号倒序
     *
     * @param keyword 关键词
     * @param userId  学员用户编号
     * @param limit   数量
     * @return 培训计划列表
     */
    List<LmsPlanDO> searchCatalogPlanList(String keyword, Long userId, int limit);

    /**
     * 校验计划开放报名，且学员在人群范围内
     *
     * @param planId 计划编号
     * @param userId 学员用户编号
     * @return 培训计划
     */
    LmsPlanDO validateCatalogPlan(Long planId, Long userId);

    /**
     * 查询学员在指定计划中的记录列表
     *
     * @param userId  学员用户编号
     * @param planIds 计划编号列表
     * @return 计划学员列表
     */
    List<LmsPlanUserDO> getPlanUserListByUserIdAndPlanIds(Long userId, Collection<Long> planIds);

    /**
     * 查询学员在指定计划中的记录 Map
     *
     * @param userId  学员用户编号
     * @param planIds 计划编号列表
     * @return 计划学员 Map，KEY 为计划编号
     */
    default Map<Long, LmsPlanUserDO> getPlanUserMap(Long userId, Collection<Long> planIds) {
        List<LmsPlanUserDO> planUsers = getPlanUserListByUserIdAndPlanIds(userId, planIds);
        return convertMap(planUsers, LmsPlanUserDO::getPlanId);
    }

    /**
     * 查询多个计划下指定状态的学员人次
     *
     * @param planIds  计划编号列表
     * @param statuses 学员状态列表
     * @return 学员人次
     */
    Long getPlanUserCountByPlanIdsAndStatuses(Collection<Long> planIds, Collection<Integer> statuses);

    /**
     * 查询学员有效的计划学员列表，不包含已退班
     *
     * @param userId 学员用户编号
     * @return 计划学员列表
     */
    List<LmsPlanUserDO> getActivePlanUserListByUserId(Long userId);

    /**
     * 查询计划有效的学员列表，不包含已退班
     *
     * @param planId 计划编号
     * @return 计划学员列表
     */
    List<LmsPlanUserDO> getActivePlanUserListByPlanId(Long planId);

    /**
     * 校验用户是计划的有效学员，不包含已退班；用于学员端的公告与班级讨论
     *
     * @param planId 计划编号
     * @param userId 学员用户编号
     * @return 计划学员
     */
    LmsPlanUserDO validateActivePlanUser(Long planId, Long userId);

}
