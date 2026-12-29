package cn.iocoder.yudao.module.exam.service.exam;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.util.number.NumberUtils;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.monitor.ExamMonitorSummaryRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamQuestionOptionStatRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamStatisticsRespVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamCandidateDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerResultEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerStatusEnum;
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
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.EXAM_QUESTION_NOT_EXISTS;

/**
 * 考试监控与统计 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class ExamStatisticsServiceImpl implements ExamStatisticsService {

    // TODO DONE @AI：这个 mathutils 是不是就可以了。。。里面枚举下？！；删除私有 HUNDRED，统一复用 yudao-common 的 NumberUtils.ONE_HUNDRED（由 NumberUtils.percent 内部使用）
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
    // TODO DONE @AI：属性注释；已补充 Javadoc
    /**
     * 得分率分段的名称；与 {@link #SCORE_RANGE_MINS} 按下标一一对应，用于成绩分布图的横轴
     */
    private static final String[] SCORE_RANGE_NAMES = {"60% 以下", "60% ~ 70%", "70% ~ 80%", "80% ~ 90%", "90% 及以上"};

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
        return new ExamMonitorSummaryRespVO().setCandidateCount(candidateCount).setNotStartedCount(notStartedCount)
                // 每个考生最多有 1 份答题中的答卷；按人数统计，避免多次考试的考生被重复计算
                .setAnsweringCount(answeringCount).setSubmittedCount(candidateCount - notStartedCount - answeringCount)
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
        return new ExamStatisticsRespVO.Overview().setCandidateCount(candidates.size())
                .setAttendCount(countAttend(candidates))
                // 未开考，且已经不能再进场，才算缺考
                .setAbsentCount(filterList(candidates, candidate -> candidate.getAttemptCount() == 0
                        && now.isAfter(ExamAnswerUtils.getEntryEndTime(exam, candidate))).size())
                .setPassCount(passCount).setFailCount(failCount).setViolationCount(violationCount)
                .setPassRate(NumberUtils.percent(passCount, passCount + failCount + violationCount))
                .setAvgScore(NumberUtils.average(scores)).setMaxScore(CollUtil.isEmpty(scores) ? null : Collections.max(scores))
                .setMinScore(CollUtil.isEmpty(scores) ? null : Collections.min(scores));
    }

    // TODO DONE @AI：方法注释；已补充 Javadoc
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
     * @return 部门统计列表，按考生人数倒序
     */
    private List<ExamStatisticsRespVO.Dept> buildDeptList(List<ExamCandidateDO> candidates) {
        // 1. 查询考生当前的部门；用户没有部门时，归到未分配部门
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(
                convertSet(candidates, ExamCandidateDO::getUserId));
        Map<Long, DeptRespDTO> deptMap = deptApi.getDeptMap(convertSet(userMap.values(), AdminUserRespDTO::getDeptId));

        // 2. 按部门汇总
        List<ExamStatisticsRespVO.Dept> result = new ArrayList<>();
        convertMultiMap(candidates, candidate -> getDeptId(userMap.get(candidate.getUserId())))
                .forEach((deptId, deptCandidates) -> {
                    DeptRespDTO dept = deptMap.get(deptId);
                    int passCount = countByPassStatus(deptCandidates, ExamPassStatusEnum.PASSED);
                    int finishCount = passCount + countByPassStatus(deptCandidates, ExamPassStatusEnum.FAILED)
                            + countByPassStatus(deptCandidates, ExamPassStatusEnum.VIOLATION);
                    result.add(new ExamStatisticsRespVO.Dept().setDeptId(deptId)
                            .setDeptName(dept != null ? dept.getName() : null).setCandidateCount(deptCandidates.size())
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
        Map<Long, List<ExamQuestionScoreStatRespBO>> statMap = convertMultiMap(
                answerService.getQuestionScoreStatList(exam.getId()), ExamQuestionScoreStatRespBO::getQuestionId);
        Map<Long, ExamPaperQuestionDO> paperQuestionMap = convertMap(paperService.getPaperQuestionList(
                exam.getPaperId(), statMap.keySet()), ExamPaperQuestionDO::getQuestionId);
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
                .setStem(snapshot.getStem()).setOptions(snapshot.getOptions()).setStandardAnswer(snapshot.getStandardAnswer())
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
