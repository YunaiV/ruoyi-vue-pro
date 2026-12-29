package cn.iocoder.yudao.module.exam.controller.admin.portal;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamRankRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.exam.ExamPortalExamOverviewRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.exam.ExamPortalExamRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.exam.ExamPortalPreCheckRespVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamCandidateDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperDO;
import cn.iocoder.yudao.module.exam.enums.answer.ExamPortalExamStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamExaminationStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamPassStatusEnum;
import cn.iocoder.yudao.module.exam.service.answer.ExamAnswerService;
import cn.iocoder.yudao.module.exam.service.exam.ExamCandidateService;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationService;
import cn.iocoder.yudao.module.exam.service.exam.ExamStatisticsService;
import cn.iocoder.yudao.module.exam.service.paper.ExamPaperService;
import cn.iocoder.yudao.module.exam.util.ExamAnswerUtils;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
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
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - EXAM 考试中心 - 我的考试")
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
    private ExamStatisticsService statisticsService;

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private DeptApi deptApi;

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
        List<ExamAnswerDO> answers = answerService.getAnswerListByCandidateId(candidate.getId());
        ExamPaperDO paper = paperService.getPaper(exam.getPaperId());
        ExamPortalPreCheckRespVO respVO = buildExam(new ExamPortalPreCheckRespVO(), exam, candidate, answers);
        respVO.setNotice(exam.getNotice()).setQuestionCount(paper != null ? paper.getQuestionCount() : null)
                .setMinSubmitMinutes(exam.getMinSubmitMinutes())
                .setMaxSwitchCount(ExamAnswerUtils.getMaxSwitchCount(exam))
                .setSingleSession(ExamAnswerUtils.isSingleSession(exam));
        return success(respVO);
    }

    @GetMapping("/get-rank")
    @Operation(summary = "查询考试的成绩排名")
    @Parameter(name = "examinationId", description = "考试编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:portal-exam:query')")
    public CommonResult<ExamRankRespVO> getExamRank(@RequestParam("examinationId") Long examinationId) {
        // 1. 校验考试已发布或已归档，且本人是该场考试的考生
        Long userId = getLoginUserId();
        examService.validateExamReleased(examinationId);
        candidateService.validateCandidate(examinationId, userId);

        // 2. 查询排名；排名未公布时，由 Service 抛出异常
        ExamRankRespVO respVO = statisticsService.getExamRankByUserId(examinationId, userId);
        fillRankUser(respVO.getList());
        return success(respVO);
    }

    // ========== VO 拼装 ==========

    /**
     * 填充排行榜的考生姓名与部门名称；用户或部门已删除时留空
     */
    private void fillRankUser(List<ExamRankRespVO.Item> items) {
        if (CollUtil.isEmpty(items)) {
            return;
        }
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(items, ExamRankRespVO.Item::getUserId));
        Map<Long, DeptRespDTO> deptMap = deptApi.getDeptMap(convertSet(userMap.values(), AdminUserRespDTO::getDeptId));
        items.forEach(item -> MapUtils.findAndThen(userMap, item.getUserId(), user -> {
            item.setNickname(user.getNickname());
            MapUtils.findAndThen(deptMap, user.getDeptId(), dept -> item.setDeptName(dept.getName()));
        }));
    }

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
        // 成绩公布后，返回及格状态与最终成绩；违纪由管理员明确处理，未公布时也返回及格状态，但不返回成绩
        if (ExamAnswerUtils.isScoreVisible(exam)) {
            respVO.setPassStatus(candidate.getPassStatus()).setFinalScore(candidate.getFinalScore());
        } else if (ObjUtil.equal(candidate.getPassStatus(), ExamPassStatusEnum.VIOLATION.getStatus())) {
            respVO.setPassStatus(candidate.getPassStatus());
        }
        return respVO;
    }

}
