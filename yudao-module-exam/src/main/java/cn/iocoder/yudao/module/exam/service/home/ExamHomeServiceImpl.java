package cn.iocoder.yudao.module.exam.service.home;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.exam.controller.admin.home.vo.ExamHomeRespVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamExaminationDisplayStatusEnum;
import cn.iocoder.yudao.module.exam.service.answer.ExamAnswerService;
import cn.iocoder.yudao.module.exam.service.answer.bo.ExamMarkingStatRespBO;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankService;
import cn.iocoder.yudao.module.exam.service.certificate.ExamCertificateService;
import cn.iocoder.yudao.module.exam.service.exam.ExamCandidateService;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationService;
import cn.iocoder.yudao.module.exam.service.question.ExamQuestionService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;

/**
 * 考试首页 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class ExamHomeServiceImpl implements ExamHomeService {

    // TODO @AI：permission constants 噢；
    private static final String PERMISSION_EXAM = "exam:examination:query";
    private static final String PERMISSION_MARK_ALL = "exam:mark:query-all";

    /**
     * 趋势的天数；不开放为参数，避免查询过多数据
     */
    private static final int TREND_DAYS = 30;
    /**
     * 待办列表的最大数量
     */
    private static final int TODO_LIMIT = 5;

    @Resource
    private ExamExaminationService examService;
    @Resource
    private ExamCandidateService candidateService;
    @Resource
    private ExamAnswerService answerService;
    @Resource
    private ExamBankService bankService;
    @Resource
    private ExamQuestionService questionService;
    @Resource
    private ExamCertificateService certificateService;
    @Resource
    private SecurityFrameworkService securityFrameworkService;

    @Override
    public ExamHomeRespVO getHome(Long userId) {
        // 1. 待阅卷
        ExamHomeRespVO respVO = new ExamHomeRespVO();
        boolean markingQueryAll = securityFrameworkService.hasPermission(PERMISSION_MARK_ALL);
        List<ExamMarkingStatRespBO> markingStats = getMarkingStatList(userId, markingQueryAll);
        respVO.setMarkingQueryAll(markingQueryAll)
                .setMarkingCount(markingStats.stream().mapToLong(ExamMarkingStatRespBO::getCount).sum())
                .setMarkingExams(buildMarkingExamList(markingStats));
        if (!securityFrameworkService.hasPermission(PERMISSION_EXAM)) {
            return respVO;
        }

        // 2. 进行中的考试；个人延期的考生也可能在答题，因此答题人数按答卷状态统计
        List<ExamExaminationDO> ongoingExams = examService.getExamListByDisplayStatus(
                ExamExaminationDisplayStatusEnum.ONGOING.getStatus());
        respVO.setOngoingExamCount(ongoingExams.size()).setOngoingExams(buildOngoingExamList(ongoingExams))
                .setAnsweringCount(answerService.getAnswerCountByStatus(ExamAnswerStatusEnum.ANSWERING.getStatus()));
        // 3. 试题
        List<ExamBankDO> banks = bankService.getEnableBankList();
        respVO.setBankCount(banks.size()).setQuestionCount(questionService.getEnableQuestionCountMapByBankIds(
                convertSet(banks, ExamBankDO::getId)).values().stream().mapToLong(Long::longValue).sum());
        // 4. 证书
        LocalDateTime monthTime = LocalDate.now().withDayOfMonth(1).atStartOfDay();
        respVO.setMonthCertificateCount(certificateService.getValidCertificateCountByIssueTime(
                        monthTime, monthTime.plusMonths(1)))
                .setExpiringCertificateCount(certificateService.getExpiringCertificateCount());
        // 5. 趋势
        return respVO.setTrends(buildTrendList());
    }

    /**
     * 构建近 30 天的趋势；没有交卷的日期补 0
     */
    private List<ExamHomeRespVO.Trend> buildTrendList() {
        LocalDate today = LocalDate.now();
        LocalDate beginDate = today.minusDays(TREND_DAYS - 1);
        Map<LocalDate, ExamHomeRespVO.Trend> trendMap = answerService.getAnswerTrendMap(
                beginDate.atStartOfDay(), today.plusDays(1).atStartOfDay());
        List<ExamHomeRespVO.Trend> result = new ArrayList<>();
        for (LocalDate date = beginDate; !date.isAfter(today); date = date.plusDays(1)) {
            ExamHomeRespVO.Trend trend = trendMap.get(date);
            result.add(trend != null ? trend : new ExamHomeRespVO.Trend().setDate(date.toString())
                    .setSubmitCount(0L).setFinishedCount(0L));
        }
        return result;
    }

    // TODO @AI：方法注释；
    private List<ExamHomeRespVO.OngoingExam> buildOngoingExamList(List<ExamExaminationDO> ongoingExams) {
        List<ExamExaminationDO> exams = new ArrayList<>(ongoingExams);
        exams.sort(Comparator.comparing(ExamExaminationDO::getEndTime));
        exams = CollUtil.sub(exams, 0, TODO_LIMIT);
        Set<Long> examinationIds = convertSet(exams, ExamExaminationDO::getId);
        Map<Long, Long> candidateCountMap = candidateService.getCandidateCountMapByExaminationIds(examinationIds);
        Map<Long, Map<Integer, Long>> answerCountMap = answerService.getAnswerCountMapByExaminationIds(examinationIds);
        return convertList(exams, exam -> {
            Map<Integer, Long> countMap = answerCountMap.getOrDefault(exam.getId(), Collections.emptyMap());
            long answeringCount = countMap.getOrDefault(ExamAnswerStatusEnum.ANSWERING.getStatus(), 0L);
            long submittedCount = countMap.getOrDefault(ExamAnswerStatusEnum.MARKING.getStatus(), 0L)
                    + countMap.getOrDefault(ExamAnswerStatusEnum.FINISHED.getStatus(), 0L);
            return new ExamHomeRespVO.OngoingExam().setId(exam.getId()).setName(exam.getName())
                    .setEndTime(exam.getEndTime()).setAnsweringCount(answeringCount)
                    .setCandidateCount(candidateCountMap.getOrDefault(exam.getId(), 0L))
                    .setSubmittedCount(submittedCount);
        });
    }

    // TODO @AI：方法注释；
    private List<ExamHomeRespVO.MarkingExam> buildMarkingExamList(List<ExamMarkingStatRespBO> markingStats) {
        List<ExamMarkingStatRespBO> stats = new ArrayList<>(markingStats);
        stats.sort(Comparator.comparing(ExamMarkingStatRespBO::getFirstSubmitTime));
        stats = CollUtil.sub(stats, 0, TODO_LIMIT);
        Map<Long, ExamExaminationDO> examMap = examService.getExamMap(convertSet(stats, ExamMarkingStatRespBO::getExaminationId));
        return convertList(stats, stat -> new ExamHomeRespVO.MarkingExam().setId(stat.getExaminationId())
                .setName(examMap.get(stat.getExaminationId()).getName()).setMarkingCount(stat.getCount())
                .setFirstSubmitTime(stat.getFirstSubmitTime()));
    }

    /**
     * 查询待阅卷统计；没有“查看全部”权限时，只统计本人负责的考试
     */
    private List<ExamMarkingStatRespBO> getMarkingStatList(Long userId, boolean queryAll) {
        List<ExamMarkingStatRespBO> stats = answerService.getMarkingStatList();
        if (queryAll) {
            return stats;
        }
        Set<Long> examinationIds = examService.getExaminationIdsByMarkerUserId(userId);
        return filterList(stats, stat -> examinationIds.contains(stat.getExaminationId()));
    }

}
