package cn.iocoder.yudao.module.exam.controller.admin.home;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.exam.controller.admin.home.vo.ExamHomeRespVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.enums.ExamPermissionConstants;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamExaminationDisplayStatusEnum;
import cn.iocoder.yudao.module.exam.enums.favorite.ExamFavoriteBizTypeEnum;
import cn.iocoder.yudao.module.exam.service.answer.ExamAnswerService;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankService;
import cn.iocoder.yudao.module.exam.service.certificate.ExamCertificateService;
import cn.iocoder.yudao.module.exam.service.exam.ExamCandidateService;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationService;
import cn.iocoder.yudao.module.exam.service.favorite.ExamUserFavoriteService;
import cn.iocoder.yudao.module.exam.service.practice.ExamPracticeService;
import cn.iocoder.yudao.module.exam.service.question.ExamQuestionService;
import cn.iocoder.yudao.module.exam.util.ExamHomeUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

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
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - EXAM 首页")
@RestController
@RequestMapping("/exam/home")
@Validated
public class ExamHomeController {

    /**
     * 趋势的天数；不开放为参数，避免查询过多数据
     */
    private static final int TREND_DAYS = 30;
    /**
     * 待办列表的最大数量
     */
    private static final int TODO_LIMIT = 5;
    /**
     * 热门考试、热门题库的最大数量
     */
    private static final int HOT_LIMIT = 5;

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
    private ExamPracticeService practiceService;
    @Resource
    private ExamUserFavoriteService userFavoriteService;
    @Resource
    private SecurityFrameworkService securityFrameworkService;

    @GetMapping("/get-summary")
    @Operation(summary = "查询首页汇总", description = "包含指标、近 30 天趋势、待办与热度排行")
    @PreAuthorize("@ss.hasPermission('exam:home:query')")
    public CommonResult<ExamHomeRespVO> getHomeSummary() {
        // 1. 待阅卷
        ExamHomeRespVO respVO = new ExamHomeRespVO();
        boolean markingQueryAll = securityFrameworkService.hasPermission(ExamPermissionConstants.MARK_QUERY_ALL);
        List<ExamHomeRespVO.MarkingExam> markingExams = getMarkingExamList(getLoginUserId(), markingQueryAll);
        respVO.setMarkingQueryAll(markingQueryAll)
                .setMarkingCount(markingExams.stream().mapToLong(ExamHomeRespVO.MarkingExam::getMarkingCount).sum())
                .setMarkingExams(buildMarkingExamList(markingExams));
        if (!securityFrameworkService.hasPermission(ExamPermissionConstants.EXAMINATION_QUERY)) {
            return success(respVO);
        }

        // 2. 进行中的考试；个人延期的考生也可能在答题，因此答题人数按答卷状态统计
        List<ExamExaminationDO> ongoingExams = examService.getExamListByDisplayStatus(
                ExamExaminationDisplayStatusEnum.ONGOING.getStatus());
        Long answeringCount = answerService.getAnswerCountByStatus(ExamAnswerStatusEnum.ANSWERING.getStatus());
        respVO.setOngoingExamCount(ongoingExams.size()).setOngoingExams(buildOngoingExamList(ongoingExams))
                .setAnsweringCount(answeringCount);
        // 3. 试题
        List<ExamBankDO> banks = bankService.getEnableBankList();
        Map<Long, Long> questionCountMap = questionService.getEnableQuestionCountMapByBankIds(
                convertSet(banks, ExamBankDO::getId));
        respVO.setBankCount(banks.size())
                .setQuestionCount(questionCountMap.values().stream().mapToLong(Long::longValue).sum());
        // 4. 证书
        LocalDateTime monthTime = LocalDate.now().withDayOfMonth(1).atStartOfDay();
        Long monthCertificateCount = certificateService.getValidCertificateCountByIssueTime(
                monthTime, monthTime.plusMonths(1));
        Long expiringCertificateCount = certificateService.getExpiringCertificateCount();
        respVO.setMonthCertificateCount(monthCertificateCount).setExpiringCertificateCount(expiringCertificateCount);
        // 5. 趋势
        respVO.setTrends(buildTrendList());
        // 6. 热度排行
        respVO.setHotExams(buildHotExamList()).setHotBanks(buildHotBankList(banks));
        return success(respVO);
    }

    /**
     * 查询待阅卷统计；没有“查看全部”权限时，只统计本人负责的考试
     */
    private List<ExamHomeRespVO.MarkingExam> getMarkingExamList(Long userId, boolean queryAll) {
        List<ExamHomeRespVO.MarkingExam> markingExams = answerService.getMarkingStatList();
        if (queryAll) {
            return markingExams;
        }
        Set<Long> examinationIds = examService.getExaminationIdsByMarkerUserId(userId);
        return filterList(markingExams, exam -> examinationIds.contains(exam.getId()));
    }

    // ========== VO 拼装 ==========

    /**
     * 构建近 30 天的趋势；没有交卷的日期补 0
     */
    private List<ExamHomeRespVO.Trend> buildTrendList() {
        LocalDate today = LocalDate.now();
        LocalDate beginDate = today.minusDays(TREND_DAYS - 1);
        Map<LocalDate, ExamHomeRespVO.Trend> trendMap = answerService.getAnswerTrendMap(
                beginDate.atStartOfDay(), today.plusDays(1).atStartOfDay());
        List<ExamHomeRespVO.Trend> result = new ArrayList<>();
        for (LocalDate date = beginDate; LocalDateTimeUtils.isBeforeOrEqual(date, today); date = date.plusDays(1)) {
            ExamHomeRespVO.Trend trend = trendMap.get(date);
            result.add(trend != null ? trend : new ExamHomeRespVO.Trend().setDate(date.toString())
                    .setSubmitCount(0L).setFinishedCount(0L));
        }
        return result;
    }

    /**
     * 构建进行中的考试列表：按截止时间升序取前 5 场，统计应考人数、答题中与已交卷份数
     */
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

    /**
     * 构建热门考试列表：只统计已发布、已归档的考试
     */
    private List<ExamHomeRespVO.HotExam> buildHotExamList() {
        List<ExamExaminationDO> exams = examService.getPublishedExamList();
        Map<Long, Long> attemptUserCountMap = answerService.getAttemptUserCountMap();
        Map<Long, Long> favoriteCountMap = userFavoriteService.getFavoriteCountMapByBizType(
                ExamFavoriteBizTypeEnum.EXAM.getType());
        return ExamHomeUtils.getHotExamList(exams, attemptUserCountMap, favoriteCountMap, HOT_LIMIT);
    }

    /**
     * 构建热门题库列表：只统计启用且开放刷题的题库
     */
    private List<ExamHomeRespVO.HotBank> buildHotBankList(List<ExamBankDO> enableBanks) {
        List<ExamBankDO> banks = filterList(enableBanks, bank -> Boolean.TRUE.equals(bank.getPracticeEnabled()));
        Map<Long, Long> practiceUserCountMap = practiceService.getPracticeUserCountMap();
        Map<Long, Long> favoriteCountMap = userFavoriteService.getFavoriteCountMapByBizType(
                ExamFavoriteBizTypeEnum.BANK.getType());
        return ExamHomeUtils.getHotBankList(banks, practiceUserCountMap, favoriteCountMap, HOT_LIMIT);
    }

    /**
     * 构建待阅卷的考试列表：按最早交卷时间升序取前 5 场，优先处理等待最久的考试
     */
    private List<ExamHomeRespVO.MarkingExam> buildMarkingExamList(List<ExamHomeRespVO.MarkingExam> markingExams) {
        List<ExamHomeRespVO.MarkingExam> exams = new ArrayList<>(markingExams);
        exams.sort(Comparator.comparing(ExamHomeRespVO.MarkingExam::getFirstSubmitTime));
        exams = CollUtil.sub(exams, 0, TODO_LIMIT);
        Map<Long, ExamExaminationDO> examMap = examService.getExamMap(convertSet(exams, ExamHomeRespVO.MarkingExam::getId));
        exams.forEach(exam -> MapUtils.findAndThen(examMap, exam.getId(), examination -> exam.setName(examination.getName())));
        return exams;
    }

}
