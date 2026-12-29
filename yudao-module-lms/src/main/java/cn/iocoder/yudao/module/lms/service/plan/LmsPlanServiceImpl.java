package cn.iocoder.yudao.module.lms.service.plan;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.object.ObjectUtils;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.course.LmsPlanCourseSaveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.plan.LmsPlanPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.plan.LmsPlanSaveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.catalog.LmsPortalPlanCatalogPageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanScheduleDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanUserDO;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanCourseMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanMapper;
import cn.iocoder.yudao.module.lms.enums.course.LmsCourseStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanJoinModeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScheduleStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScopeTypeEnum;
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
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.anyMatch;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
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
    /**
     * 复制计划时，保留的原名称最大长度，避免加上后缀后超过名称长度上限
     */
    private static final int COPY_NAME_MAX_LENGTH = 90;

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
    public Long createPlan(Long operatorId, LmsPlanSaveReqVO createReqVO) {
        // 1. 校验计划信息
        validatePlanForSave(createReqVO);

        // 2. 插入草稿；归属部门取负责人的部门
        LmsPlanDO plan = BeanUtils.toBean(createReqVO, LmsPlanDO.class).setId(null)
                .setStatus(LmsPlanStatusEnum.DRAFT.getStatus()).setEnrolledCount(0)
                .setTrainMode(ObjUtil.defaultIfNull(createReqVO.getTrainMode(), LmsPlanTrainModeEnum.ONLINE.getMode()))
                .setNoticeTime(StrUtil.isBlank(createReqVO.getNotice()) ? null : LocalDateTime.now());
        fillOwner(plan, ObjUtil.defaultIfNull(createReqVO.getOwnerUserId(), operatorId));
        planMapper.insert(plan);
        return plan.getId();
    }

    private void fillOwner(LmsPlanDO plan, Long ownerUserId) {
        AdminUserRespDTO owner = adminUserApi.validateUser(ownerUserId);
        plan.setOwnerUserId(ownerUserId).setDeptId(ObjUtil.defaultIfNull(owner.getDeptId(), 0L));
    }

    @VisibleForTesting
    void validatePlanForSave(LmsPlanSaveReqVO reqVO) {
        // 1. 校验时间
        if (!reqVO.getEndTime().isAfter(reqVO.getStartTime())) {
            throw exception(PLAN_TIME_INVALID);
        }
        if (reqVO.getEnrollEndTime() != null && reqVO.getEnrollEndTime().isAfter(reqVO.getEndTime())) {
            throw exception(PLAN_ENROLL_END_TIME_INVALID);
        }
        // 2. 校验人群范围
        if (ObjectUtils.equalsAny(reqVO.getScopeType(), LmsPlanScopeTypeEnum.DEPT.getType(), LmsPlanScopeTypeEnum.POST.getType())
                && CollUtil.isEmpty(reqVO.getScopeIds())) {
            throw exception(PLAN_SCOPE_IDS_REQUIRED);
        }
        // 3. 校验分类与证书模板
        if (reqVO.getCategoryId() != null && reqVO.getCategoryId() > 0) {
            categoryService.validateCategoryEnabled(reqVO.getCategoryId());
        }
        certificateTemplateService.validateCertificateTemplate(reqVO.getCertificateTemplateId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updatePlan(LmsPlanSaveReqVO updateReqVO) {
        // 1.1 锁定计划，校验存在与状态
        LmsPlanDO plan = validatePlanExistsForUpdate(updateReqVO.getId());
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

        // 2. 更新计划
        LmsPlanDO updateObj = BeanUtils.toBean(updateReqVO, LmsPlanDO.class)
                .setContent(StrUtil.nullToEmpty(updateReqVO.getContent()))
                .setNotice(StrUtil.nullToEmpty(updateReqVO.getNotice()))
                .setScopeIds(CollUtil.emptyIfNull(updateReqVO.getScopeIds())); // 空集合才会更新，用于清空原人群范围
        if (!StrUtil.equals(StrUtil.nullToEmpty(plan.getNotice()), updateObj.getNotice())) {
            updateObj.setNoticeTime(LocalDateTime.now());
        }
        if (updateReqVO.getOwnerUserId() != null) {
            fillOwner(updateObj, updateReqVO.getOwnerUserId());
        }
        planMapper.updateByIdAndEnrollEndTime(updateObj, updateReqVO.getEnrollEndTime());
    }

    @VisibleForTesting
    void validateLockedFields(LmsPlanDO plan, LmsPlanSaveReqVO reqVO) {
        if (!plan.getStartTime().isEqual(reqVO.getStartTime())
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
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED) // 锁定计划后，读取最新的课程与排课
    public void publishPlan(Long id) {
        // 1.1 锁定计划，校验存在与草稿状态
        LmsPlanDO plan = validatePlanExistsForUpdate(id);
        validatePlanDraft(plan);
        LocalDateTime now = LocalDateTime.now();
        if (!plan.getEndTime().isAfter(now)) {
            throw exception(PLAN_END_TIME_PASSED);
        }
        // 1.2 校验结业条件与证书模板
        List<LmsPlanCourseDO> planCourses = planCourseMapper.selectListByPlanId(id);
        List<LmsPlanScheduleDO> schedules = scheduleService.getScheduleList(Collections.singleton(id));
        schedules = filterList(schedules, schedule -> LmsPlanScheduleStatusEnum.NORMAL.getStatus().equals(schedule.getStatus()));
        if (!anyMatch(planCourses, planCourse -> Boolean.TRUE.equals(planCourse.getRequired()))
                && !anyMatch(schedules, schedule -> Boolean.TRUE.equals(schedule.getRequired()))) {
            throw exception(PLAN_PUBLISH_NO_FINISH_CONDITION);
        }
        certificateTemplateService.validateCertificateTemplate(plan.getCertificateTemplateId());
        // 1.3 校验课程已发布
        validateCourseListPublished(convertSet(planCourses, LmsPlanCourseDO::getCourseId));

        // 2. 更新为已发布；按草稿状态更新，避免重复发布
        if (planMapper.updateByIdAndStatus(id, LmsPlanStatusEnum.DRAFT.getStatus(), new LmsPlanDO()
                .setStatus(LmsPlanStatusEnum.PUBLISHED.getStatus()).setPublishTime(now)) == 0) {
            throw exception(PLAN_STATUS_NOT_DRAFT);
        }

        // 3. 展开名单与选课
        LmsPlanDO publishedPlan = planMapper.selectById(id);
        planUserService.createPlanUsersForPublish(publishedPlan);
    }

    @VisibleForTesting
    void validateCourseListPublished(Collection<Long> courseIds) {
        Map<Long, LmsCourseDO> courseMap = courseService.getCourseMap(courseIds);
        courseIds.forEach(courseId -> {
            LmsCourseDO course = courseMap.get(courseId);
            if (course == null) {
                throw exception(COURSE_NOT_EXISTS);
            }
            if (ObjUtil.notEqual(course.getStatus(), LmsCourseStatusEnum.PUBLISHED.getStatus())) {
                throw exception(COURSE_NOT_PUBLISHED, course.getName());
            }
        });
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED) // 锁定学员后，按最新的选课与考勤结算
    public void finishPlan(Long id) {
        finishPlan0(validatePlanExistsForUpdate(id));
    }

    // TODO @AI：方法注释；
    private void finishPlan0(LmsPlanDO plan) {
        // 1. 校验进行中
        if (ObjUtil.notEqual(plan.getStatus(), LmsPlanStatusEnum.PUBLISHED.getStatus())) {
            throw exception(PLAN_STATUS_NOT_PUBLISHED);
        }

        // 2. 结算在训学员
        planUserService.settlePlanUsers(plan);

        // 3. 更新为已结束
        if (planMapper.updateByIdAndStatus(plan.getId(), LmsPlanStatusEnum.PUBLISHED.getStatus(),
                new LmsPlanDO().setStatus(LmsPlanStatusEnum.FINISHED.getStatus())) == 0) {
            throw exception(PLAN_STATUS_NOT_PUBLISHED);
        }
    }

    @Override
    public int finishExpiredPlans() {
        LocalDateTime now = LocalDateTime.now();
        int count = 0;
        List<LmsPlanDO> plans = planMapper.selectListByStatus(LmsPlanStatusEnum.PUBLISHED.getStatus());
        for (LmsPlanDO plan : plans) {
            if (plan.getEndTime().isAfter(now)) {
                continue;
            }
            try {
                getSelf().finishExpiredPlan(plan.getId());
                count++;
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
     */
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED) // 锁定学员后，按最新的选课与考勤结算
    public void finishExpiredPlan(Long id) {
        finishPlan0(planMapper.selectByIdForUpdate(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelPlan(Long id) {
        // 1. 锁定计划，校验状态
        LmsPlanDO plan = validatePlanExistsForUpdate(id);
        if (ObjUtil.notEqual(plan.getStatus(), LmsPlanStatusEnum.DRAFT.getStatus())
                && ObjUtil.notEqual(plan.getStatus(), LmsPlanStatusEnum.PUBLISHED.getStatus())) {
            throw exception(PLAN_STATUS_CANNOT_CANCEL);
        }

        // 2. 更新为已取消
        planMapper.updateByIdAndStatus(id, plan.getStatus(), new LmsPlanDO().setStatus(LmsPlanStatusEnum.CANCELLED.getStatus()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long copyPlan(Long operatorId, Long id) {
        // 1. 校验存在
        LmsPlanDO source = validatePlanExists(id);

        // 2. 复制基本信息为草稿
        LmsPlanDO plan = BeanUtils.toBean(source, LmsPlanDO.class, item -> item.setId(null)
                .setName(StrUtil.maxLength(source.getName(), COPY_NAME_MAX_LENGTH) + COPY_NAME_SUFFIX)
                .setStatus(LmsPlanStatusEnum.DRAFT.getStatus()).setPublishTime(null).setEnrolledCount(0)
                .setNotice(null).setNoticeTime(null).setSourcePlanId(source.getId()).clean());
        fillOwner(plan, operatorId);
        planMapper.insert(plan);

        // 3. 复制计划课程
        List<LmsPlanCourseDO> sourceCourses = planCourseMapper.selectListByPlanId(source.getId());
        if (CollUtil.isNotEmpty(sourceCourses)) {
            planCourseMapper.insertBatch(BeanUtils.toBean(sourceCourses, LmsPlanCourseDO.class,
                    item -> item.setId(null).setPlanId(plan.getId()).clean()));
        }
        return plan.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deletePlan(Long id) {
        // 1. 锁定计划，校验草稿且没有学员
        LmsPlanDO plan = validatePlanExistsForUpdate(id);
        validatePlanDraft(plan);
        List<LmsPlanUserDO> planUsers = planUserService.getTrainingPlanUserList(id);
        if (CollUtil.isNotEmpty(planUsers)) {
            throw exception(PLAN_DELETE_HAS_USER);
        }

        // 2. 删除计划及其课程、排课
        planMapper.deleteById(id);
        planCourseMapper.deleteByPlanId(id);
        scheduleService.deleteScheduleByPlanId(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED) // 锁定学员后，按最新的选课与考勤重算
    public void savePlanCourseList(LmsPlanCourseSaveReqVO saveReqVO) {
        // 1.1 锁定计划，校验状态
        LmsPlanDO plan = validatePlanExistsForUpdate(saveReqVO.getPlanId());
        boolean published = LmsPlanStatusEnum.PUBLISHED.getStatus().equals(plan.getStatus());
        if (!published && ObjUtil.notEqual(plan.getStatus(), LmsPlanStatusEnum.DRAFT.getStatus())) {
            throw exception(PLAN_STATUS_CANNOT_UPDATE);
        }
        // 1.2 校验课程不重复，且新加入的课程已发布；已在计划内的课程下架后，仍允许继续学习
        Set<Long> courseIds = convertSet(saveReqVO.getCourses(), LmsPlanCourseSaveReqVO.Course::getCourseId);
        if (courseIds.size() != saveReqVO.getCourses().size()) {
            throw exception(PLAN_COURSE_DUPLICATE);
        }
        List<LmsPlanCourseDO> oldCourses = planCourseMapper.selectListByPlanId(plan.getId());
        Map<Long, LmsPlanCourseDO> oldMap = convertMap(oldCourses, LmsPlanCourseDO::getCourseId);
        validateCourseListPublished(CollUtil.subtractToList(courseIds, oldMap.keySet()));

        // 2. 新增或更新课程
        List<LmsPlanCourseDO> createList = new ArrayList<>();
        for (int i = 0; i < saveReqVO.getCourses().size(); i++) {
            LmsPlanCourseSaveReqVO.Course course = saveReqVO.getCourses().get(i);
            LmsPlanCourseDO old = oldMap.remove(course.getCourseId());
            if (old == null) {
                createList.add(new LmsPlanCourseDO().setPlanId(plan.getId()).setCourseId(course.getCourseId())
                        .setRequired(course.getRequired()).setSort(i).setDeadlineTime(course.getDeadlineTime()));
                continue;
            }
            planCourseMapper.updateByIdAndDeadlineTime(new LmsPlanCourseDO().setId(old.getId())
                    .setRequired(course.getRequired()).setSort(i), course.getDeadlineTime());
            if (published) {
                enrollmentService.updatePlanEnrollmentDeadline(plan.getId(), course.getCourseId(),
                        ObjUtil.defaultIfNull(course.getDeadlineTime(), plan.getEndTime()));
            }
        }
        if (CollUtil.isNotEmpty(createList)) {
            planCourseMapper.insertBatch(createList);
        }

        // 3. 删除移除的课程
        for (LmsPlanCourseDO old : oldMap.values()) {
            planCourseMapper.deleteById(old.getId());
        }

        // 4. 进行中的计划，为在训学员补建选课，并重算结业
        if (!published) {
            return;
        }
        if (CollUtil.isNotEmpty(createList)) {
            List<LmsPlanUserDO> planUsers = planUserService.getTrainingPlanUserList(plan.getId());
            enrollmentService.createPlanEnrollments(plan, createList,
                    convertMap(planUsers, LmsPlanUserDO::getUserId, LmsPlanUserDO::getDeptId));
        }
        planUserService.recalculatePlan(plan.getId());
    }

    @Override
    public void increasePlanEnrolledCount(Long id, int count) {
        if (planMapper.updateEnrolledCountIncr(id, count) == 0) {
            throw exception(PLAN_FULL);
        }
    }

    @Override
    public void decreasePlanEnrolledCount(Long id, int count) {
        planMapper.updateEnrolledCountDecr(id, count);
    }

    @Override
    public LmsPlanDO validatePlanExistsForUpdate(Long id) {
        LmsPlanDO plan = planMapper.selectByIdForUpdate(id);
        if (plan == null) {
            throw exception(PLAN_NOT_EXISTS);
        }
        return plan;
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
        return planMapper.selectPageByCatalog(pageReqVO, ids, now);
    }

    @Override
    public List<LmsPlanDO> getCatalogPlanList(LocalDateTime now) {
        return planMapper.selectListByStatusAndJoinModes(LmsPlanStatusEnum.PUBLISHED.getStatus(),
                Arrays.asList(LmsPlanJoinModeEnum.SELF.getMode(), LmsPlanJoinModeEnum.BOTH.getMode()), now);
    }

    @Override
    public List<LmsPlanDO> getPlanListByStatus(Integer status) {
        return planMapper.selectListByStatus(status);
    }

    @Override
    public Map<Long, LmsPlanDO> getPlanMap(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyMap();
        }
        List<LmsPlanDO> plans = planMapper.selectByIds(ids);
        return convertMap(plans, LmsPlanDO::getId);
    }

    @Override
    public List<LmsPlanCourseDO> getPlanCourseList(Collection<Long> planIds) {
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
