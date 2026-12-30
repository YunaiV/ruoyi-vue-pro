package cn.iocoder.yudao.module.lms.service.plan;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.object.ObjectUtils;
import cn.iocoder.yudao.framework.mybatis.core.util.JdbcUtils;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.course.LmsPlanCourseSaveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.plan.LmsPlanPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.plan.LmsPlanSaveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.catalog.LmsPortalPlanCatalogPageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanScheduleDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanUserDO;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanCourseMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanMapper;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanJoinModeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScheduleStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanTrainModeEnum;
import cn.iocoder.yudao.module.lms.service.certificate.LmsCertificateTemplateService;
import cn.iocoder.yudao.module.lms.service.course.LmsCategoryService;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import cn.iocoder.yudao.module.lms.service.study.LmsEnrollmentService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.anyMatch;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.diffList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;

/**
 * LMS 培训计划 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class LmsPlanServiceImpl implements LmsPlanService {

    /**
     * 复制计划时，名称的后缀
     */
    private static final String COPY_NAME_SUFFIX = "-副本";

    @Resource
    private LmsPlanMapper planMapper;
    @Resource
    private LmsPlanCourseMapper planCourseMapper;

    @Resource
    private LmsCategoryService categoryService;
    @Resource
    private LmsCourseService courseService;
    @Resource
    private LmsCertificateTemplateService certificateTemplateService;
    @Resource
    private LmsPlanUserService planUserService;
    @Resource
    private LmsPlanScheduleService scheduleService;
    @Resource
    private LmsEnrollmentService enrollmentService;

    @Resource
    private AdminUserApi adminUserApi;

    @Override
    public Long createPlan(LmsPlanSaveReqVO createReqVO, Long userId) {
        // 1. 校验计划信息
        validatePlanForSave(createReqVO);

        // 2. 插入草稿；归属部门取负责人的部门
        LmsPlanDO plan = BeanUtils.toBean(createReqVO, LmsPlanDO.class)
                .setStatus(LmsPlanStatusEnum.DRAFT.getStatus()).setEnrolledCount(0).setRemindSent(false)
                .setTrainMode(ObjUtil.defaultIfNull(createReqVO.getTrainMode(), LmsPlanTrainModeEnum.ONLINE.getMode()))
                .setNoticeTime(StrUtil.isBlank(createReqVO.getNotice()) ? null : LocalDateTime.now())
                .setAllowLateEnroll(ObjUtil.defaultIfNull(createReqVO.getAllowLateEnroll(), Boolean.TRUE))
                .setAssistantUserIds(CollUtil.distinct(CollUtil.emptyIfNull(createReqVO.getAssistantUserIds())));
        fillOwner(plan, ObjUtil.defaultIfNull(createReqVO.getOwnerUserId(), userId));
        planMapper.insert(plan);
        return plan.getId();
    }

    /**
     * 填充计划的负责人，以及负责人的部门
     *
     * @param plan        培训计划
     * @param ownerUserId 负责人用户编号
     */
    private void fillOwner(LmsPlanDO plan, Long ownerUserId) {
        AdminUserRespDTO owner = adminUserApi.validateUser(ownerUserId);
        plan.setOwnerUserId(ownerUserId).setDeptId(ObjUtil.defaultIfNull(owner.getDeptId(), 0L));
    }

    @VisibleForTesting
    void validatePlanForSave(LmsPlanSaveReqVO reqVO) {
        // 1. 校验分类
        if (reqVO.getCategoryId() != null && reqVO.getCategoryId() > 0) {
            categoryService.validateCategoryEnabled(reqVO.getCategoryId());
        }
        // 2. 校验证书模板
        certificateTemplateService.validateCertificateTemplate(reqVO.getCertificateTemplateId());
        // 3. 校验协作者/助教
        if (CollUtil.isNotEmpty(reqVO.getAssistantUserIds())) {
            adminUserApi.validateUserList(reqVO.getAssistantUserIds());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updatePlan(LmsPlanSaveReqVO updateReqVO) {
        // 1.1 校验存在与状态
        LmsPlanDO plan = validatePlanExists(updateReqVO.getId());
        boolean draft = LmsPlanStatusEnum.DRAFT.getStatus().equals(plan.getStatus());
        if (!draft && ObjUtil.notEqual(plan.getStatus(), LmsPlanStatusEnum.PUBLISHED.getStatus())) {
            throw exception(PLAN_STATUS_CANNOT_UPDATE);
        }
        // 1.2 校验计划信息；发布后锁定影响名单与结业判定的字段
        validatePlanForSave(updateReqVO);
        if (!draft) {
            validateLockedFields(plan, updateReqVO);
            if (updateReqVO.getMaxCount() > 0 && updateReqVO.getMaxCount() < plan.getEnrolledCount()) {
                throw exception(PLAN_MAX_COUNT_LESS_THAN_ENROLLED);
            }
        }

        // 2. 更新计划；按原状态更新，避免覆盖并发发布、结束的计划
        LmsPlanDO updateObj = BeanUtils.toBean(updateReqVO, LmsPlanDO.class)
                .setContent(StrUtil.nullToEmpty(updateReqVO.getContent()))
                .setNotice(StrUtil.nullToEmpty(updateReqVO.getNotice()))
                .setScopeIds(CollUtil.emptyIfNull(updateReqVO.getScopeIds())) // 空集合才会更新，用于清空原人群范围
                .setAllowLateEnroll(ObjUtil.defaultIfNull(updateReqVO.getAllowLateEnroll(), Boolean.TRUE))
                .setAssistantUserIds(CollUtil.distinct(CollUtil.emptyIfNull(updateReqVO.getAssistantUserIds()))); // 空集合用于清空原协作者/助教
        if (ObjUtil.notEqual(StrUtil.nullToEmpty(plan.getNotice()), updateObj.getNotice())) {
            updateObj.setNoticeTime(LocalDateTime.now());
        }
        if (updateReqVO.getOwnerUserId() != null) {
            fillOwner(updateObj, updateReqVO.getOwnerUserId());
        }
        int updateCount = planMapper.updateForSave(updateObj, plan.getStatus());
        if (updateCount == 0) {
            throw exception(PLAN_CHANGED);
        }

        // 3. 进行中的计划延长结束时间时，同步没有单独截止时间的课程的选课截止时间
        if (draft || plan.getEndTime().isEqual(updateReqVO.getEndTime())) {
            return;
        }
        List<LmsPlanCourseDO> planCourses = planCourseMapper.selectListByPlanId(plan.getId());
        for (LmsPlanCourseDO planCourse : planCourses) {
            if (planCourse.getDeadlineTime() == null) {
                enrollmentService.updateEnrollmentListDeadlineByPlanIdAndCourseId(plan.getId(), planCourse.getCourseId(), updateReqVO.getEndTime());
            }
        }
    }

    @VisibleForTesting
    void validateLockedFields(LmsPlanDO plan, LmsPlanSaveReqVO reqVO) {
        // 结束时间只允许延长，不允许缩短
        if (!plan.getStartTime().isEqual(reqVO.getStartTime())
                || reqVO.getEndTime().isBefore(plan.getEndTime())
                || ObjUtil.notEqual(plan.getJoinMode(), reqVO.getJoinMode())
                || ObjUtil.notEqual(plan.getScopeType(), reqVO.getScopeType())
                || !CollUtil.isEqualList(CollUtil.emptyIfNull(plan.getScopeIds()), CollUtil.emptyIfNull(reqVO.getScopeIds()))
                || ObjUtil.notEqual(plan.getEnforceCourseOrder(), reqVO.getEnforceCourseOrder())
                || ObjUtil.notEqual(plan.getCertificateTemplateId(), reqVO.getCertificateTemplateId())
                || ObjUtil.notEqual(plan.getCertificateValidDays(), reqVO.getCertificateValidDays())) {
            throw exception(PLAN_LOCKED_FIELD);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void publishPlan(Long id) {
        // 1.1 校验存在与草稿状态
        LmsPlanDO plan = validatePlanExists(id);
        validatePlanDraft(plan);
        LocalDateTime now = LocalDateTime.now();
        if (LocalDateTimeUtils.isBeforeOrEqual(plan.getEndTime(), now)) {
            throw exception(PLAN_END_TIME_PASSED);
        }
        // 1.2 校验结业条件与证书模板
        List<LmsPlanCourseDO> planCourses = planCourseMapper.selectListByPlanId(id);
        List<LmsPlanScheduleDO> schedules = scheduleService.getScheduleListByPlanIds(Collections.singleton(id));
        schedules = filterList(schedules, schedule -> LmsPlanScheduleStatusEnum.NORMAL.getStatus().equals(schedule.getStatus()));
        if (!anyMatch(planCourses, planCourse -> Boolean.TRUE.equals(planCourse.getRequired()))
                && !anyMatch(schedules, schedule -> Boolean.TRUE.equals(schedule.getRequired()))) {
            throw exception(PLAN_PUBLISH_NO_FINISH_CONDITION);
        }
        certificateTemplateService.validateCertificateTemplate(plan.getCertificateTemplateId());
        // 1.3 校验课程已发布
        Set<Long> courseIds = convertSet(planCourses, LmsPlanCourseDO::getCourseId);
        courseService.validateCourseList(courseIds);

        // 2. 更新为已发布；按草稿状态更新，避免重复发布
        LmsPlanDO updateObj = new LmsPlanDO().setStatus(LmsPlanStatusEnum.PUBLISHED.getStatus()).setPublishTime(now);
        int updateCount = planMapper.updateByIdAndStatus(id, LmsPlanStatusEnum.DRAFT.getStatus(), updateObj);
        if (updateCount == 0) {
            throw exception(PLAN_STATUS_NOT_DRAFT);
        }

        // 3.1 展开名单与选课
        LmsPlanDO publishedPlan = planMapper.selectById(id);
        planUserService.createPlanUsersForPublish(publishedPlan);
        // 3.2 提交后通知在训学员；发送失败不影响发布
        JdbcUtils.executeAfterCommit(() -> planUserService.sendPlanPublishNotice(publishedPlan));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void finishPlan(Long id) {
        // 校验存在
        LmsPlanDO plan = validatePlanExists(id);
        finishPlan0(plan);
    }

    /**
     * 结束进行中的计划：先结算在训学员，再更新为已结束
     *
     * 需要在事务中调用；最终按进行中状态更新，避免覆盖并发结束、取消的计划
     *
     * @param plan 培训计划
     */
    private void finishPlan0(LmsPlanDO plan) {
        // 1. 校验进行中
        if (ObjUtil.notEqual(plan.getStatus(), LmsPlanStatusEnum.PUBLISHED.getStatus())) {
            throw exception(PLAN_STATUS_NOT_PUBLISHED);
        }

        // 2. 结算在训学员
        planUserService.settlePlanUsers(plan);

        // 3. 更新为已结束
        LmsPlanDO updateObj = new LmsPlanDO().setStatus(LmsPlanStatusEnum.FINISHED.getStatus());
        int updateCount = planMapper.updateByIdAndStatus(plan.getId(), LmsPlanStatusEnum.PUBLISHED.getStatus(), updateObj);
        if (updateCount == 0) {
            throw exception(PLAN_STATUS_NOT_PUBLISHED);
        }
    }

    @Override
    public int finishExpiredPlans() {
        int count = 0;
        List<LmsPlanDO> plans = planMapper.selectListByStatusAndEndTimeLe(LmsPlanStatusEnum.PUBLISHED.getStatus(), LocalDateTime.now());
        for (LmsPlanDO plan : plans) {
            try {
                if (getSelf().finishExpiredPlan(plan.getId())) {
                    count++;
                }
            } catch (Exception ex) {
                // 单个计划失败不影响其他计划，下次执行时重试
                log.error("[finishExpiredPlans][培训计划({}) 结算失败]", plan.getId(), ex);
            }
        }
        return count;
    }

    /**
     * 结算单个到期计划，每个计划使用独立事务
     *
     * @param id 计划编号
     * @return 是否已结算；复查发现计划已结束、已取消或已延期时，不结算
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean finishExpiredPlan(Long id) {
        // 1. 重新查询计划，复查是否仍然到期；避免管理员刚延期、结束或取消的计划被误结算
        LmsPlanDO plan = planMapper.selectById(id);
        if (plan == null || ObjUtil.notEqual(plan.getStatus(), LmsPlanStatusEnum.PUBLISHED.getStatus())
                || LocalDateTimeUtils.afterNow(plan.getEndTime())) {
            return false;
        }

        // 2. 结束计划
        finishPlan0(plan);
        return true;
    }

    @Override
    public int sendStartRemindPlans() {
        int count = 0;
        LocalDateTime now = LocalDateTime.now();
        List<LmsPlanDO> plans = planMapper.selectListByStatusAndRemindSentAndStartTimeBetween(
                LmsPlanStatusEnum.PUBLISHED.getStatus(), Boolean.FALSE, now, now.plusDays(1));
        for (LmsPlanDO plan : plans) {
            try {
                // 先标记已提醒再发送，避免并发执行时重复提醒
                int updateCount = planMapper.updateRemindSentByIdAndRemindSent(plan.getId(), Boolean.FALSE, Boolean.TRUE);
                if (updateCount == 0) {
                    continue;
                }
                planUserService.sendPlanStartRemindNotice(plan);
                count++;
            } catch (Exception ex) {
                // 单个计划失败不影响其他计划
                log.error("[sendStartRemindPlans][培训计划({}) 发送开班提醒失败]", plan.getId(), ex);
            }
        }
        return count;
    }

    @Override
    public void cancelPlan(Long id) {
        // 1. 校验存在与状态
        LmsPlanDO plan = validatePlanExists(id);
        if (ObjectUtils.notEqualsAny(plan.getStatus(), LmsPlanStatusEnum.DRAFT.getStatus(),
                LmsPlanStatusEnum.PUBLISHED.getStatus())) {
            throw exception(PLAN_STATUS_CANNOT_CANCEL);
        }

        // 2. 更新为已取消；按原状态更新，避免覆盖并发发布、结束的计划
        LmsPlanDO updateObj = new LmsPlanDO().setStatus(LmsPlanStatusEnum.CANCELLED.getStatus());
        int updateCount = planMapper.updateByIdAndStatus(id, plan.getStatus(), updateObj);
        if (updateCount == 0) {
            throw exception(PLAN_CHANGED);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long copyPlan(Long id, Long userId) {
        // 1. 校验存在
        LmsPlanDO source = validatePlanExists(id);

        // 2. 复制基本信息为草稿；名称超长时截断，扣除后缀与省略号（StrUtil.maxLength 超长时追加 "..."）的长度
        int nameMaxLength = LmsPlanDO.NAME_MAX_LENGTH - COPY_NAME_SUFFIX.length() - "...".length();
        String name = StrUtil.maxLength(source.getName(), nameMaxLength) + COPY_NAME_SUFFIX;
        LmsPlanDO plan = BeanUtils.toBean(source, LmsPlanDO.class, item -> item.setId(null).setName(name)
                .setStatus(LmsPlanStatusEnum.DRAFT.getStatus()).setPublishTime(null).setEnrolledCount(0).setRemindSent(false)
                .setNotice(null).setNoticeTime(null).setSourcePlanId(source.getId()).clean());
        fillOwner(plan, userId);
        planMapper.insert(plan);

        // 3. 复制计划课程
        List<LmsPlanCourseDO> sourceCourses = planCourseMapper.selectListByPlanId(source.getId());
        if (CollUtil.isNotEmpty(sourceCourses)) {
            List<LmsPlanCourseDO> planCourses = BeanUtils.toBean(sourceCourses, LmsPlanCourseDO.class,
                    item -> item.setId(null).setPlanId(plan.getId()).clean());
            planCourseMapper.insertBatch(planCourses);
        }
        return plan.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deletePlan(Long id) {
        // 1. 校验草稿且没有学员
        LmsPlanDO plan = validatePlanExists(id);
        validatePlanDraft(plan);
        List<LmsPlanUserDO> planUsers = planUserService.getTrainingPlanUserList(id);
        if (CollUtil.isNotEmpty(planUsers)) {
            throw exception(PLAN_DELETE_HAS_USER);
        }

        // 2.1 删除计划；按草稿状态删除，避免删除并发发布的计划
        int deleteCount = planMapper.deleteByIdAndStatus(id, LmsPlanStatusEnum.DRAFT.getStatus());
        if (deleteCount == 0) {
            throw exception(PLAN_STATUS_NOT_DRAFT);
        }
        // 2.2 删除计划的课程、排课
        planCourseMapper.deleteListByPlanId(id);
        scheduleService.deleteScheduleListByPlanId(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updatePlanCourseList(LmsPlanCourseSaveReqVO updateReqVO) {
        // 1.1 校验存在与状态
        LmsPlanDO plan = validatePlanExists(updateReqVO.getPlanId());
        boolean published = LmsPlanStatusEnum.PUBLISHED.getStatus().equals(plan.getStatus());
        if (!published && ObjUtil.notEqual(plan.getStatus(), LmsPlanStatusEnum.DRAFT.getStatus())) {
            throw exception(PLAN_STATUS_CANNOT_UPDATE);
        }
        // 1.2 按课程对比新老列表，拆分出新增、更新、删除的课程；数组顺序即学习顺序
        List<LmsPlanCourseDO> oldCourses = planCourseMapper.selectListByPlanId(plan.getId());
        List<LmsPlanCourseDO> newCourses = new ArrayList<>(updateReqVO.getCourses().size());
        for (int i = 0; i < updateReqVO.getCourses().size(); i++) {
            LmsPlanCourseSaveReqVO.Course course = updateReqVO.getCourses().get(i);
            LmsPlanCourseDO planCourse = new LmsPlanCourseDO().setPlanId(plan.getId()).setCourseId(course.getCourseId())
                    .setRequired(course.getRequired()).setSort(i).setDeadlineTime(course.getDeadlineTime());
            newCourses.add(planCourse);
        }
        List<List<LmsPlanCourseDO>> diffList = diffList(oldCourses, newCourses, (oldVal, newVal) -> {
            boolean same = ObjUtil.equal(oldVal.getCourseId(), newVal.getCourseId());
            if (same) {
                newVal.setId(oldVal.getId()); // 更新时，需要使用老的编号
            }
            return same;
        });
        List<LmsPlanCourseDO> createList = diffList.get(0);
        List<LmsPlanCourseDO> updateList = diffList.get(1);
        List<LmsPlanCourseDO> deleteList = diffList.get(2);
        // 1.3 校验新加入的课程已发布；已在计划内的课程下架后，仍允许继续学习
        Set<Long> createCourseIds = convertSet(createList, LmsPlanCourseDO::getCourseId);
        courseService.validateCourseList(createCourseIds);

        // 2.1 新增课程
        if (CollUtil.isNotEmpty(createList)) {
            planCourseMapper.insertBatch(createList);
        }
        // 2.2 更新课程；进行中的计划，同步选课截止时间
        for (LmsPlanCourseDO updateObj : updateList) {
            planCourseMapper.updateForSave(updateObj);
            if (published) {
                enrollmentService.updateEnrollmentListDeadlineByPlanIdAndCourseId(plan.getId(), updateObj.getCourseId(),
                        ObjUtil.defaultIfNull(updateObj.getDeadlineTime(), plan.getEndTime()));
            }
        }
        // 2.3 删除移除的课程
        if (CollUtil.isNotEmpty(deleteList)) {
            Set<Long> deleteIds = convertSet(deleteList, LmsPlanCourseDO::getId);
            planCourseMapper.deleteByIds(deleteIds);
        }

        // 3. 进行中的计划，为在训学员补建选课，并重算结业
        if (!published) {
            return;
        }
        if (CollUtil.isNotEmpty(createList)) {
            List<LmsPlanUserDO> planUsers = planUserService.getTrainingPlanUserList(plan.getId());
            Map<Long, Long> userDeptMap = convertMap(planUsers, LmsPlanUserDO::getUserId, LmsPlanUserDO::getDeptId);
            enrollmentService.createPlanEnrollments(plan, createList, userDeptMap);
        }
        planUserService.recalculatePlan(plan.getId());
    }

    @Override
    public void updatePlanEnrolledCountIncr(Long id, int count) {
        int updateCount = planMapper.updateEnrolledCountIncr(id, count);
        if (updateCount == 0) {
            throw exception(PLAN_FULL);
        }
    }

    @Override
    public void updatePlanEnrolledCountDecr(Long id, int count) {
        planMapper.updateEnrolledCountDecr(id, count);
    }

    @Override
    public void updatePlanLatestNotice(Long id, String notice, LocalDateTime noticeTime) {
        planMapper.updateLatestNotice(id, StrUtil.nullToEmpty(notice), noticeTime);
    }

    @Override
    public LmsPlanDO validatePlanExists(Long id) {
        LmsPlanDO plan = planMapper.selectById(id);
        if (plan == null) {
            throw exception(PLAN_NOT_EXISTS);
        }
        return plan;
    }

    @VisibleForTesting
    static void validatePlanDraft(LmsPlanDO plan) {
        if (ObjUtil.notEqual(plan.getStatus(), LmsPlanStatusEnum.DRAFT.getStatus())) {
            throw exception(PLAN_STATUS_NOT_DRAFT);
        }
    }

    @Override
    public LmsPlanDO getPlan(Long id) {
        return planMapper.selectById(id);
    }

    @Override
    public PageResult<LmsPlanDO> getPlanPage(LmsPlanPageReqVO pageReqVO) {
        return planMapper.selectPage(pageReqVO);
    }

    @Override
    public PageResult<LmsPlanDO> getCatalogPlanPage(LmsPortalPlanCatalogPageReqVO pageReqVO, Collection<Long> ids, LocalDateTime now) {
        if (CollUtil.isEmpty(ids)) {
            return PageResult.empty();
        }
        return planMapper.selectPageByIdsAndEndTimeGe(pageReqVO, ids, now);
    }

    @Override
    public List<LmsPlanDO> getCatalogPlanList(LocalDateTime now) {
        return planMapper.selectListByStatusAndJoinModesAndEndTimeGe(LmsPlanStatusEnum.PUBLISHED.getStatus(),
                LmsPlanJoinModeEnum.SELF_ENROLL_MODES, now);
    }

    @Override
    public List<LmsPlanDO> getPlanListByStatus(Integer status) {
        return planMapper.selectListByStatus(status);
    }

    @Override
    public List<LmsPlanDO> getPlanListByAssistantUserId(Long userId) {
        return planMapper.selectListByAssistantUserId(userId);
    }

    @Override
    public List<LmsPlanDO> getPlanList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return planMapper.selectByIds(ids);
    }

    @Override
    public List<LmsPlanCourseDO> getPlanCourseListByPlanId(Long planId) {
        validatePlanExists(planId);
        return planCourseMapper.selectListByPlanId(planId);
    }

    @Override
    public List<LmsPlanCourseDO> getPlanCourseListByPlanIds(Collection<Long> planIds) {
        return CollUtil.isEmpty(planIds) ? Collections.emptyList() : planCourseMapper.selectListByPlanIds(planIds);
    }

    @Override
    public Long getPlanCountByCategoryId(Long categoryId) {
        return planMapper.selectCountByCategoryId(categoryId);
    }

    @Override
    public Long getPlanCountByCertificateTemplateId(Long certificateTemplateId) {
        return planMapper.selectCountByCertificateTemplateId(certificateTemplateId);
    }

    @Override
    public Long getPlanCourseCountByCourseId(Long courseId) {
        return planCourseMapper.selectCountByCourseId(courseId);
    }

    /**
     * 获得自身的代理对象，解决事务不生效的问题
     *
     * @return 自己
     */
    private LmsPlanServiceImpl getSelf() {
        return SpringUtil.getBean(getClass());
    }

}
