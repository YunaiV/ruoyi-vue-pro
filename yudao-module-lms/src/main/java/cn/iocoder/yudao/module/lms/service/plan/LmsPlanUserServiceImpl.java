package cn.iocoder.yudao.module.lms.service.plan;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.date.LocalDateTimeUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.user.LmsPlanUserAssignReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.user.LmsPlanUserPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.user.LmsPlanUserQuitReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.user.LmsPlanUserUrgeReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.catalog.LmsPortalPlanCatalogPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.plan.LmsPortalPlanPageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanAttendanceDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanScheduleDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanUserDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanUserMapper;
import cn.iocoder.yudao.module.lms.enums.LmsNotifyTemplateConstants;
import cn.iocoder.yudao.module.lms.enums.plan.LmsAttendanceStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanJoinModeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScheduleStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScopeTypeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanUserSourceEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanUserStatusEnum;
import cn.iocoder.yudao.module.lms.enums.study.LmsEnrollmentStatusEnum;
import cn.iocoder.yudao.module.lms.service.certificate.LmsCertificateService;
import cn.iocoder.yudao.module.lms.service.study.LmsEnrollmentService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.notify.dto.NotifySendSingleToUserReqDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap2;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;

/**
 * LMS 培训计划学员 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class LmsPlanUserServiceImpl implements LmsPlanUserService {

    /**
     * 展开名单、重算结业时，每批处理的人数
     */
    private static final int BATCH_SIZE = 500;
    /**
     * 催学的最小间隔
     */
    private static final Duration URGE_INTERVAL = Duration.ofHours(24);

    @Resource
    private LmsPlanUserMapper planUserMapper;

    @Resource
    @Lazy // 延迟，避免循环依赖报错
    private LmsPlanService planService;
    @Resource
    @Lazy // 延迟，避免循环依赖报错
    private LmsPlanScheduleService scheduleService;
    @Resource
    @Lazy // 延迟，避免循环依赖报错
    private LmsPlanAttendanceService attendanceService;
    @Resource
    private LmsEnrollmentService enrollmentService;
    @Resource
    @Lazy // 延迟，避免循环依赖报错
    private LmsCertificateService certificateService;

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private DeptApi deptApi;
    @Resource
    private NotifyMessageSendApi notifyMessageSendApi;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void createPlanUsersForPublish(LmsPlanDO plan) {
        // 情况一：指定人员由管理员在发布后指派，仅自主报名由学员自行报名，都不展开名单
        if (LmsPlanScopeTypeEnum.USER.getType().equals(plan.getScopeType())
                || LmsPlanJoinModeEnum.SELF.getMode().equals(plan.getJoinMode())) {
            return;
        }

        // 情况二：按人群范围分批展开
        List<AdminUserRespDTO> users = getScopeUsers(plan);
        CollUtil.split(users, BATCH_SIZE).forEach(list ->
                joinPlan(plan.getId(), list, LmsPlanUserSourceEnum.ASSIGN.getSource()));
    }

    /**
     * 查询人群范围内的启用用户；部门范围包含子部门
     *
     * @param plan 培训计划
     * @return 用户列表
     */
    private List<AdminUserRespDTO> getScopeUsers(LmsPlanDO plan) {
        List<AdminUserRespDTO> users;
        if (LmsPlanScopeTypeEnum.ALL.getType().equals(plan.getScopeType())) {
            users = adminUserApi.getUserListByStatus(CommonStatusEnum.ENABLE.getStatus());
        } else if (LmsPlanScopeTypeEnum.DEPT.getType().equals(plan.getScopeType())) {
            List<DeptRespDTO> childDepts = deptApi.getChildDeptList(plan.getScopeIds());
            Set<Long> deptIds = convertSet(childDepts, DeptRespDTO::getId);
            deptIds.addAll(plan.getScopeIds());
            users = adminUserApi.getUserListByDeptIds(deptIds);
        } else if (LmsPlanScopeTypeEnum.POST.getType().equals(plan.getScopeType())) {
            users = adminUserApi.getUserListByPostIds(plan.getScopeIds());
        } else {
            users = Collections.emptyList();
        }
        return filterList(users, user -> CommonStatusEnum.isEnable(user.getStatus()));
    }

    /**
     * 学员入班：先展开选课，再写入名单，最后占用名额；名额不足时整体回滚
     *
     * @param planId 计划编号
     * @param users  用户列表
     * @param source 来源
     * @return 入班人数
     */
    private int joinPlan(Long planId, Collection<AdminUserRespDTO> users, Integer source) {
        if (CollUtil.isEmpty(users)) {
            return 0;
        }
        // 1.1 校验计划进行中
        LmsPlanDO plan = planService.validatePlanExists(planId);
        if (ObjUtil.notEqual(plan.getStatus(), LmsPlanStatusEnum.PUBLISHED.getStatus())) {
            throw exception(PLAN_STATUS_NOT_PUBLISHED);
        }
        // 1.2 过滤出需要入班的学员：未入班或已退班
        List<LmsPlanUserDO> existsList = planUserMapper.selectListByPlanIdAndUserIds(plan.getId(),
                convertSet(users, AdminUserRespDTO::getId));
        Map<Long, LmsPlanUserDO> existsMap = convertMap(existsList, LmsPlanUserDO::getUserId);
        List<AdminUserRespDTO> joinUsers = filterList(users, user -> {
            LmsPlanUserDO exists = existsMap.get(user.getId());
            return exists == null || LmsPlanUserStatusEnum.QUIT.getStatus().equals(exists.getStatus());
        });
        if (CollUtil.isEmpty(joinUsers)) {
            return 0;
        }

        // 2. 展开选课
        Map<Long, Long> userDeptMap = convertMap(joinUsers, AdminUserRespDTO::getId,
                user -> ObjUtil.defaultIfNull(user.getDeptId(), 0L));
        List<LmsPlanCourseDO> planCourses = planService.getPlanCourseListByPlanIds(Collections.singleton(plan.getId()));
        enrollmentService.createPlanEnrollments(plan, planCourses, userDeptMap);

        // 3. 写入名单，已退班的原行复活
        LocalDateTime now = LocalDateTime.now();
        List<LmsPlanUserDO> createList = new ArrayList<>();
        List<Long> rejoinUserIds = new ArrayList<>();
        joinUsers.forEach(user -> {
            LmsPlanUserDO planUser = new LmsPlanUserDO().setDeptId(userDeptMap.get(user.getId())).setSource(source)
                    .setStatus(LmsPlanUserStatusEnum.TRAINING.getStatus()).setEnrollTime(now);
            LmsPlanUserDO exists = existsMap.get(user.getId());
            if (exists == null) {
                planUser.setPlanId(plan.getId()).setUserId(user.getId());
                createList.add(planUser);
                return;
            }
            int updateCount = planUserMapper.updateRejoinByIdAndQuit(exists.getId(), planUser);
            if (updateCount == 0) {
                throw exception(PLAN_USER_ALREADY_JOINED);
            }
            rejoinUserIds.add(user.getId());
        });
        if (CollUtil.isNotEmpty(createList)) {
            planUserMapper.insertBatch(createList);
        }

        // 4. 占用名额
        planService.updatePlanEnrolledCountIncr(plan.getId(), joinUsers.size());

        // 5. 复活的学员可能已完成全部课程，重算结业
        if (CollUtil.isNotEmpty(rejoinUserIds)) {
            List<LmsPlanUserDO> rejoinPlanUsers = planUserMapper.selectListByPlanIdAndUserIds(plan.getId(), rejoinUserIds);
            settlePlanUserList(plan, rejoinPlanUsers, false);
        }
        return joinUsers.size();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Integer assignPlanUsers(LmsPlanUserAssignReqVO assignReqVO) {
        // 1.1 校验计划进行中
        LmsPlanDO plan = planService.validatePlanExists(assignReqVO.getPlanId());
        if (ObjUtil.notEqual(plan.getStatus(), LmsPlanStatusEnum.PUBLISHED.getStatus())) {
            throw exception(PLAN_STATUS_NOT_PUBLISHED);
        }
        // 1.2 校验学员
        adminUserApi.validateUserList(assignReqVO.getUserIds());
        List<AdminUserRespDTO> users = adminUserApi.getUserList(assignReqVO.getUserIds());

        // 2. 入班
        return joinPlan(plan.getId(), users, LmsPlanUserSourceEnum.ASSIGN.getSource());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void quitPlanUser(LmsPlanUserQuitReqVO quitReqVO) {
        // 1. 校验学员存在
        LmsPlanUserDO planUser = planUserMapper.selectById(quitReqVO.getId());
        if (planUser == null) {
            throw exception(PLAN_USER_NOT_EXISTS);
        }

        // 2. 退班
        quitPlanUser0(planUser, quitReqVO.getReason());
    }

    /**
     * 退班：先退未完成的计划选课，再更新学员状态，最后释放名额
     *
     * @param planUser 计划学员
     * @param reason   退班原因
     */
    private void quitPlanUser0(LmsPlanUserDO planUser, String reason) {
        // 1.1 校验在训
        if (ObjUtil.notEqual(planUser.getStatus(), LmsPlanUserStatusEnum.TRAINING.getStatus())) {
            throw exception(PLAN_USER_CANNOT_QUIT);
        }
        // 1.2 校验计划存在
        planService.validatePlanExists(planUser.getPlanId());

        // 2.1 退未完成的计划选课
        enrollmentService.withdrawPlanEnrollments(planUser.getPlanId(), planUser.getUserId());
        // 2.2 更新为已退班；按原状态更新，避免重复退班
        LmsPlanUserDO updateObj = new LmsPlanUserDO().setStatus(LmsPlanUserStatusEnum.QUIT.getStatus())
                .setQuitTime(LocalDateTime.now()).setQuitReason(reason);
        int updateCount = planUserMapper.updateByIdAndStatus(planUser.getId(), planUser.getStatus(), updateObj);
        if (updateCount == 0) {
            throw exception(PLAN_USER_CANNOT_QUIT);
        }
        // 2.3 释放名额
        planService.updatePlanEnrolledCountDecr(planUser.getPlanId(), 1);
    }

    @Override
    public Integer urgePlanUsers(LmsPlanUserUrgeReqVO urgeReqVO) {
        // 1.1 校验计划进行中，且站内信模板可用
        LmsPlanDO plan = planService.validatePlanExists(urgeReqVO.getPlanId());
        if (ObjUtil.notEqual(plan.getStatus(), LmsPlanStatusEnum.PUBLISHED.getStatus())) {
            throw exception(PLAN_STATUS_NOT_PUBLISHED);
        }
        notifyMessageSendApi.validateNotifyTemplateEnabled(LmsNotifyTemplateConstants.PLAN_URGE);
        // 1.2 查询在训学员
        List<LmsPlanUserDO> planUsers = getTrainingPlanUserList(plan.getId());
        if (CollUtil.isNotEmpty(urgeReqVO.getUserIds())) {
            planUsers = filterList(planUsers, planUser -> urgeReqVO.getUserIds().contains(planUser.getUserId()));
        }
        if (CollUtil.isEmpty(planUsers)) {
            throw exception(PLAN_USER_NOT_EXISTS);
        }

        // 2. 逐个催学；先更新催学时间再发送，避免并发重复催学
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime minRemindTime = now.minus(URGE_INTERVAL);
        int successCount = 0;
        int failureCount = 0;
        for (LmsPlanUserDO planUser : planUsers) {
            int updateCount = planUserMapper.updateLastRemindTimeByIdAndLastRemindTimeLe(planUser.getId(), now, minRemindTime);
            if (updateCount == 0) {
                continue;
            }
            if (sendUrgeMessage(plan, planUser)) {
                successCount++;
                continue;
            }
            // 发送失败时，恢复原催学时间，不占用催学间隔
            planUserMapper.updateLastRemindTimeById(planUser.getId(), planUser.getLastRemindTime());
            failureCount++;
        }

        // 3. 没有发送成功的学员时，提示具体原因
        if (successCount == 0) {
            throw exception(failureCount > 0 ? PLAN_USER_URGE_FAILED : PLAN_USER_REMIND_TOO_OFTEN);
        }
        return successCount;
    }

    /**
     * 发送催学站内信；单个学员发送失败，不影响其他学员
     *
     * @param plan     培训计划
     * @param planUser 计划学员
     * @return 是否发送成功
     */
    private boolean sendUrgeMessage(LmsPlanDO plan, LmsPlanUserDO planUser) {
        try {
            Long messageId = notifyMessageSendApi.sendSingleMessageToAdmin(new NotifySendSingleToUserReqDTO()
                    .setUserId(planUser.getUserId()).setTemplateCode(LmsNotifyTemplateConstants.PLAN_URGE)
                    .setTemplateParams(MapUtil.<String, Object>builder("planName", plan.getName())
                            .put("progress", planUser.getProgress())
                            .put("endTime", LocalDateTimeUtil.formatNormal(plan.getEndTime())).build()));
            return messageId != null; // 模板停用时，不会发送，返回的编号为空
        } catch (Exception ex) {
            log.error("[sendUrgeMessage][计划({}) 学员({}) 发送催学站内信失败]", plan.getId(), planUser.getUserId(), ex);
            return false;
        }
    }

    @Override
    public void sendPlanPublishNotice(LmsPlanDO plan) {
        List<LmsPlanUserDO> planUsers = getTrainingPlanUserList(plan.getId());
        if (CollUtil.isEmpty(planUsers)) {
            return;
        }
        sendPlanNotice(plan, planUsers, LmsNotifyTemplateConstants.PLAN_PUBLISH);
    }

    @Override
    public void sendPlanStartRemindNotice(LmsPlanDO plan) {
        List<LmsPlanUserDO> planUsers = getTrainingPlanUserList(plan.getId());
        if (CollUtil.isEmpty(planUsers)) {
            return;
        }
        sendPlanNotice(plan, planUsers, LmsNotifyTemplateConstants.PLAN_START_REMIND);
    }

    /**
     * 逐个向学员发送计划站内信；单个学员发送失败，不影响其他学员
     *
     * @param plan         培训计划
     * @param planUsers    计划学员列表
     * @param templateCode 站内信模板编码
     */
    private void sendPlanNotice(LmsPlanDO plan, List<LmsPlanUserDO> planUsers, String templateCode) {
        Map<String, Object> templateParams = MapUtil.<String, Object>builder("planName", plan.getName())
                .put("startTime", LocalDateTimeUtil.formatNormal(plan.getStartTime())).build();
        for (LmsPlanUserDO planUser : planUsers) {
            try {
                notifyMessageSendApi.sendSingleMessageToAdmin(new NotifySendSingleToUserReqDTO()
                        .setUserId(planUser.getUserId()).setTemplateCode(templateCode).setTemplateParams(templateParams));
            } catch (Exception ex) {
                log.error("[sendPlanNotice][计划({}) 学员({}) 发送站内信({})失败]", plan.getId(), planUser.getUserId(), templateCode, ex);
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void enrollPlan(Long planId, Long userId) {
        // 1.1 校验计划开放报名、未截止且在人群范围内
        LmsPlanDO plan = planService.getPlan(planId);
        LocalDateTime now = LocalDateTime.now();
        if (!isOpenForEnroll(plan, now)) {
            throw exception(PORTAL_PLAN_NOT_OPEN);
        }
        // 报名截止时间为空时取结束时间；不允许延迟报名时，最晚截止到开班时间
        LocalDateTime enrollDeadline = ObjUtil.defaultIfNull(plan.getEnrollEndTime(), plan.getEndTime());
        if (Boolean.FALSE.equals(plan.getAllowLateEnroll()) && plan.getStartTime() != null
                && plan.getStartTime().isBefore(enrollDeadline)) {
            enrollDeadline = plan.getStartTime();
        }
        if (now.isAfter(enrollDeadline)) {
            throw exception(PORTAL_PLAN_ENROLL_ENDED);
        }
        AdminUserRespDTO user = adminUserApi.validateUser(userId);
        Set<Long> userDeptIds = getUserDeptIds(user);
        if (!isInScope(plan, user, userDeptIds)) {
            throw exception(PORTAL_PLAN_OUT_OF_SCOPE);
        }

        // 2. 入班；已在班或已结业的不允许重复报名
        if (joinPlan(planId, Collections.singleton(user), LmsPlanUserSourceEnum.SELF.getSource()) == 0) {
            throw exception(PLAN_USER_ALREADY_JOINED);
        }
    }

    /**
     * 判断计划是否开放自主报名：进行中、允许自主报名，且未到结束时间
     *
     * @param plan 培训计划，允许为空
     * @param now  当前时间
     * @return 是否开放自主报名
     */
    private static boolean isOpenForEnroll(LmsPlanDO plan, LocalDateTime now) {
        return plan != null && LmsPlanStatusEnum.PUBLISHED.getStatus().equals(plan.getStatus())
                && LmsPlanJoinModeEnum.SELF_ENROLL_MODES.contains(plan.getJoinMode())
                && LocalDateTimeUtils.isAfterOrEqual(plan.getEndTime(), now);
    }

    /**
     * 查询用户所在部门及其全部上级部门的编号
     *
     * @param user 用户
     * @return 部门编号列表；用户没有部门时为空
     */
    private Set<Long> getUserDeptIds(AdminUserRespDTO user) {
        if (user.getDeptId() == null) {
            return Collections.emptySet();
        }
        List<DeptRespDTO> parentDepts = deptApi.getParentDeptList(user.getDeptId());
        Set<Long> deptIds = convertSet(parentDepts, DeptRespDTO::getId);
        deptIds.add(user.getDeptId());
        return deptIds;
    }

    /**
     * 判断用户是否在计划的人群范围内；指定人员的计划只能由管理员指派，返回 false
     *
     * @param plan        培训计划
     * @param user        用户
     * @param userDeptIds 用户所在部门及其全部上级部门的编号
     * @return 是否在人群范围内
     */
    private static boolean isInScope(LmsPlanDO plan, AdminUserRespDTO user, Set<Long> userDeptIds) {
        if (LmsPlanScopeTypeEnum.ALL.getType().equals(plan.getScopeType())) {
            return true;
        }
        if (LmsPlanScopeTypeEnum.DEPT.getType().equals(plan.getScopeType())) {
            return CollUtil.containsAny(plan.getScopeIds(), userDeptIds);
        }
        return LmsPlanScopeTypeEnum.POST.getType().equals(plan.getScopeType())
                && CollUtil.containsAny(plan.getScopeIds(), user.getPostIds());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void quitPlan(Long planId, Long userId) {
        // 1. 校验自主报名且在训，计划进行中
        LmsPlanUserDO planUser = planUserMapper.selectByPlanIdAndUserId(planId, userId);
        if (planUser == null) {
            throw exception(PLAN_USER_NOT_EXISTS);
        }
        LmsPlanDO plan = planService.getPlan(planId);
        if (ObjUtil.notEqual(planUser.getSource(), LmsPlanUserSourceEnum.SELF.getSource())
                || ObjUtil.notEqual(planUser.getStatus(), LmsPlanUserStatusEnum.TRAINING.getStatus())
                || plan == null || ObjUtil.notEqual(plan.getStatus(), LmsPlanStatusEnum.PUBLISHED.getStatus())) {
            throw exception(PORTAL_PLAN_CANNOT_QUIT);
        }

        // 2. 退班
        quitPlanUser0(planUser, "学员自助退班");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void recalculatePlanUser(Long planId, Long userId) {
        // 1.1 只处理进行中的计划
        LmsPlanDO plan = planService.getPlan(planId);
        if (plan == null || ObjUtil.notEqual(plan.getStatus(), LmsPlanStatusEnum.PUBLISHED.getStatus())) {
            return;
        }
        // 1.2 只处理在训学员
        LmsPlanUserDO planUser = planUserMapper.selectByPlanIdAndUserId(planId, userId);
        if (planUser == null || ObjUtil.notEqual(planUser.getStatus(), LmsPlanUserStatusEnum.TRAINING.getStatus())) {
            return;
        }

        // 2. 重算结业
        settlePlanUserList(plan, Collections.singletonList(planUser), false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void recalculatePlan(Long planId) {
        LmsPlanDO plan = planService.getPlan(planId);
        if (plan == null || ObjUtil.notEqual(plan.getStatus(), LmsPlanStatusEnum.PUBLISHED.getStatus())) {
            return;
        }
        settleTrainingPlanUsers(plan, false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void settlePlanUsers(LmsPlanDO plan) {
        settleTrainingPlanUsers(plan, true);
    }

    /**
     * 查询计划的全部在训学员，并判定结业情况
     *
     * @param plan 培训计划
     * @param last 是否终态结算；是则未达标的置为未结业
     */
    private void settleTrainingPlanUsers(LmsPlanDO plan, boolean last) {
        List<LmsPlanUserDO> planUsers = planUserMapper.selectListByPlanIdAndStatus(plan.getId(),
                LmsPlanUserStatusEnum.TRAINING.getStatus());
        settlePlanUserList(plan, planUsers, last);
    }

    /**
     * 批量判定学员的结业情况；计划课程与排课只查询一次，选课与考勤按批查询，避免逐个学员查询
     *
     * @param plan      培训计划
     * @param planUsers 在训学员
     * @param last      是否终态结算；是则未达标的置为未结业
     */
    private void settlePlanUserList(LmsPlanDO plan, List<LmsPlanUserDO> planUsers, boolean last) {
        if (CollUtil.isEmpty(planUsers)) {
            return;
        }
        // 1. 查询必修课程、未取消的必到场次
        List<LmsPlanCourseDO> planCourses = planService.getPlanCourseListByPlanIds(Collections.singleton(plan.getId()));
        List<LmsPlanCourseDO> requiredCourses = filterList(planCourses, planCourse -> Boolean.TRUE.equals(planCourse.getRequired()));
        List<LmsPlanScheduleDO> schedules = scheduleService.getScheduleListByPlanIds(Collections.singleton(plan.getId()));
        List<LmsPlanScheduleDO> requiredSchedules = filterList(schedules, schedule -> Boolean.TRUE.equals(schedule.getRequired())
                && LmsPlanScheduleStatusEnum.NORMAL.getStatus().equals(schedule.getStatus()));

        // 2. 分批查询学员的选课与考勤，判定结业
        CollUtil.split(planUsers, BATCH_SIZE).forEach(list -> {
            Set<Long> userIds = convertSet(list, LmsPlanUserDO::getUserId);
            List<LmsEnrollmentDO> enrollments = enrollmentService.getEnrollmentListByPlanIdAndUserIds(plan.getId(), userIds);
            Map<Long, List<LmsEnrollmentDO>> enrollmentMap = convertMultiMap(enrollments, LmsEnrollmentDO::getUserId);
            List<LmsPlanAttendanceDO> attendances = attendanceService.getAttendanceListByPlanIdAndUserIds(plan.getId(), userIds);
            Map<Long, Set<Long>> passedScheduleIdMap = convertMultiMap2(
                    filterList(attendances, attendance -> LmsAttendanceStatusEnum.isPassed(attendance.getStatus())),
                    LmsPlanAttendanceDO::getUserId, LmsPlanAttendanceDO::getScheduleId);
            List<LmsPlanUserDO> updateList = new ArrayList<>(list.size());
            list.forEach(planUser -> updateList.add(buildSettledPlanUser(planUser, requiredCourses, requiredSchedules,
                    enrollmentMap.getOrDefault(planUser.getUserId(), Collections.emptyList()),
                    passedScheduleIdMap.getOrDefault(planUser.getUserId(), Collections.emptySet()), last)));
            planUserMapper.updateBatch(updateList);

            // 3. 结业后，颁发计划证书
            updateList.forEach(planUser -> {
                if (LmsPlanUserStatusEnum.PASSED.getStatus().equals(planUser.getStatus())) {
                    certificateService.issuePlanCertificate(planUser.getId());
                }
            });
        });
    }

    /**
     * 构建单个学员的结业判定结果
     *
     * @param planUser          在训学员
     * @param requiredCourses   必修课程
     * @param requiredSchedules 未取消的必到场次
     * @param enrollments       学员在计划内的选课
     * @param passedScheduleIds 学员已到场的排课编号
     * @param last              是否终态结算
     * @return 更新对象
     */
    private static LmsPlanUserDO buildSettledPlanUser(LmsPlanUserDO planUser, List<LmsPlanCourseDO> requiredCourses,
                                                      List<LmsPlanScheduleDO> requiredSchedules, List<LmsEnrollmentDO> enrollments,
                                                      Set<Long> passedScheduleIds, boolean last) {
        // 1.1 统计必修课程
        Map<Long, LmsEnrollmentDO> enrollmentMap = convertMap(enrollments, LmsEnrollmentDO::getCourseId);
        BigDecimal courseProgress = BigDecimal.ZERO;
        int finishedCourseCount = 0;
        for (LmsPlanCourseDO planCourse : requiredCourses) {
            LmsEnrollmentDO enrollment = enrollmentMap.get(planCourse.getCourseId());
            if (enrollment == null || LmsEnrollmentStatusEnum.WITHDRAWN.getStatus().equals(enrollment.getStatus())) {
                continue;
            }
            courseProgress = courseProgress.add(ObjUtil.defaultIfNull(enrollment.getProgress(), BigDecimal.ZERO));
            if (LmsEnrollmentStatusEnum.FINISHED.getStatus().equals(enrollment.getStatus())) {
                finishedCourseCount++;
            }
        }
        // 1.2 统计必到场次
        int attendedCount = filterList(requiredSchedules, schedule -> passedScheduleIds.contains(schedule.getId())).size();
        // 1.3 判断是否达到结业条件；没有必修课程和必到场次时，不放行结业
        boolean hasCondition = CollUtil.isNotEmpty(requiredCourses) || CollUtil.isNotEmpty(requiredSchedules);
        boolean passed = hasCondition && finishedCourseCount == requiredCourses.size()
                && attendedCount == requiredSchedules.size();

        // 2. 构建更新对象；状态没有变化时不更新，避免覆盖并发修改的状态
        LmsPlanUserDO updateObj = new LmsPlanUserDO().setId(planUser.getId())
                .setProgress(getProgress(passed, courseProgress, requiredCourses.size(), attendedCount, requiredSchedules.size()));
        if (passed) {
            updateObj.setStatus(LmsPlanUserStatusEnum.PASSED.getStatus()).setFinishTime(LocalDateTime.now());
        } else if (last) {
            updateObj.setStatus(LmsPlanUserStatusEnum.FAILED.getStatus());
        }
        return updateObj;
    }

    /**
     * 计算学员的结业进度，向下取整；避免未结业时显示 100
     *
     * @param passed         是否已达到结业条件
     * @param courseProgress 必修课程的进度之和
     * @param courseCount    必修课程数
     * @param attendedCount  已到场的必到场次数
     * @param scheduleCount  必到场次数
     * @return 进度，0 到 100
     */
    private static int getProgress(boolean passed, BigDecimal courseProgress, int courseCount, int attendedCount, int scheduleCount) {
        if (passed) {
            return 100;
        }
        // 必修进度取必修课程的平均进度；没有必修课程时，取必到场次的到场比例
        int progress = 0;
        if (courseCount > 0) {
            progress = courseProgress.divide(BigDecimal.valueOf(courseCount), 0, RoundingMode.DOWN).intValue();
        } else if (scheduleCount > 0) {
            progress = attendedCount * 100 / scheduleCount;
        }
        return Math.min(progress, 99); // 必修课程已完成，但必到场次未全部到场时，最高显示 99
    }

    @Override
    public LmsPlanUserDO getPlanUserByPlanIdAndUserId(Long planId, Long userId) {
        return planUserMapper.selectByPlanIdAndUserId(planId, userId);
    }

    @Override
    public LmsPlanUserDO getPlanUser(Long id) {
        return planUserMapper.selectById(id);
    }

    @Override
    public List<LmsPlanUserDO> getTrainingPlanUserList(Long planId) {
        return planUserMapper.selectListByPlanIdAndStatus(planId, LmsPlanUserStatusEnum.TRAINING.getStatus());
    }

    @Override
    public List<LmsPlanUserDO> getPlanUserListByPlanIdAndStatus(Long planId, Integer status) {
        return planUserMapper.selectListByPlanIdAndStatus(planId, status);
    }

    @Override
    public List<LmsPlanUserDO> getPlanUserListByPlanIdAndUserIds(Long planId, Collection<Long> userIds) {
        if (CollUtil.isEmpty(userIds)) {
            return Collections.emptyList();
        }
        return planUserMapper.selectListByPlanIdAndUserIds(planId, userIds);
    }

    @Override
    public PageResult<LmsPlanUserDO> getPlanUserPage(LmsPlanUserPageReqVO pageReqVO) {
        // 1.1 校验计划存在
        planService.validatePlanExists(pageReqVO.getPlanId());
        // 1.2 按昵称过滤学员
        Set<Long> userIds = null;
        if (StrUtil.isNotBlank(pageReqVO.getNickname())) {
            List<AdminUserRespDTO> users = adminUserApi.getUserListByNickname(pageReqVO.getNickname());
            if (CollUtil.isEmpty(users)) {
                return PageResult.empty();
            }
            userIds = convertSet(users, AdminUserRespDTO::getId);
        }
        // 1.3 按部门过滤学员，包含子部门
        Set<Long> deptIds = null;
        if (pageReqVO.getDeptId() != null) {
            List<DeptRespDTO> childDepts = deptApi.getChildDeptList(pageReqVO.getDeptId());
            deptIds = convertSet(childDepts, DeptRespDTO::getId);
            deptIds.add(pageReqVO.getDeptId());
        }

        // 2. 查询计划学员分页
        return planUserMapper.selectPage(pageReqVO, userIds, deptIds);
    }

    @Override
    public PageResult<LmsPlanUserDO> getAttendancePlanUserPage(PageParam pageParam, Long planId, Long scheduleId,
                                                               Integer attendanceStatus, Collection<Integer> statuses) {
        return planUserMapper.selectPageByPlanIdAndScheduleIdAndStatuses(pageParam, planId, scheduleId, attendanceStatus, statuses);
    }

    @Override
    public PageResult<LmsPlanUserDO> getMyPlanUserPage(LmsPortalPlanPageReqVO pageReqVO, Long userId) {
        return planUserMapper.selectPageByUserIdAndStatuses(pageReqVO, userId, LmsPlanUserStatusEnum.ACTIVE_STATUSES);
    }

    @Override
    public PageResult<LmsPlanDO> getCatalogPlanPage(LmsPortalPlanCatalogPageReqVO pageReqVO, Long userId) {
        // 1. 过滤出范围内的计划
        LocalDateTime now = LocalDateTime.now();
        AdminUserRespDTO user = adminUserApi.validateUser(userId);
        Set<Long> userDeptIds = getUserDeptIds(user);
        List<LmsPlanDO> plans = planService.getCatalogPlanList(now);
        Set<Long> planIds = convertSet(plans, LmsPlanDO::getId, plan -> isInScope(plan, user, userDeptIds));

        // 2. 查询分页
        return planService.getCatalogPlanPage(pageReqVO, planIds, now);
    }

    @Override
    public List<LmsPlanDO> searchCatalogPlanList(String keyword, Long userId, int limit) {
        // 1. 过滤出范围内、且名称或说明命中关键词的计划
        LocalDateTime now = LocalDateTime.now();
        AdminUserRespDTO user = adminUserApi.validateUser(userId);
        Set<Long> userDeptIds = getUserDeptIds(user);
        List<LmsPlanDO> plans = filterList(planService.getCatalogPlanList(now),
                plan -> (StrUtil.containsIgnoreCase(plan.getName(), keyword) || StrUtil.containsIgnoreCase(plan.getDescription(), keyword))
                        && isInScope(plan, user, userDeptIds));

        // 2. 排序并截取，与可报名计划分页的顺序一致
        return plans.stream()
                .sorted(Comparator.comparing(LmsPlanDO::getStartTime, Comparator.nullsFirst(Comparator.naturalOrder()))
                        .thenComparing(LmsPlanDO::getId, Comparator.reverseOrder()))
                .limit(limit)
                .collect(Collectors.toList());
    }

    @Override
    public LmsPlanDO validateCatalogPlan(Long planId, Long userId) {
        LmsPlanDO plan = planService.getPlan(planId);
        if (!isOpenForEnroll(plan, LocalDateTime.now())) {
            throw exception(PORTAL_PLAN_NOT_OPEN);
        }
        AdminUserRespDTO user = adminUserApi.validateUser(userId);
        Set<Long> userDeptIds = getUserDeptIds(user);
        if (!isInScope(plan, user, userDeptIds)) {
            throw exception(PORTAL_PLAN_OUT_OF_SCOPE);
        }
        return plan;
    }

    @Override
    public List<LmsPlanUserDO> getPlanUserListByUserIdAndPlanIds(Long userId, Collection<Long> planIds) {
        if (CollUtil.isEmpty(planIds)) {
            return Collections.emptyList();
        }
        return planUserMapper.selectListByUserIdAndPlanIds(userId, planIds);
    }

    @Override
    public Long getPlanUserCountByPlanIdsAndStatuses(Collection<Long> planIds, Collection<Integer> statuses) {
        return CollUtil.isEmpty(planIds) ? 0L : planUserMapper.selectCountByPlanIdsAndStatuses(planIds, statuses);
    }

    @Override
    public List<LmsPlanUserDO> getActivePlanUserListByUserId(Long userId) {
        return planUserMapper.selectListByUserIdAndStatuses(userId, LmsPlanUserStatusEnum.ACTIVE_STATUSES);
    }

    @Override
    public List<LmsPlanUserDO> getActivePlanUserListByPlanId(Long planId) {
        return planUserMapper.selectListByPlanIdAndStatuses(planId, LmsPlanUserStatusEnum.ACTIVE_STATUSES);
    }

    @Override
    public LmsPlanUserDO validateActivePlanUser(Long planId, Long userId) {
        LmsPlanUserDO planUser = planUserMapper.selectByPlanIdAndUserId(planId, userId);
        if (planUser == null || !LmsPlanUserStatusEnum.ACTIVE_STATUSES.contains(planUser.getStatus())) {
            throw exception(PLAN_DISCUSSION_NO_ACCESS);
        }
        return planUser;
    }

}
