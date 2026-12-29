package cn.iocoder.yudao.module.exam.controller.admin.portal;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.exam.ExamPortalAnswerDetailRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.exam.ExamPortalAnswerRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.exam.ExamPortalAnswerStartReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.exam.ExamPortalExamOverviewRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.exam.ExamPortalExamRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.exam.ExamPortalPreCheckRespVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamCandidateDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.mark.ExamMarkRecordDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerStatusEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamPortalExamStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamExaminationStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamPassStatusEnum;
import cn.iocoder.yudao.module.exam.service.answer.ExamAnswerService;
import cn.iocoder.yudao.module.exam.service.exam.ExamCandidateService;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationService;
import cn.iocoder.yudao.module.exam.service.mark.ExamMarkService;
import cn.iocoder.yudao.module.exam.service.paper.ExamPaperService;
import cn.iocoder.yudao.module.exam.util.ExamAnswerUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.sumBigDecimal;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - 考生端的我的考试")
@RestController
@RequestMapping("/exam/portal/exam")
@Validated
public class ExamPortalExamController {

    @Resource
    private ExamExaminationService examService;
    @Resource
    private ExamCandidateService candidateService;
    @Resource
    private ExamAnswerService answerService;
    @Resource
    private ExamPaperService paperService;
    @Resource
    private ExamMarkService markService;

    @GetMapping("/get-overview")
    @Operation(summary = "查询我的考试概览")
    @PreAuthorize("@ss.hasPermission('exam:portal-exam:query')")
    public CommonResult<ExamPortalExamOverviewRespVO> getExamOverview() {
        // 1. 查询本人的考试
        List<ExamCandidateDO> candidates = candidateService.getCandidateListByUserId(getLoginUserId());
        Map<Long, ExamExaminationDO> examMap = examService.getExamMap(convertSet(candidates, ExamCandidateDO::getExaminationId));
        Map<Long, List<ExamAnswerDO>> answerMap = answerService.getAnswerListMapByCandidateIds(
                convertSet(candidates, ExamCandidateDO::getId));
        List<ExamPortalExamRespVO> list = new ArrayList<>();
        for (ExamCandidateDO candidate : candidates) {
            ExamExaminationDO exam = examMap.get(candidate.getExaminationId());
            if (exam == null || ObjUtil.equal(exam.getStatus(), ExamExaminationStatusEnum.DRAFT.getStatus())) {
                continue;
            }
            list.add(buildExam(new ExamPortalExamRespVO(), exam, candidate,
                    answerMap.getOrDefault(candidate.getId(), Collections.emptyList())));
        }

        // 2. 统计数量；卡片只展示进行中、待考的考试，按截止时间排序
        List<ExamPortalExamRespVO> answeringList = filterByStatus(list, ExamPortalExamStatusEnum.ANSWERING);
        List<ExamPortalExamRespVO> pendingList = filterByStatus(list, ExamPortalExamStatusEnum.READY,
                ExamPortalExamStatusEnum.RETAKE, ExamPortalExamStatusEnum.NOT_STARTED);
        List<ExamPortalExamRespVO> cards = new ArrayList<>(answeringList);
        cards.addAll(pendingList);
        cards.sort(Comparator.comparing((ExamPortalExamRespVO exam) -> !ObjUtil.equal(exam.getDisplayStatus(),
                ExamPortalExamStatusEnum.ANSWERING.getStatus())).thenComparing(ExamPortalExamRespVO::getEndTime));
        return success(new ExamPortalExamOverviewRespVO().setServerTime(LocalDateTime.now())
                .setAnsweringCount(answeringList.size()).setPendingCount(pendingList.size())
                .setFinishedCount(filterByStatus(list, ExamPortalExamStatusEnum.FINISHED,
                        ExamPortalExamStatusEnum.WAIT_SCORE).size())
                .setPassedCount(filterList(list, exam -> ObjUtil.equal(
                        exam.getPassStatus(), ExamPassStatusEnum.PASSED.getStatus())).size())
                .setExams(cards));
    }

    @GetMapping("/get-pre-check")
    @Operation(summary = "查询考前确认信息")
    @Parameter(name = "examinationId", description = "考试编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:portal-exam:query')")
    public CommonResult<ExamPortalPreCheckRespVO> getPreCheck(@RequestParam("examinationId") Long examinationId) {
        ExamExaminationDO exam = examService.validateExamPublished(examinationId);
        ExamCandidateDO candidate = candidateService.validateCandidate(examinationId, getLoginUserId());
        ExamPortalPreCheckRespVO respVO = buildExam(new ExamPortalPreCheckRespVO(), exam, candidate,
                answerService.getAnswerListByCandidateId(candidate.getId()));
        respVO.setNotice(exam.getNotice())
                .setQuestionCount(paperService.getPaper(exam.getPaperId()).getQuestionCount())
                .setMinSubmitMinutes(exam.getMinSubmitMinutes())
                .setMaxSwitchCount(ExamAnswerUtils.getMaxSwitchCount(exam))
                .setSingleSession(ExamAnswerUtils.isSingleSession(exam));
        return success(respVO);
    }

    @PostMapping("/start-answer")
    @Operation(summary = "开考", description = "返回答卷编号；已有答题中的答卷时，直接返回")
    @PreAuthorize("@ss.hasPermission('exam:portal-exam:query')")
    @ApiAccessLog(requestEnable = false) // 请求包含考场口令，不记录日志
    public CommonResult<Long> startAnswer(@Valid @RequestBody ExamPortalAnswerStartReqVO startReqVO) {
        return success(answerService.startAnswer(getLoginUserId(), startReqVO, ServletUtils.getClientIP()));
    }

    @GetMapping("/answer-page")
    @Operation(summary = "查询我的历史答卷分页")
    @PreAuthorize("@ss.hasPermission('exam:portal-exam:query')")
    public CommonResult<PageResult<ExamPortalAnswerRespVO>> getAnswerPage(@Valid PageParam pageParam) {
        PageResult<ExamAnswerDO> pageResult = answerService.getSubmittedAnswerPage(pageParam, getLoginUserId());
        Map<Long, ExamExaminationDO> examMap = examService.getExamMap(
                convertSet(pageResult.getList(), ExamAnswerDO::getExaminationId));
        return success(new PageResult<>(convertList(pageResult.getList(),
                answer -> buildAnswer(answer, examMap.get(answer.getExaminationId()))), pageResult.getTotal()));
    }

    @GetMapping("/get-answer-detail")
    @Operation(summary = "查询我的答卷详情")
    @Parameter(name = "id", description = "答卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:portal-exam:query')")
    public CommonResult<ExamPortalAnswerDetailRespVO> getAnswerDetail(@RequestParam("id") Long id) {
        // 1. 校验本人的答卷，且成绩已公布
        ExamAnswerDO answer = answerService.validateAnswerVisible(id, getLoginUserId());
        ExamExaminationDO exam = examService.getExam(answer.getExaminationId());

        // 2. 拼接答卷、试题
        boolean answerVisible = examService.isAnswerVisible(exam);
        List<ExamAnswerQuestionDO> questions = answerService.getAnswerQuestionList(id);
        List<ExamMarkRecordDO> records = markService.getMarkRecordListByAnswerId(id);
        ExamPortalAnswerDetailRespVO respVO = BeanUtils.toBean(answer, ExamPortalAnswerDetailRespVO.class);
        respVO.setExamName(exam.getName()).setPassScore(exam.getPassScore()).setAnswerVisible(answerVisible)
                .setAdjusted(!records.isEmpty())
                .setSections(buildSectionList(answer, questions))
                .setQuestions(convertList(questions, question -> buildQuestion(question, answerVisible)));
        return success(respVO);
    }

    // ========== VO 拼装 ==========

    private List<ExamPortalExamRespVO> filterByStatus(List<ExamPortalExamRespVO> list,
                                                      ExamPortalExamStatusEnum... statuses) {
        List<Integer> values = convertList(statuses, ExamPortalExamStatusEnum::getStatus);
        return filterList(list, exam -> values.contains(exam.getDisplayStatus()));
    }

    private <T extends ExamPortalExamRespVO> T buildExam(T respVO, ExamExaminationDO exam, ExamCandidateDO candidate,
                                                         List<ExamAnswerDO> answers) {
        Integer displayStatus = ExamAnswerUtils.getDisplayStatus(exam, candidate, answers);
        respVO.setId(exam.getId()).setName(exam.getName()).setStartTime(exam.getStartTime())
                .setEndTime(ExamAnswerUtils.getCandidateEndTime(exam, candidate))
                .setEntryEndTime(ExamAnswerUtils.getEntryEndTime(exam, candidate))
                .setDurationMinutes(ObjUtil.equal(exam.getDurationMinutes(), ExamExaminationDO.UNLIMITED)
                        ? ExamExaminationDO.UNLIMITED : exam.getDurationMinutes() + candidate.getExtraMinutes())
                .setFullScore(exam.getFullScore()).setPassScore(exam.getPassScore())
                .setAttemptCount(candidate.getAttemptCount())
                .setRemainingCount(ExamAnswerUtils.getRemainingCount(exam, candidate))
                .setPasswordRequired(StrUtil.isNotEmpty(exam.getAccessPassword())).setDisplayStatus(displayStatus);
        if (ObjUtil.equal(displayStatus, ExamPortalExamStatusEnum.ANSWERING.getStatus())) {
            ExamAnswerDO answer = ExamAnswerUtils.getAnsweringAnswer(answers);
            respVO.setAnsweringAnswerId(answer.getId()).setDeadlineTime(answer.getDeadlineTime());
        }
        // 违纪由管理员明确处理，不受公布策略限制
        boolean violation = ObjUtil.equal(candidate.getPassStatus(), ExamPassStatusEnum.VIOLATION.getStatus());
        if (violation || ExamAnswerUtils.isScoreVisible(exam)) {
            respVO.setPassStatus(candidate.getPassStatus()).setFinalScore(candidate.getFinalScore());
        }
        return respVO;
    }

    private ExamPortalAnswerRespVO buildAnswer(ExamAnswerDO answer, ExamExaminationDO exam) {
        boolean scoreVisible = exam != null && ExamAnswerUtils.isFinished(answer) && ExamAnswerUtils.isScoreVisible(exam);
        ExamPortalAnswerRespVO respVO = new ExamPortalAnswerRespVO().setId(answer.getId())
                .setExaminationId(answer.getExaminationId()).setExamName(exam != null ? exam.getName() : null)
                .setAttemptIndex(answer.getAttemptIndex()).setSubmitTime(answer.getSubmitTime())
                .setSubmitType(answer.getSubmitType()).setFullScore(answer.getFullScore())
                .setInvalid(ObjUtil.equal(answer.getStatus(), ExamAnswerStatusEnum.INVALID.getStatus()))
                .setScoreVisible(scoreVisible);
        // 成绩未公布时不返回，不能只依赖前端隐藏
        if (scoreVisible) {
            respVO.setTotalScore(answer.getTotalScore()).setPassed(answer.getPassed());
        }
        return respVO;
    }

    private List<ExamPortalAnswerDetailRespVO.Section> buildSectionList(ExamAnswerDO answer,
                                                                         List<ExamAnswerQuestionDO> questions) {
        ExamPaperDO paper = paperService.getPaper(answer.getPaperId());
        Map<String, List<ExamAnswerQuestionDO>> questionMap = convertMultiMap(
                questions, ExamAnswerQuestionDO::getSectionKey);
        return convertList(paper.getSections(), section -> {
            List<ExamAnswerQuestionDO> sectionQuestions = questionMap.getOrDefault(
                    section.getKey(), Collections.emptyList());
            return new ExamPortalAnswerDetailRespVO.Section().setKey(section.getKey()).setTitle(section.getTitle())
                    .setScore(sumBigDecimal(sectionQuestions, ExamAnswerQuestionDO::getFinalScore))
                    .setFullScore(sumBigDecimal(sectionQuestions, ExamAnswerQuestionDO::getFullScore));
        });
    }

    private ExamPortalAnswerDetailRespVO.Question buildQuestion(ExamAnswerQuestionDO question,
                                                                 boolean answerVisible) {
        ExamQuestionDO.Snapshot snapshot = question.getSnapshot();
        Map<String, ExamQuestionDO.Option> optionMap = convertMap(snapshot.getOptions(), ExamQuestionDO.Option::getKey);
        ExamPortalAnswerDetailRespVO.Question respVO = new ExamPortalAnswerDetailRespVO.Question()
                .setId(question.getId()).setSectionKey(question.getSectionKey()).setSort(question.getSort())
                .setType(question.getQuestionType()).setFullScore(question.getFullScore()).setStem(snapshot.getStem())
                .setOptions(convertList(question.getOptionOrder(), optionMap::get))
                .setUserAnswer(question.getUserAnswer());
        // 答案不可见时，逐题的得分与对错也会泄露答案，因此一并隐藏
        if (answerVisible) {
            respVO.setFinalScore(question.getFinalScore()).setResult(question.getResult())
                    .setScoreRemark(question.getScoreRemark()).setMarkRemark(question.getMarkRemark())
                    .setStandardAnswer(snapshot.getStandardAnswer()).setAnalysis(snapshot.getAnalysis());
        }
        return respVO;
    }

}
