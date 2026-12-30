package cn.iocoder.yudao.module.exam.service.exam;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.date.DatePattern;
import cn.hutool.core.date.LocalDateTimeUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils;
import cn.iocoder.yudao.framework.common.util.number.NumberUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.monitor.ExamMonitorSummaryRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamAnswerActivityRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamCheatEventPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamCheatEventRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamQuestionOptionStatRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamRankRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamScorePageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamScoreRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamStatisticsRespVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerEventDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamCandidateDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerResultEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerStatusEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamEventTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamPassStatusEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import cn.iocoder.yudao.module.exam.service.answer.ExamAnswerService;
import cn.iocoder.yudao.module.exam.service.answer.bo.ExamQuestionScoreStatRespBO;
import cn.iocoder.yudao.module.exam.service.paper.ExamPaperService;
import cn.iocoder.yudao.module.exam.service.question.ExamQuestionService;
import cn.iocoder.yudao.module.exam.util.ExamAnswerUtils;
import cn.iocoder.yudao.module.exam.util.ExamHtmlUtils;
import cn.iocoder.yudao.module.exam.util.ExamQuestionUtils;
import cn.iocoder.yudao.module.exam.util.ExamScoreUtils;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.findFirst;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.EXAM_QUESTION_NOT_EXISTS;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.EXAM_RANK_NOT_VISIBLE;

/**
 * 考试监控与统计 Service 实现类
 *
 * 监控与统计都实时计算，没有统计表
 *
 * @author 芋道源码
 */
@Service
@Validated
public class ExamStatisticsServiceImpl implements ExamStatisticsService {

    /**
     * 切屏达到该次数时，需要监考重点关注
     */
    private static final int WARN_SWITCH_COUNT = 2;
    /**
     * 部门编号 - 未分配部门
     */
    private static final Long DEPT_ID_NONE = 0L;
    /**
     * 得分率分段的下限；使用得分率，不同满分的考试可以比较
     */
    private static final int[] SCORE_RANGE_MINS = {0, 60, 70, 80, 90};
    /**
     * 得分率分段的名称；与 {@link #SCORE_RANGE_MINS} 按下标一一对应，用于成绩分布图的横轴
     */
    private static final String[] SCORE_RANGE_NAMES = {"60% 以下", "60% ~ 70%", "70% ~ 80%", "80% ~ 90%", "90% 及以上"};
    /**
     * 考生可见的排行榜，最多返回的条数
     */
    private static final int RANK_LIST_LIMIT = 50;
    /**
     * 答题活跃度最多的时段数，避免图表过密
     */
    private static final int ACTIVITY_BUCKET_LIMIT = 120;

    @Resource
    private ExamExaminationService examService;
    @Resource
    private ExamCandidateService candidateService;
    @Resource
    private ExamAnswerService answerService;
    @Resource
    private ExamPaperService paperService;
    @Resource
    private ExamQuestionService questionService;

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private DeptApi deptApi;

    // ========== 在考监控 ==========

    @Override
    public ExamMonitorSummaryRespVO getMonitorSummary(Long examinationId) {
        examService.validateExamExists(examinationId);
        Integer answering = ExamAnswerStatusEnum.ANSWERING.getStatus();
        long candidateCount = candidateService.getCandidateCountMapByExaminationIds(Collections.singleton(examinationId))
                .getOrDefault(examinationId, 0L);
        long notStartedCount = candidateService.getNotAttemptedCandidateCount(examinationId);
        long answeringCount = answerService.getAnswerCountByExaminationIdAndStatus(examinationId, answering, null, null);
        // 每个考生最多有 1 份答题中的答卷；按人数统计，避免多次考试的考生被重复计算。各项分别查询，并发开考时可能瞬时为负数，最小取 0
        long submittedCount = Math.max(0L, candidateCount - notStartedCount - answeringCount);
        return new ExamMonitorSummaryRespVO().setCandidateCount(candidateCount).setNotStartedCount(notStartedCount)
                .setAnsweringCount(answeringCount).setSubmittedCount(submittedCount)
                .setOnlineCount(answerService.getAnswerCountByExaminationIdAndStatus(examinationId, answering,
                        LocalDateTime.now().minusSeconds(ExamAnswerUtils.ONLINE_SECONDS), null))
                .setWarnCount(answerService.getAnswerCountByExaminationIdAndStatus(examinationId, answering,
                        null, WARN_SWITCH_COUNT));
    }

    // ========== 考情统计 ==========

    @Override
    public ExamStatisticsRespVO getExamStatistics(Long examinationId) {
        ExamExaminationDO exam = examService.validateExamExists(examinationId);
        List<ExamCandidateDO> candidates = candidateService.getCandidateListByExaminationId(examinationId);
        return new ExamStatisticsRespVO().setOverview(buildOverview(exam, candidates))
                .setScoreRanges(buildScoreRangeList(exam, candidates)).setDepts(buildDeptList(candidates))
                .setQuestions(buildQuestionList(exam));
    }

    private ExamStatisticsRespVO.Overview buildOverview(ExamExaminationDO exam, List<ExamCandidateDO> candidates) {
        LocalDateTime now = LocalDateTime.now();
        int passCount = countByPassStatus(candidates, ExamPassStatusEnum.PASSED);
        int failCount = countByPassStatus(candidates, ExamPassStatusEnum.FAILED);
        int violationCount = countByPassStatus(candidates, ExamPassStatusEnum.VIOLATION);
        List<BigDecimal> scores = getScoreList(candidates);
        Map<Integer, Long> eventCountMap = answerService.getAnswerEventCountMap(exam.getId());
        return new ExamStatisticsRespVO.Overview().setCandidateCount(candidates.size())
                .setAttendCount(countAttend(candidates))
                // 未开考，且已经不能再进场，才算缺考
                .setAbsentCount(filterList(candidates, candidate -> candidate.getAttemptCount() == 0
                        && now.isAfter(ExamAnswerUtils.getEntryEndTime(exam, candidate))).size())
                .setPassCount(passCount).setFailCount(failCount).setViolationCount(violationCount)
                .setPassRate(NumberUtils.percent(passCount, passCount + failCount + violationCount))
                .setAvgScore(NumberUtils.average(scores)).setMaxScore(CollUtil.isEmpty(scores) ? null : Collections.max(scores))
                .setMinScore(CollUtil.isEmpty(scores) ? null : Collections.min(scores))
                .setSdScore(calculateStandardDeviation(scores))
                .setSwitchCount(eventCountMap.getOrDefault(ExamEventTypeEnum.SWITCH_SCREEN.getType(), 0L))
                .setWarnCount(eventCountMap.getOrDefault(ExamEventTypeEnum.WARN.getType(), 0L));
    }

    /**
     * 计算总体标准差，保留两位小数并四舍五入
     *
     * 使用等价公式 √(n∑x² - (∑x)²) / n，根号内全程精确计算，避免平均分先舍入带来误差
     *
     * @param scores 成绩列表
     * @return 标准差；没有成绩时返回 null
     */
    private BigDecimal calculateStandardDeviation(List<BigDecimal> scores) {
        if (CollUtil.isEmpty(scores)) {
            return null;
        }
        BigDecimal count = BigDecimal.valueOf(scores.size());
        BigDecimal sum = scores.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal squareSum = scores.stream().map(score -> score.multiply(score)).reduce(BigDecimal.ZERO, BigDecimal::add);
        double squareRoot = Math.sqrt(count.multiply(squareSum).subtract(sum.multiply(sum)).doubleValue());
        return BigDecimal.valueOf(squareRoot).divide(count, 2, RoundingMode.HALF_UP);
    }

    /**
     * 构建成绩分布：按得分率（得分 / 考试满分）落入 {@link #SCORE_RANGE_MINS} 分段计数
     *
     * 只统计已出分、非违纪考生的成绩；满分为 0 时得分率无法计算，归入最高分段
     *
     * @param exam 考试
     * @param candidates 考生列表
     * @return 各分段的人数，顺序与 {@link #SCORE_RANGE_NAMES} 一致
     */
    private List<ExamStatisticsRespVO.ScoreRange> buildScoreRangeList(ExamExaminationDO exam,
                                                                      List<ExamCandidateDO> candidates) {
        int[] counts = new int[SCORE_RANGE_MINS.length];
        List<BigDecimal> scores = getScoreList(candidates);
        for (BigDecimal score : scores) {
            BigDecimal rate = NumberUtils.percent(score, exam.getFullScore());
            for (int i = SCORE_RANGE_MINS.length - 1; i >= 0; i--) {
                if (rate == null || rate.compareTo(BigDecimal.valueOf(SCORE_RANGE_MINS[i])) >= 0) {
                    counts[i]++;
                    break;
                }
            }
        }
        List<ExamStatisticsRespVO.ScoreRange> result = new ArrayList<>();
        for (int i = 0; i < counts.length; i++) {
            result.add(new ExamStatisticsRespVO.ScoreRange().setName(SCORE_RANGE_NAMES[i]).setCount(counts[i]));
        }
        return result;
    }

    /**
     * 构建部门统计：按考生当前所在部门汇总参考、及格人数，及格率与平均分
     *
     * 部门取用户实时所属部门，不使用快照；没有部门的考生归入 {@link #DEPT_ID_NONE}。及格率的分母为已出分（及格、不及格、违纪）的人数
     *
     * @param candidates 考生列表
     * @return 部门统计列表，按考生人数倒序；部门名称由 Controller 拼接
     */
    private List<ExamStatisticsRespVO.Dept> buildDeptList(List<ExamCandidateDO> candidates) {
        // 1. 查询考生当前的部门；用户没有部门时，归到未分配部门
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(
                convertSet(candidates, ExamCandidateDO::getUserId));

        // 2. 按部门汇总
        List<ExamStatisticsRespVO.Dept> result = new ArrayList<>();
        convertMultiMap(candidates, candidate -> getDeptId(userMap.get(candidate.getUserId())))
                .forEach((deptId, deptCandidates) -> {
                    int passCount = countByPassStatus(deptCandidates, ExamPassStatusEnum.PASSED);
                    int finishCount = passCount + countByPassStatus(deptCandidates, ExamPassStatusEnum.FAILED)
                            + countByPassStatus(deptCandidates, ExamPassStatusEnum.VIOLATION);
                    result.add(new ExamStatisticsRespVO.Dept().setDeptId(deptId)
                            .setCandidateCount(deptCandidates.size())
                            .setAttendCount(countAttend(deptCandidates)).setPassCount(passCount)
                            .setPassRate(NumberUtils.percent(passCount, finishCount))
                            .setAvgScore(NumberUtils.average(getScoreList(deptCandidates))));
                });
        result.sort((dept1, dept2) -> dept2.getCandidateCount().compareTo(dept1.getCandidateCount()));
        return result;
    }

    private Long getDeptId(AdminUserRespDTO user) {
        return user != null && user.getDeptId() != null ? user.getDeptId() : DEPT_ID_NONE;
    }

    /**
     * 构建试题统计：按试题汇总作答人数、正确人数、正确率与得分率，并标记是否已勘误
     *
     * 固定试题的题干取试卷中冻结的快照；随机试题只存在于答卷中，题干取题库中的最新内容
     *
     * @param exam 考试
     * @return 试题统计列表，按正确率升序，便于发现错题
     */
    private List<ExamStatisticsRespVO.Question> buildQuestionList(ExamExaminationDO exam) {
        // 1. 按试题汇总；数据库已按试题、判分结果分组
        List<ExamQuestionScoreStatRespBO> scoreStats = answerService.getQuestionScoreStatList(exam.getId());
        Map<Long, List<ExamQuestionScoreStatRespBO>> statMap = convertMultiMap(
                scoreStats, ExamQuestionScoreStatRespBO::getQuestionId);
        List<ExamPaperQuestionDO> paperQuestions = paperService.getPaperQuestionList(exam.getPaperId(), statMap.keySet());
        Map<Long, ExamPaperQuestionDO> paperQuestionMap = convertMap(paperQuestions, ExamPaperQuestionDO::getQuestionId);
        // 随机试题只存在于答卷中，题干取题库中的最新内容
        Map<Long, ExamQuestionDO> questionMap = questionService.getQuestionMap(
                CollUtil.subtract(statMap.keySet(), paperQuestionMap.keySet()));
        Set<Long> correctedQuestionIds = convertSet(CollUtil.emptyIfNull(exam.getCorrections()),
                ExamExaminationDO.Correction::getQuestionId);

        // 2. 拼接结果；正确率低的排在前面，便于发现错题
        List<ExamStatisticsRespVO.Question> result = new ArrayList<>();
        statMap.forEach((questionId, stats) -> {
            long answerCount = stats.stream().mapToLong(ExamQuestionScoreStatRespBO::getCount).sum();
            long rightCount = stats.stream().filter(stat -> ObjUtil.equal(stat.getResult(),
                    ExamAnswerResultEnum.RIGHT.getResult())).mapToLong(ExamQuestionScoreStatRespBO::getCount).sum();
            BigDecimal finalScore = stats.stream().map(ExamQuestionScoreStatRespBO::getFinalScore)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal fullScore = stats.stream().map(ExamQuestionScoreStatRespBO::getFullScore)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            ExamPaperQuestionDO paperQuestion = paperQuestionMap.get(questionId);
            ExamQuestionDO question = questionMap.get(questionId);
            String stem = paperQuestion != null ? paperQuestion.getSnapshot().getStem()
                    : question != null ? question.getStem() : null;
            result.add(new ExamStatisticsRespVO.Question().setQuestionId(questionId)
                    .setQuestionType(stats.get(0).getQuestionType())
                    .setStemText(stem != null ? ExamHtmlUtils.toSummary(stem) : null)
                    .setAnswerCount(answerCount).setRightCount(rightCount)
                    .setRightRate(NumberUtils.percent(rightCount, answerCount))
                    .setScoreRate(NumberUtils.percent(finalScore, fullScore))
                    .setCorrected(correctedQuestionIds.contains(questionId)));
        });
        result.sort((question1, question2) -> question1.getRightRate().compareTo(question2.getRightRate()));
        return result;
    }

    @Override
    public ExamQuestionOptionStatRespVO getQuestionOptionStat(Long examinationId, Long questionId) {
        // 1. 查询试题快照，并叠加勘误；固定试题取试卷中冻结的快照，随机试题只存在于答卷中，取答卷中的快照
        ExamExaminationDO exam = examService.validateExamExists(examinationId);
        ExamQuestionDO.Snapshot snapshot = getQuestionSnapshot(exam, questionId);
        if (snapshot == null) {
            throw exception(EXAM_QUESTION_NOT_EXISTS);
        }
        List<ExamExaminationDO.Correction> corrections = CollUtil.emptyIfNull(exam.getCorrections());
        for (ExamExaminationDO.Correction correction : corrections) {
            if (questionId.equals(correction.getQuestionId()) && correction.getStandardAnswer() != null) {
                snapshot.setStandardAnswer(correction.getStandardAnswer());
            }
        }

        // 2. 统计选项；没有人选择的选项，也需要展示 0
        List<ExamAnswerQuestionDO> questions = answerService.getAnswerQuestionListByExaminationIdAndQuestionId(
                examinationId, questionId, Collections.singletonList(ExamAnswerStatusEnum.FINISHED.getStatus()));
        Map<String, Integer> optionCounts = new LinkedHashMap<>();
        if (ObjUtil.equal(snapshot.getType(), ExamQuestionTypeEnum.JUDGE.getType())) {
            Arrays.asList(ExamQuestionUtils.JUDGE_TRUE, ExamQuestionUtils.JUDGE_FALSE)
                    .forEach(key -> optionCounts.put(key, 0));
        }
        CollUtil.emptyIfNull(snapshot.getOptions()).stream().map(ExamQuestionDO.Option::getKey)
                .forEach(key -> optionCounts.put(key, 0));
        for (ExamAnswerQuestionDO question : questions) {
            CollUtil.emptyIfNull(question.getUserAnswer()).stream().filter(optionCounts::containsKey)
                    .forEach(key -> optionCounts.merge(key, 1, Integer::sum));
        }
        return new ExamQuestionOptionStatRespVO().setQuestionId(questionId).setQuestionType(snapshot.getType())
                .setStem(snapshot.getStem()).setMediaConfig(snapshot.getMediaConfig())
                .setOptions(snapshot.getOptions()).setStandardAnswer(snapshot.getStandardAnswer())
                .setAnswerCount(questions.size()).setOptionCounts(optionCounts)
                .setEmptyCount(filterList(questions, question ->
                        ExamScoreUtils.isEmptyAnswer(question.getUserAnswer())).size());
    }

    /**
     * 获得考试中某道试题的快照
     *
     * 优先取试卷中冻结的固定试题快照；查不到时说明是随机抽取的试题，取任一答卷中的快照
     *
     * @param exam 考试
     * @param questionId 试题编号
     * @return 试题快照；试卷与答卷中都不存在时返回 null
     */
    private ExamQuestionDO.Snapshot getQuestionSnapshot(ExamExaminationDO exam, Long questionId) {
        List<ExamPaperQuestionDO> paperQuestions = paperService.getPaperQuestionList(
                exam.getPaperId(), Collections.singleton(questionId));
        if (CollUtil.isNotEmpty(paperQuestions)) {
            return paperQuestions.get(0).getSnapshot();
        }
        ExamAnswerQuestionDO question = answerService.getAnswerQuestionByExaminationIdAndQuestionId(
                exam.getId(), questionId);
        return question != null ? question.getSnapshot() : null;
    }

    // ========== 答题活跃度 ==========

    @Override
    public ExamAnswerActivityRespVO getAnswerActivity(Long examinationId) {
        // 1. 查询进场、交卷与作答的时间
        ExamExaminationDO exam = examService.validateExamExists(examinationId);
        List<ExamAnswerDO> answers = answerService.getAnswerListByExaminationId(examinationId);
        List<ExamAnswerQuestionDO> questions = answerService.getAnsweredQuestionListByExaminationId(examinationId);
        Map<Long, ExamAnswerDO> answerMap = convertMap(answers, ExamAnswerDO::getId);
        List<LocalDateTime> entryTimes = convertList(answers, ExamAnswerDO::getStartTime);
        List<LocalDateTime> submitTimes = convertList(answers, ExamAnswerDO::getSubmitTime);
        List<LocalDateTime> answerTimes = convertList(questions,
                question -> getAnswerTime(question, answerMap.get(question.getAnswerId())));

        // 2. 计算时间范围：取实际答卷的最早进场、最晚活动时间；没有答卷时，取考试的起止时间
        LocalDateTime beginTime = exam.getStartTime();
        LocalDateTime endTime = exam.getEndTime();
        if (CollUtil.isNotEmpty(answers)) {
            List<LocalDateTime> times = new ArrayList<>(entryTimes);
            times.addAll(submitTimes);
            times.addAll(answerTimes);
            beginTime = Collections.min(times);
            endTime = Collections.max(times);
        }

        // 3. 按时长选择粒度，并把首个时段对齐到粒度的整数倍；末尾刚好多出 1 个时段时，并入最后的时段
        beginTime = beginTime.truncatedTo(ChronoUnit.MINUTES);
        int intervalMinutes = getActivityIntervalMinutes(Duration.between(beginTime,
                endTime.truncatedTo(ChronoUnit.MINUTES)).toMinutes());
        int beginMinutes = beginTime.toLocalTime().toSecondOfDay() / 60;
        beginTime = beginTime.toLocalDate().atStartOfDay()
                .plusMinutes((long) beginMinutes / intervalMinutes * intervalMinutes);
        int bucketCount = (int) Math.min(ACTIVITY_BUCKET_LIMIT,
                Duration.between(beginTime, endTime).toMinutes() / intervalMinutes + 1);

        // 4. 按时段计数
        return new ExamAnswerActivityRespVO().setIntervalMinutes(intervalMinutes)
                .setTimeLabels(buildActivityTimeLabels(beginTime, endTime, intervalMinutes, bucketCount))
                .setEntryCounts(countByBucket(entryTimes, beginTime, intervalMinutes, bucketCount))
                .setSubmitCounts(countByBucket(submitTimes, beginTime, intervalMinutes, bucketCount))
                .setAnswerCounts(countByBucket(answerTimes, beginTime, intervalMinutes, bucketCount));
    }

    /**
     * 获得试题的作答时间：取最后更新时间，最晚不超过交卷时间
     *
     * 交卷判分、人工阅卷、勘误也会刷新更新时间，不能算作考生在交卷后仍在作答
     */
    private LocalDateTime getAnswerTime(ExamAnswerQuestionDO question, ExamAnswerDO answer) {
        if (answer == null) {
            return null;
        }
        LocalDateTime submitTime = answer.getSubmitTime();
        return submitTime != null && question.getUpdateTime().isAfter(submitTime) ? submitTime : question.getUpdateTime();
    }

    /**
     * 获得答题活跃度的时间粒度：2 小时内为 1 分钟，1 天内为 5 分钟，7 天内为 1 小时，更长为 1 天
     *
     * 时段数超过 {@link #ACTIVITY_BUCKET_LIMIT} 时，按基础粒度的整数倍放大
     *
     * @param totalMinutes 总时长，单位：分钟
     * @return 粒度，单位：分钟
     */
    private int getActivityIntervalMinutes(long totalMinutes) {
        int baseMinutes;
        if (totalMinutes <= Duration.ofHours(2).toMinutes()) {
            baseMinutes = 1;
        } else if (totalMinutes <= Duration.ofDays(1).toMinutes()) {
            baseMinutes = 5;
        } else if (totalMinutes <= Duration.ofDays(7).toMinutes()) {
            baseMinutes = 60;
        } else {
            baseMinutes = (int) Duration.ofDays(1).toMinutes();
        }
        int multiple = (int) Math.ceil((double) totalMinutes / baseMinutes / ACTIVITY_BUCKET_LIMIT);
        return baseMinutes * Math.max(multiple, 1);
    }

    /**
     * 构建时段的标签：粒度不小于 1 天时只展示日期，跨天时展示日期与时间，否则只展示时间
     */
    private List<String> buildActivityTimeLabels(LocalDateTime beginTime, LocalDateTime endTime,
                                                 int intervalMinutes, int bucketCount) {
        String pattern;
        if (intervalMinutes >= Duration.ofDays(1).toMinutes()) {
            pattern = DatePattern.NORM_DATE_PATTERN;
        } else if (beginTime.toLocalDate().isEqual(endTime.toLocalDate())) {
            pattern = "HH:mm";
        } else {
            pattern = "MM-dd HH:mm";
        }
        List<String> labels = new ArrayList<>(bucketCount);
        for (int i = 0; i < bucketCount; i++) {
            labels.add(LocalDateTimeUtil.format(beginTime.plusMinutes((long) i * intervalMinutes), pattern));
        }
        return labels;
    }

    private List<Integer> countByBucket(List<LocalDateTime> times, LocalDateTime beginTime,
                                        int intervalMinutes, int bucketCount) {
        List<Integer> counts = new ArrayList<>(Collections.nCopies(bucketCount, 0));
        for (LocalDateTime time : times) {
            int index = (int) Math.min(bucketCount - 1, Duration.between(beginTime, time).toMinutes() / intervalMinutes);
            counts.set(index, counts.get(index) + 1);
        }
        return counts;
    }

    // ========== 作弊与违纪 ==========

    @Override
    public PageResult<ExamCheatEventRespVO> getCheatEventPage(ExamCheatEventPageReqVO pageReqVO) {
        // 1. 校验考试存在
        examService.validateExamExists(pageReqVO.getExaminationId());

        // 2. 查询事件分页，并补充考生编号与事件内容
        PageResult<ExamAnswerEventDO> pageResult = answerService.getCheatEventPage(pageReqVO);
        Map<Long, ExamAnswerDO> answerMap = answerService.getAnswerMap(
                convertSet(pageResult.getList(), ExamAnswerEventDO::getAnswerId));
        List<ExamCheatEventRespVO> list = convertList(pageResult.getList(), event -> {
            ExamCheatEventRespVO respVO = BeanUtils.toBean(event, ExamCheatEventRespVO.class);
            if (event.getPayload() != null) {
                respVO.setMessage(event.getPayload().getMessage());
            }
            MapUtils.findAndThen(answerMap, event.getAnswerId(), answer -> respVO.setUserId(answer.getUserId()));
            return respVO;
        });
        return new PageResult<>(list, pageResult.getTotal());
    }

    // ========== 成绩查询 ==========

    @Override
    public PageResult<ExamScoreRespVO> getScorePage(ExamScorePageReqVO pageReqVO) {
        // 1.1 按部门、姓名或账号，筛选用户
        Set<Long> userIds = getUserIds(pageReqVO.getUserKeyword(), pageReqVO.getDeptId());
        if (userIds != null && CollUtil.isEmpty(userIds)) {
            return PageResult.empty();
        }
        // 1.2 按交卷时间，筛选已完成的答卷；是否为有效答卷，由考生的有效答卷编号匹配
        Set<Long> validAnswerIds = null;
        if (LocalDateTimeUtils.isTimeRangePresent(pageReqVO.getSubmitTime())) {
            List<ExamAnswerDO> answers = answerService.getFinishedAnswerListBySubmitTime(
                    pageReqVO.getExaminationId(), pageReqVO.getSubmitTime());
            validAnswerIds = convertSet(answers, ExamAnswerDO::getId);
        }

        // 2. 查询考生分页，以及对应的考试、有效答卷
        PageResult<ExamCandidateDO> pageResult = candidateService.getScoreCandidatePage(pageReqVO, userIds, validAnswerIds);
        List<ExamCandidateDO> candidates = pageResult.getList();
        Map<Long, ExamExaminationDO> examMap = examService.getExamMap(
                convertSet(candidates, ExamCandidateDO::getExaminationId));
        Map<Long, ExamAnswerDO> answerMap = answerService.getAnswerMap(
                convertSet(candidates, ExamCandidateDO::getValidAnswerId));

        // 3. 拼接结果
        List<ExamScoreRespVO> list = convertList(candidates, candidate -> buildScore(candidate,
                examMap.get(candidate.getExaminationId()), answerMap.get(candidate.getValidAnswerId())));
        return new PageResult<>(list, pageResult.getTotal());
    }

    /**
     * 按姓名或账号、部门（包含下级部门），查询用户编号集合；没有筛选条件时返回 null，和没有匹配的用户区分
     */
    private Set<Long> getUserIds(String userKeyword, Long deptId) {
        if (StrUtil.isBlank(userKeyword) && deptId == null) {
            return null;
        }
        // 1. 查询部门的用户；没有选择部门时查询全部用户，包含已停用的用户，他们的历史成绩仍可查询
        List<AdminUserRespDTO> users;
        if (deptId != null) {
            Set<Long> deptIds = deptApi.getSelfAndChildDeptIdList(Collections.singleton(deptId));
            users = adminUserApi.getUserListByDeptIds(deptIds);
        } else {
            users = new ArrayList<>(adminUserApi.getUserListByStatus(CommonStatusEnum.ENABLE.getStatus()));
            users.addAll(adminUserApi.getUserListByStatus(CommonStatusEnum.DISABLE.getStatus()));
        }

        // 2. 按姓名或账号过滤；用户 API 只支持按昵称模糊查询，所以在内存中匹配
        if (StrUtil.isNotBlank(userKeyword)) {
            users = filterList(users, user -> StrUtil.containsIgnoreCase(user.getNickname(), userKeyword)
                    || StrUtil.containsIgnoreCase(user.getUsername(), userKeyword));
        }
        return convertSet(users, AdminUserRespDTO::getId);
    }

    private ExamScoreRespVO buildScore(ExamCandidateDO candidate, ExamExaminationDO exam, ExamAnswerDO answer) {
        ExamScoreRespVO respVO = BeanUtils.toBean(candidate, ExamScoreRespVO.class);
        if (exam != null) {
            respVO.setExaminationName(exam.getName()).setTotalScore(exam.getFullScore()).setPassScore(exam.getPassScore());
        }
        if (answer != null) {
            respVO.setBestAnswerId(answer.getId()).setSubmitTime(answer.getSubmitTime())
                    .setUsedSeconds(getDurationSeconds(answer)).setSwitchCount(answer.getSwitchCount());
        }
        return respVO;
    }

    // ========== 成绩排名 ==========

    @Override
    public ExamRankRespVO getExamRank(Long examinationId) {
        // 校验存在
        examService.validateExamExists(examinationId);

        // 计算排名
        List<ExamRankRespVO.Item> items = buildRankItemList(examinationId);
        return new ExamRankRespVO().setTotalCount(items.size()).setList(items);
    }

    @Override
    public ExamRankRespVO getExamRankByUserId(Long examinationId, Long userId) {
        // 1. 校验考试已发布或已归档，且排名已公布
        ExamExaminationDO exam = examService.validateExamReleased(examinationId);
        if (!ExamAnswerUtils.isRankVisible(exam)) {
            throw exception(EXAM_RANK_NOT_VISIBLE);
        }

        // 2. 计算全部考生的排名，并标记本人
        List<ExamRankRespVO.Item> items = buildRankItemList(examinationId);
        items.forEach(item -> item.setSelf(ObjUtil.equal(item.getUserId(), userId)));

        // 3. 排行榜只返回前若干条；本人不在其中时，仍然返回本人的名次
        ExamRankRespVO respVO = new ExamRankRespVO().setTotalCount(items.size())
                .setList(CollUtil.sub(items, 0, RANK_LIST_LIMIT));
        ExamRankRespVO.Item selfItem = findFirst(items, ExamRankRespVO.Item::getSelf);
        if (selfItem != null) {
            respVO.setMyRank(selfItem.getRank()).setMyScore(selfItem.getScore())
                    .setMyDurationSeconds(selfItem.getDurationSeconds());
        }
        return respVO;
    }

    /**
     * 构建排名列表：只包含已出分、非违纪的考生
     *
     * 按成绩倒序、用时正序、交卷时间正序、考生编号正序排列；成绩与用时都相同时名次并列，并占用后面的名次，如 1、2、2、4
     *
     * @param examinationId 考试编号
     * @return 排名列表，按名次正序
     */
    private List<ExamRankRespVO.Item> buildRankItemList(Long examinationId) {
        // 1. 查询参与排名的考生，以及他们的有效答卷；先按考生编号排序，后续的稳定排序会保留该顺序
        List<ExamCandidateDO> candidates = candidateService.getCandidateListByExaminationId(examinationId);
        List<ExamCandidateDO> rankCandidates = filterList(candidates, candidate -> candidate.getFinalScore() != null
                && candidate.getValidAnswerId() != null
                && ObjUtil.notEqual(candidate.getPassStatus(), ExamPassStatusEnum.VIOLATION.getStatus()));
        rankCandidates.sort(Comparator.comparing(ExamCandidateDO::getId));
        Map<Long, ExamAnswerDO> answerMap = answerService.getAnswerMap(
                convertSet(rankCandidates, ExamCandidateDO::getValidAnswerId));

        // 2. 拼接并排序；没有用时、交卷时间的排在后面
        List<ExamRankRespVO.Item> items = convertList(rankCandidates,
                candidate -> buildRankItem(candidate, answerMap.get(candidate.getValidAnswerId())));
        items.sort(Comparator.comparing(ExamRankRespVO.Item::getScore, Comparator.reverseOrder())
                .thenComparing(ExamRankRespVO.Item::getDurationSeconds, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(ExamRankRespVO.Item::getSubmitTime, Comparator.nullsLast(Comparator.naturalOrder())));

        // 3. 计算名次
        for (int i = 0; i < items.size(); i++) {
            ExamRankRespVO.Item item = items.get(i);
            ExamRankRespVO.Item prevItem = i > 0 ? items.get(i - 1) : null;
            boolean tied = prevItem != null && item.getScore().compareTo(prevItem.getScore()) == 0
                    && ObjUtil.equal(item.getDurationSeconds(), prevItem.getDurationSeconds());
            item.setRank(tied ? prevItem.getRank() : Integer.valueOf(i + 1));
        }
        return items;
    }

    private ExamRankRespVO.Item buildRankItem(ExamCandidateDO candidate, ExamAnswerDO answer) {
        ExamRankRespVO.Item item = new ExamRankRespVO.Item().setUserId(candidate.getUserId())
                .setScore(candidate.getFinalScore()).setPassStatus(candidate.getPassStatus());
        if (answer != null) {
            item.setSubmitTime(answer.getSubmitTime()).setDurationSeconds(getDurationSeconds(answer));
        }
        return item;
    }

    /**
     * 计算答卷的用时，单位：秒；最小为 0，没有开考或交卷时间时返回 null
     */
    private Long getDurationSeconds(ExamAnswerDO answer) {
        if (answer.getStartTime() == null || answer.getSubmitTime() == null) {
            return null;
        }
        return Math.max(Duration.between(answer.getStartTime(), answer.getSubmitTime()).getSeconds(), 0L);
    }

    // ========== 公共计算 ==========

    private int countAttend(Collection<ExamCandidateDO> candidates) {
        return filterList(candidates, candidate -> candidate.getAttemptCount() > 0).size();
    }

    private int countByPassStatus(Collection<ExamCandidateDO> candidates, ExamPassStatusEnum passStatus) {
        return filterList(candidates, candidate -> ObjUtil.equal(
                candidate.getPassStatus(), passStatus.getStatus())).size();
    }

    /**
     * 查询已出分考生的成绩；违纪考生的成绩固定为 0，不参与分数统计
     */
    private List<BigDecimal> getScoreList(Collection<ExamCandidateDO> candidates) {
        List<BigDecimal> scores = new ArrayList<>();
        for (ExamCandidateDO candidate : candidates) {
            if (candidate.getFinalScore() != null && ObjUtil.notEqual(candidate.getPassStatus(),
                    ExamPassStatusEnum.VIOLATION.getStatus())) {
                scores.add(candidate.getFinalScore());
            }
        }
        return scores;
    }

}
