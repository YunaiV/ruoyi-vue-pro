package cn.iocoder.yudao.module.lms.service.home;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.util.number.NumberUtils;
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
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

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
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

/**
 * LMS 培训首页 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class LmsHomeServiceImpl implements LmsHomeService {

    // TODO DONE @AI：注释噢；补全下；三个常量的注释均已补全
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
                        : NumberUtils.getRate(getPlanUserCount(planIds, LmsPlanUserStatusEnum.PASSED), totalUserCount, 1))
                .setEffectiveDuration(learnService.getEffectiveDurationSum(today.withDayOfYear(1).atStartOfDay()))
                .setTrends(buildTrends(today))
                .setDeptRanks(buildDeptRanks())
                .setHotCourses(buildHotCourses());
    }

    /**
     * 查询多个计划内指定状态的学员人次
     *
     * @param planIds  计划编号列表
     * @param statuses 学员状态
     * @return 学员人次
     */
    private long getPlanUserCount(Collection<Long> planIds, LmsPlanUserStatusEnum... statuses) {
        return planUserService.getPlanUserCount(planIds, convertList(Arrays.asList(statuses), LmsPlanUserStatusEnum::getStatus));
    }

    /**
     * 构建近 {@link #TREND_DAYS} 天的完课与选课趋势，没有数据的日期补零
     *
     * @param today 今天，趋势的最后一天
     * @return 趋势列表，按日期升序
     */
    private List<LmsHomeSummaryRespVO.Trend> buildTrends(LocalDate today) {
        // 1. 按日期统计完课、选课人次
        LocalDate beginDate = today.minusDays(TREND_DAYS - 1);
        Map<LocalDate, Long> finishCountMap = enrollmentService.getEnrollmentFinishCountMapGroupByDate(beginDate.atStartOfDay());
        Map<LocalDate, Long> createCountMap = enrollmentService.getEnrollmentCreateCountMapGroupByDate(beginDate.atStartOfDay());

        // 2. 逐日拼装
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
    private List<LmsHomeSummaryRespVO.DeptRank> buildDeptRanks() {
        // 1. 按部门统计选课与完课人次，并查询部门
        List<LmsEnrollmentGroupStatRespBO> stats = enrollmentService.getEnrollmentCountGroupByDeptId();
        Map<Long, DeptRespDTO> deptMap = deptApi.getDeptMap(convertSet(stats, LmsEnrollmentGroupStatRespBO::getGroupId));

        // 2. 拼装部门名称与完课率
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
    private List<LmsHomeSummaryRespVO.HotCourse> buildHotCourses() {
        // 1. 查询选课人次最多的课程
        List<LmsEnrollmentGroupStatRespBO> stats = enrollmentService.getTopEnrollmentCountGroupByCourseId(HOT_COURSE_SIZE);
        if (CollUtil.isEmpty(stats)) {
            return Collections.emptyList();
        }
        Map<Long, LmsCourseDO> courseMap = courseService.getCourseMap(convertSet(stats, LmsEnrollmentGroupStatRespBO::getGroupId));

        // 2. 拼装课程名称与完课率
        return convertList(stats, stat -> {
            LmsCourseDO course = courseMap.get(stat.getGroupId());
            return new LmsHomeSummaryRespVO.HotCourse()
                    .setCourseId(stat.getGroupId()).setCourseName(course == null ? "" : course.getName())
                    .setEnrollCount(stat.getTotal()).setFinishCount(stat.getFinishTotal())
                    .setFinishRate(NumberUtils.getRate(stat.getFinishTotal(), stat.getTotal(), 1));
        });
    }

}
