package cn.iocoder.yudao.module.lms.controller.admin.home;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.number.NumberUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.lms.controller.admin.home.vo.LmsHomeSummaryRespVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.enums.course.LmsCourseStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanStatusEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanUserStatusEnum;
import cn.iocoder.yudao.module.lms.service.course.LmsCourseService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanUserService;
import cn.iocoder.yudao.module.lms.service.study.LmsEnrollmentService;
import cn.iocoder.yudao.module.lms.service.study.LmsLearnService;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsEnrollmentGroupStatRespBO;
import cn.iocoder.yudao.module.lms.service.study.bo.LmsEnrollmentUserRankRespBO;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

@Tag(name = "管理后台 - LMS 培训首页")
@RestController
@RequestMapping("/lms/home")
@Validated
public class LmsHomeController {

    /**
     * 趋势统计的天数，包含今天
     */
    private static final int TREND_DAYS = 30;
    /**
     * 部门完课率排行的部门数量
     */
    private static final int DEPT_RANK_SIZE = 10;
    /**
     * 热门课程排行的课程数量
     */
    private static final int HOT_COURSE_SIZE = 5;
    /**
     * 学习时长排行的学员数量
     */
    private static final int TOP_LEARNER_SIZE = 10;

    @Resource
    private LmsCourseService courseService;
    @Resource
    private LmsPlanService planService;
    @Resource
    private LmsPlanUserService planUserService;
    @Resource
    private LmsEnrollmentService enrollmentService;
    @Resource
    private LmsLearnService learnService;

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private DeptApi deptApi;

    @GetMapping("/get-summary")
    @Operation(summary = "查询培训首页汇总")
    @PreAuthorize("@ss.hasPermission('lms:home:query')")
    public CommonResult<LmsHomeSummaryRespVO> getHomeSummary() {
        return success(buildHomeSummary(LocalDateTime.now()));
    }

    // ========== VO 拼装 ==========

    private LmsHomeSummaryRespVO buildHomeSummary(LocalDateTime now) {
        // 1. 查询进行中、已结束的计划，以及今年的有效学习时长
        List<LmsPlanDO> runningPlans = planService.getPlanListByStatus(LmsPlanStatusEnum.PUBLISHED.getStatus());
        List<LmsPlanDO> finishedPlans = planService.getPlanListByStatus(LmsPlanStatusEnum.FINISHED.getStatus());
        Long publishedCourseCount = courseService.getCourseCountByStatus(LmsCourseStatusEnum.PUBLISHED.getStatus());
        LocalDate today = now.toLocalDate();
        Long effectiveDuration = learnService.getEffectiveDurationSum(today.withDayOfYear(1).atStartOfDay());

        // 2. 拼接核心指标、趋势与排行
        BigDecimal planFinishRate = buildPlanFinishRate(runningPlans, finishedPlans);
        List<LmsHomeSummaryRespVO.Trend> trends = buildTrendList(today);
        List<LmsHomeSummaryRespVO.DeptRank> deptRanks = buildDeptRankList();
        List<LmsHomeSummaryRespVO.HotCourse> hotCourses = buildHotCourseList();
        List<LmsHomeSummaryRespVO.TopLearner> topLearners = buildTopLearnerList();
        return new LmsHomeSummaryRespVO().setStatTime(now)
                .setPublishedCourseCount(publishedCourseCount).setRunningPlanCount((long) runningPlans.size())
                .setPlanFinishRate(planFinishRate).setEffectiveDuration(effectiveDuration)
                .setTrends(trends).setDeptRanks(deptRanks).setHotCourses(hotCourses).setTopLearners(topLearners);
    }

    /**
     * 构建培训计划结业率，统计进行中与已结束的计划
     *
     * @param runningPlans  进行中的计划列表
     * @param finishedPlans 已结束的计划列表
     * @return 结业率百分比；没有参训记录时为空
     */
    private BigDecimal buildPlanFinishRate(List<LmsPlanDO> runningPlans, List<LmsPlanDO> finishedPlans) {
        Set<Long> planIds = convertSet(finishedPlans, LmsPlanDO::getId);
        planIds.addAll(convertSet(runningPlans, LmsPlanDO::getId));
        Long totalCount = planUserService.getPlanUserCountByPlanIdsAndStatuses(planIds, LmsPlanUserStatusEnum.ACTIVE_STATUSES);
        if (totalCount == 0) {
            return null;
        }
        Long passedCount = planUserService.getPlanUserCountByPlanIdsAndStatuses(planIds,
                Collections.singleton(LmsPlanUserStatusEnum.PASSED.getStatus()));
        return NumberUtils.getRate(passedCount, totalCount, 1);
    }

    /**
     * 构建近 {@link #TREND_DAYS} 天的完课与选课趋势，没有数据的日期补零
     *
     * @param today 今天，趋势的最后一天
     * @return 趋势列表，按日期升序
     */
    private List<LmsHomeSummaryRespVO.Trend> buildTrendList(LocalDate today) {
        // 1. 按日期统计完课、选课人次
        LocalDate beginDate = today.minusDays(TREND_DAYS - 1);
        Map<LocalDate, Long> finishCountMap = enrollmentService.getEnrollmentFinishCountMapGroupByDate(beginDate.atStartOfDay());
        Map<LocalDate, Long> createCountMap = enrollmentService.getEnrollmentCreateCountMapGroupByDate(beginDate.atStartOfDay());

        // 2. 逐日拼接
        List<LmsHomeSummaryRespVO.Trend> trends = new ArrayList<>(TREND_DAYS);
        for (int i = 0; i < TREND_DAYS; i++) {
            LocalDate date = beginDate.plusDays(i);
            trends.add(new LmsHomeSummaryRespVO.Trend().setDate(date)
                    .setFinishCount(finishCountMap.getOrDefault(date, 0L))
                    .setEnrollCount(createCountMap.getOrDefault(date, 0L)));
        }
        return trends;
    }

    /**
     * 构建部门完课率排行
     *
     * @return 前 {@link #DEPT_RANK_SIZE} 个部门，按完课率、选课人次倒序
     */
    private List<LmsHomeSummaryRespVO.DeptRank> buildDeptRankList() {
        // 1. 按部门统计选课与完课人次，并查询部门
        List<LmsEnrollmentGroupStatRespBO> stats = enrollmentService.getEnrollmentCountGroupByDeptId();
        if (CollUtil.isEmpty(stats)) {
            return Collections.emptyList();
        }
        Map<Long, DeptRespDTO> deptMap = deptApi.getDeptMap(convertSet(stats, LmsEnrollmentGroupStatRespBO::getGroupId));

        // 2. 拼接部门名称与完课率
        List<LmsHomeSummaryRespVO.DeptRank> ranks = convertList(stats, stat -> {
            DeptRespDTO dept = deptMap.get(stat.getGroupId());
            return new LmsHomeSummaryRespVO.DeptRank()
                    .setDeptId(stat.getGroupId()).setDeptName(dept == null ? "未分配部门" : dept.getName())
                    .setFinishCount(stat.getFinishTotal()).setTotalCount(stat.getTotal())
                    .setFinishRate(NumberUtils.getRate(stat.getFinishTotal(), stat.getTotal(), 1));
        });

        // 3. 按完课率、选课人次倒序，只返回排名靠前的部门
        ranks.sort(Comparator.comparing(LmsHomeSummaryRespVO.DeptRank::getFinishRate)
                .thenComparing(LmsHomeSummaryRespVO.DeptRank::getTotalCount).reversed());
        return CollUtil.sub(ranks, 0, DEPT_RANK_SIZE);
    }

    /**
     * 构建热门课程排行
     *
     * @return 前 {@link #HOT_COURSE_SIZE} 门课程，按选课人次倒序
     */
    private List<LmsHomeSummaryRespVO.HotCourse> buildHotCourseList() {
        // 1. 查询选课人次最多的课程
        List<LmsEnrollmentGroupStatRespBO> stats = enrollmentService.getTopEnrollmentCountGroupByCourseId(HOT_COURSE_SIZE);
        if (CollUtil.isEmpty(stats)) {
            return Collections.emptyList();
        }
        Map<Long, LmsCourseDO> courseMap = courseService.getCourseMap(convertSet(stats, LmsEnrollmentGroupStatRespBO::getGroupId));

        // 2. 拼接课程名称与完课率
        return convertList(stats, stat -> {
            LmsCourseDO course = courseMap.get(stat.getGroupId());
            return new LmsHomeSummaryRespVO.HotCourse()
                    .setCourseId(stat.getGroupId()).setCourseName(course == null ? "" : course.getName())
                    .setEnrollCount(stat.getTotal()).setFinishCount(stat.getFinishTotal())
                    .setFinishRate(NumberUtils.getRate(stat.getFinishTotal(), stat.getTotal(), 1));
        });
    }

    /**
     * 构建学员学习时长排行
     *
     * @return 前 {@link #TOP_LEARNER_SIZE} 名学员，按有效学习时长倒序
     */
    private List<LmsHomeSummaryRespVO.TopLearner> buildTopLearnerList() {
        // 1. 查询学习时长最多的学员，以及学员与部门
        List<LmsEnrollmentUserRankRespBO> ranks = enrollmentService.getTopDurationUserList(TOP_LEARNER_SIZE);
        if (CollUtil.isEmpty(ranks)) {
            return Collections.emptyList();
        }
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(ranks, LmsEnrollmentUserRankRespBO::getUserId));
        Map<Long, DeptRespDTO> deptMap = deptApi.getDeptMap(convertSet(userMap.values(), AdminUserRespDTO::getDeptId));

        // 2. 拼接学员昵称与部门名称
        return BeanUtils.toBean(ranks, LmsHomeSummaryRespVO.TopLearner.class, learner ->
                MapUtils.findAndThen(userMap, learner.getUserId(), user -> {
                    learner.setNickname(user.getNickname());
                    MapUtils.findAndThen(deptMap, user.getDeptId(), dept -> learner.setDeptName(dept.getName()));
                }));
    }

}
