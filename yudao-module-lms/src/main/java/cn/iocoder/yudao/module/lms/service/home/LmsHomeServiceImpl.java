package cn.iocoder.yudao.module.lms.service.home;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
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
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

/**
 * LMS 培训首页 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class LmsHomeServiceImpl implements LmsHomeService {

    // TODO @AI：注释噢；补全下；
    private static final int TREND_DAYS = 30;
    private static final int DEPT_RANK_SIZE = 10;
    private static final int HOT_COURSE_SIZE = 5;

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
    private DeptApi deptApi;

    @Override
    public LmsHomeSummaryRespVO getHomeSummary() {
        LocalDateTime now = LocalDateTime.now();
        LocalDate today = now.toLocalDate();
        // 1. 查询计划与学员；结业率统计进行中与已结束的计划
        List<LmsPlanDO> runningPlans = planService.getPlanListByStatus(LmsPlanStatusEnum.PUBLISHED.getStatus());
        List<LmsPlanDO> finishedPlans = planService.getPlanListByStatus(LmsPlanStatusEnum.FINISHED.getStatus());
        Set<Long> planIds = convertSet(finishedPlans, LmsPlanDO::getId);
        planIds.addAll(convertSet(runningPlans, LmsPlanDO::getId));
        long totalUserCount = getPlanUserCount(planIds, LmsPlanUserStatusEnum.TRAINING,
                LmsPlanUserStatusEnum.PASSED, LmsPlanUserStatusEnum.FAILED);

        // 2. 拼装返回核心指标、趋势与排行
        return new LmsHomeSummaryRespVO().setStatTime(now)
                .setPublishedCourseCount(courseService.getCourseCountByStatus(LmsCourseStatusEnum.PUBLISHED.getStatus()))
                .setRunningPlanCount((long) runningPlans.size())
                .setPlanFinishRate(totalUserCount == 0 ? null
                        : getRate(getPlanUserCount(planIds, LmsPlanUserStatusEnum.PASSED), totalUserCount))
                .setEffectiveDuration(learnService.getEffectiveDurationSum(today.withDayOfYear(1).atStartOfDay()))
                .setTrends(buildTrends(today))
                .setDeptRanks(buildDeptRanks())
                .setHotCourses(buildHotCourses());
    }

    // TODO @AI：方法注释；
    private long getPlanUserCount(Collection<Long> planIds, LmsPlanUserStatusEnum... statuses) {
        return planUserService.getPlanUserCount(planIds, convertList(Arrays.asList(statuses), LmsPlanUserStatusEnum::getStatus));
    }

    // TODO @AI：这个是不是抽个方法，mathutils 里噢？
    private static BigDecimal getRate(long count, long total) {
        return total == 0 ? BigDecimal.ZERO : BigDecimal.valueOf(count * 100)
                .divide(BigDecimal.valueOf(total), 1, RoundingMode.HALF_UP);
    }

    /**
     * 构建近 30 天趋势，没有数据的日期补零
     */
    private List<LmsHomeSummaryRespVO.Trend> buildTrends(LocalDate today) {
        LocalDate beginDate = today.minusDays(TREND_DAYS - 1);
        Map<String, Long> finishMap = getDateCountMap(enrollmentService.getEnrollmentFinishCountGroupByDate(beginDate.atStartOfDay()));
        Map<String, Long> createMap = getDateCountMap(enrollmentService.getEnrollmentCreateCountGroupByDate(beginDate.atStartOfDay()));
        List<LmsHomeSummaryRespVO.Trend> trends = new ArrayList<>(TREND_DAYS);
        for (int i = 0; i < TREND_DAYS; i++) {
            LocalDate date = beginDate.plusDays(i);
            trends.add(new LmsHomeSummaryRespVO.Trend().setDate(date)
                    .setFinishCount(finishMap.getOrDefault(date.toString(), 0L))
                    .setEnrollCount(createMap.getOrDefault(date.toString(), 0L)));
        }
        return trends;
    }

    // TODO @AI：方法注释；
    private static Map<String, Long> getDateCountMap(List<Map<String, Object>> rows) {
        return convertMap(rows, row -> MapUtil.getStr(row, "stat_date"), row -> MapUtil.getLong(row, "total"));
    }

    // TODO @AI：方法注释；
    // TODO @AI：方法内注释；
    private List<LmsHomeSummaryRespVO.DeptRank> buildDeptRanks() {
        List<Map<String, Object>> rows = enrollmentService.getEnrollmentCountGroupByDeptId();
        Set<Long> deptIds = convertSet(rows, row -> MapUtil.getLong(row, "group_id"));
        Map<Long, DeptRespDTO> deptMap = deptApi.getDeptMap(deptIds);
        List<LmsHomeSummaryRespVO.DeptRank> ranks = convertList(rows, row -> {
            // TODO @AI：我记得 mapper 里有个方式，可以实现 service 不用下划线的；找一下，后续写到 agents md 里噢；
            Long deptId = MapUtil.getLong(row, "group_id");
            DeptRespDTO dept = deptMap.get(deptId);
            Long finishCount = MapUtil.getLong(row, "finish_total");
            Long totalCount = MapUtil.getLong(row, "total");
            return new LmsHomeSummaryRespVO.DeptRank()
                    .setDeptId(deptId).setDeptName(dept == null ? "未分配部门" : dept.getName())
                    .setFinishCount(finishCount).setTotalCount(totalCount)
                    .setFinishRate(getRate(finishCount, totalCount));
        });
        ranks.sort(Comparator.comparing(LmsHomeSummaryRespVO.DeptRank::getFinishRate)
                .thenComparing(LmsHomeSummaryRespVO.DeptRank::getTotalCount).reversed());
        return CollUtil.sub(ranks, 0, DEPT_RANK_SIZE);
    }

    // TODO @AI：方法注释；
    private List<LmsHomeSummaryRespVO.HotCourse> buildHotCourses() {
        List<Map<String, Object>> rows = enrollmentService.getTopEnrollmentCountGroupByCourseId(HOT_COURSE_SIZE);
        if (CollUtil.isEmpty(rows)) {
            return Collections.emptyList();
        }
        Map<Long, LmsCourseDO> courseMap = courseService.getCourseMap(convertSet(rows, row -> MapUtil.getLong(row, "group_id")));
        return convertList(rows, row -> {
            Long courseId = MapUtil.getLong(row, "group_id");
            LmsCourseDO course = courseMap.get(courseId);
            Long enrollCount = MapUtil.getLong(row, "total");
            Long finishCount = MapUtil.getLong(row, "finish_total");
            return new LmsHomeSummaryRespVO.HotCourse()
                    .setCourseId(courseId).setCourseName(course == null ? "" : course.getName())
                    .setEnrollCount(enrollCount).setFinishCount(finishCount)
                    .setFinishRate(getRate(finishCount, enrollCount));
        });
    }

}
