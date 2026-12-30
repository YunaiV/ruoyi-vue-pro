package cn.iocoder.yudao.module.exam.controller.admin.mark;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.exam.ExamExaminationRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamAnswerDetailRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamCorrectionResultRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamCorrectionSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkAdjustReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkAdjustRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkAnswerRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkClaimReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkRecordRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkReturnReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkScoreReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.mark.ExamMarkRecordDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.enums.ExamPermissionConstants;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerStatusEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamQuestionMarkStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamExaminationStatusEnum;
import cn.iocoder.yudao.module.exam.service.answer.ExamAnswerService;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationService;
import cn.iocoder.yudao.module.exam.service.mark.ExamMarkService;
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
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSetByFlatMap;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - EXAM 阅卷")
@RestController
@RequestMapping("/exam/mark")
@Validated
public class ExamMarkController {

    @Resource
    private ExamMarkService markService;
    @Resource
    private ExamAnswerService answerService;
    @Resource
    private ExamExaminationService examService;
    @Resource
    private ExamPaperService paperService;

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private DeptApi deptApi;

    @Resource
    private SecurityFrameworkService securityFrameworkService;

    @GetMapping("/exam-simple-list")
    @Operation(summary = "查询可以阅卷的考试精简列表")
    @PreAuthorize("@ss.hasPermission('exam:mark:query')")
    public CommonResult<List<ExamExaminationRespVO>> getMarkExamSimpleList() {
        List<ExamExaminationDO> exams = markService.getMarkExamList(isQueryAll(), getLoginUserId());
        return success(convertList(exams, exam -> new ExamExaminationRespVO()
                .setId(exam.getId()).setName(exam.getName()).setStatus(exam.getStatus())
                .setMarkStartTime(exam.getMarkStartTime()).setMarkEndTime(exam.getMarkEndTime())));
    }

    @GetMapping("/answer-page")
    @Operation(summary = "查询阅卷的答卷分页")
    @PreAuthorize("@ss.hasPermission('exam:mark:query')")
    public CommonResult<PageResult<ExamMarkAnswerRespVO>> getMarkAnswerPage(@Valid ExamMarkPageReqVO pageReqVO) {
        PageResult<ExamAnswerDO> pageResult = markService.getMarkAnswerPage(pageReqVO, getLoginUserId(), isQueryAll());
        return success(buildMarkAnswerPage(pageResult));
    }

    @GetMapping("/get-detail")
    @Operation(summary = "查询阅卷的答卷详情")
    @Parameter(name = "answerId", description = "答卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:mark:query')")
    public CommonResult<ExamAnswerDetailRespVO> getMarkAnswerDetail(@RequestParam("answerId") Long answerId) {
        ExamAnswerDO answer = markService.getMarkAnswer(answerId, getLoginUserId(), isQueryAll());
        return success(buildMarkAnswerDetail(answer));
    }

    @GetMapping("/get-answer-detail")
    @Operation(summary = "查询管理员的答卷详情")
    @Parameter(name = "id", description = "答卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:examination:query')")
    public CommonResult<ExamAnswerDetailRespVO> getAnswerDetail(@RequestParam("id") Long id) {
        ExamAnswerDO answer = answerService.getAnswer(id);
        return success(buildAnswerDetail(answer));
    }

    @PostMapping("/claim")
    @Operation(summary = "领取答卷", description = "不指定答卷时，按交卷时间自动领取 1 份；返回领取的答卷编号")
    @PreAuthorize("@ss.hasPermission('exam:mark:score')")
    public CommonResult<Long> claimAnswer(@Valid @RequestBody ExamMarkClaimReqVO claimReqVO) {
        return success(markService.claimAnswer(claimReqVO, getLoginUserId(), isQueryAll()));
    }

    @PostMapping("/release")
    @Operation(summary = "将答卷退回卷池", description = "只支持已领取、待阅卷的答卷")
    @Parameter(name = "answerId", description = "答卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:mark:score')")
    public CommonResult<Boolean> releaseAnswer(@RequestParam("answerId") Long answerId) {
        markService.releaseAnswer(answerId, getLoginUserId(), isQueryAll());
        return success(true);
    }

    @PutMapping("/score")
    @Operation(summary = "单题打分")
    @PreAuthorize("@ss.hasPermission('exam:mark:score')")
    public CommonResult<Boolean> scoreQuestion(@Valid @RequestBody ExamMarkScoreReqVO scoreReqVO) {
        markService.scoreQuestion(scoreReqVO, getLoginUserId(), isQueryAll());
        return success(true);
    }

    @PutMapping("/finish")
    @Operation(summary = "完成阅卷")
    @Parameter(name = "answerId", description = "答卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:mark:score')")
    public CommonResult<Boolean> finishAnswer(@RequestParam("answerId") Long answerId) {
        markService.finishAnswer(answerId, getLoginUserId(), isQueryAll());
        return success(true);
    }

    @PutMapping("/adjust")
    @Operation(summary = "改分")
    @PreAuthorize("@ss.hasPermission('exam:mark:adjust')")
    public CommonResult<ExamMarkAdjustRespVO> adjustScore(@Valid @RequestBody ExamMarkAdjustReqVO adjustReqVO) {
        return success(markService.adjustScore(adjustReqVO, getLoginUserId()));
    }

    @PutMapping("/return-remark")
    @Operation(summary = "退回重阅", description = "只支持已完成人工阅卷的答卷")
    @PreAuthorize("@ss.hasPermission('exam:mark:adjust')")
    public CommonResult<Boolean> returnRemark(@Valid @RequestBody ExamMarkReturnReqVO returnReqVO) {
        markService.returnRemark(returnReqVO, getLoginUserId());
        return success(true);
    }

    @PutMapping("/publish-score")
    @Operation(summary = "单份公布成绩", description = "只支持已完成的答卷")
    @Parameter(name = "answerId", description = "答卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:mark:adjust')")
    public CommonResult<Boolean> publishAnswerScore(@RequestParam("answerId") Long answerId) {
        markService.publishAnswerScore(answerId);
        return success(true);
    }

    @PostMapping("/create-correction")
    @Operation(summary = "执行勘误", description = "对已交卷的答卷重新判分")
    @PreAuthorize("@ss.hasPermission('exam:examination:correct')")
    public CommonResult<ExamCorrectionResultRespVO> createCorrection(
            @Valid @RequestBody ExamCorrectionSaveReqVO reqVO) {
        return success(markService.createCorrection(reqVO, getLoginUserId()));
    }

    @GetMapping("/record-list")
    @Operation(summary = "查询答卷的阅卷流水列表")
    @Parameter(name = "answerId", description = "答卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:examination:query')")
    public CommonResult<List<ExamMarkRecordRespVO>> getMarkRecordList(@RequestParam("answerId") Long answerId) {
        List<ExamMarkRecordDO> list = markService.getMarkRecordListByAnswerId(answerId);
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(
                convertSet(list, ExamMarkRecordDO::getOperatorUserId));
        return success(BeanUtils.toBean(list, ExamMarkRecordRespVO.class, record ->
                MapUtils.findAndThen(userMap, record.getOperatorUserId(),
                        user -> record.setOperatorUserName(user.getNickname()))));
    }

    private boolean isQueryAll() {
        return securityFrameworkService.hasPermission(ExamPermissionConstants.MARK_QUERY_ALL);
    }

    // ========== VO 拼装 ==========

    /**
     * 拼装阅卷的答卷分页：补充考试名称、成绩是否公布、阅卷人、待阅与人工阅卷的试题数量；匿名阅卷时，不返回考生姓名与部门
     *
     * @param pageResult 答卷分页
     * @return 阅卷的答卷分页
     */
    private PageResult<ExamMarkAnswerRespVO> buildMarkAnswerPage(PageResult<ExamAnswerDO> pageResult) {
        if (CollUtil.isEmpty(pageResult.getList())) {
            return PageResult.empty(pageResult.getTotal());
        }
        // 1. 查询考试、考生与阅卷人、部门，以及各阅卷状态的试题数量
        List<ExamAnswerDO> answers = pageResult.getList();
        Map<Long, ExamExaminationDO> examMap = examService.getExamMap(convertSet(answers, ExamAnswerDO::getExaminationId));
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSetByFlatMap(answers,
                answer -> Stream.of(answer.getUserId(), answer.getMarkerUserId())));
        Map<Long, DeptRespDTO> deptMap = deptApi.getDeptMap(convertSet(userMap.values(), AdminUserRespDTO::getDeptId));
        Map<Long, Map<Integer, Long>> countMap = answerService.getAnswerQuestionMarkStatusCountMap(
                convertSet(answers, ExamAnswerDO::getId));

        // 2. 拼装 VO
        List<ExamMarkAnswerRespVO> list = convertList(answers, answer -> {
            // 2.1 考试与试题数量
            Map<Integer, Long> counts = countMap.getOrDefault(answer.getId(), Collections.emptyMap());
            long pendingCount = counts.getOrDefault(ExamQuestionMarkStatusEnum.PENDING.getStatus(), 0L);
            ExamMarkAnswerRespVO respVO = BeanUtils.toBean(answer, ExamMarkAnswerRespVO.class).setPendingCount(pendingCount)
                    .setManualCount(pendingCount + counts.getOrDefault(ExamQuestionMarkStatusEnum.MANUAL.getStatus(), 0L));
            MapUtils.findAndThen(examMap, answer.getExaminationId(),
                    exam -> respVO.setExamName(exam.getName()).setAnonymous(exam.getAnonymousMark())
                            .setScoreVisibleType(exam.getScoreVisibleType())
                            .setScorePublished(ExamAnswerUtils.isScoreVisible(exam, answer)));
            // 2.2 阅卷人
            MapUtils.findAndThen(userMap, answer.getMarkerUserId(),
                    user -> respVO.setMarkerUserName(user.getNickname()));
            // 2.3 考生；匿名阅卷、考试已删除时不返回
            if (Boolean.FALSE.equals(respVO.getAnonymous())) {
                MapUtils.findAndThen(userMap, answer.getUserId(), user -> {
                    respVO.setNickname(user.getNickname());
                    MapUtils.findAndThen(deptMap, user.getDeptId(), dept -> respVO.setDeptName(dept.getName()));
                });
            }
            return respVO;
        });
        return new PageResult<>(list, pageResult.getTotal());
    }

    /**
     * 拼装阅卷人的答卷详情：只返回打分需要的信息，不返回总分、及格线，避免影响打分；匿名阅卷时，不返回考生信息
     *
     * @param answer 答卷，已校验阅卷权限
     * @return 答卷详情
     */
    private ExamAnswerDetailRespVO buildMarkAnswerDetail(ExamAnswerDO answer) {
        // 1. 答卷信息；待阅卷、没有被其他阅卷人领取，且在阅卷时间内，才可以批改；考试已删除时，按匿名处理
        ExamExaminationDO exam = examService.getExam(answer.getExaminationId());
        boolean anonymous = exam == null || Boolean.TRUE.equals(exam.getAnonymousMark());
        ExamAnswerDetailRespVO respVO = new ExamAnswerDetailRespVO().setId(answer.getId())
                .setStartTime(answer.getStartTime()).setSubmitTime(answer.getSubmitTime())
                .setSubmitType(answer.getSubmitType()).setStatus(answer.getStatus())
                .setMarkStatus(answer.getMarkStatus()).setFullScore(answer.getFullScore()).setAnonymous(anonymous)
                .setEditable(exam != null && markService.isAnswerEditable(exam, answer, getLoginUserId(), isQueryAll()));
        // 2. 考生信息；匿名阅卷时不返回
        if (!anonymous) {
            fillCandidate(respVO, answer);
        }
        // 3. 大题与试题
        fillQuestions(respVO, exam, answer);
        return respVO;
    }

    /**
     * 拼装管理员的答卷详情：返回完整成绩与考生信息；已发布考试的已完成答卷，才可以改分
     *
     * @param answer 答卷
     * @return 答卷详情；答卷不存在时返回 null
     */
    private ExamAnswerDetailRespVO buildAnswerDetail(ExamAnswerDO answer) {
        if (answer == null) {
            return null;
        }
        // 1. 答卷信息与是否可以改分
        ExamExaminationDO exam = examService.getExam(answer.getExaminationId());
        boolean editable = exam != null && ObjUtil.equal(exam.getStatus(), ExamExaminationStatusEnum.PUBLISHED.getStatus())
                && ObjUtil.equal(answer.getStatus(), ExamAnswerStatusEnum.FINISHED.getStatus());
        ExamAnswerDetailRespVO respVO = BeanUtils.toBean(answer, ExamAnswerDetailRespVO.class)
                .setAnonymous(false).setEditable(editable)
                .setPassScore(exam != null ? exam.getPassScore() : null)
                .setScoreVisibleType(exam != null ? exam.getScoreVisibleType() : null)
                .setScorePublished(exam != null && ExamAnswerUtils.isScoreVisible(exam, answer));
        // 2. 考生信息、大题与试题
        fillCandidate(respVO, answer);
        fillQuestions(respVO, exam, answer);
        return respVO;
    }

    /**
     * 填充考生信息：第几次作答、姓名与部门；用户或部门已删除时，只留空对应字段，不影响查看答卷
     *
     * @param respVO 答卷详情
     * @param answer 答卷
     */
    private void fillCandidate(ExamAnswerDetailRespVO respVO, ExamAnswerDO answer) {
        respVO.setAttemptIndex(answer.getAttemptIndex());
        AdminUserRespDTO user = adminUserApi.getUser(answer.getUserId());
        if (user == null) {
            return;
        }
        respVO.setNickname(user.getNickname());
        if (user.getDeptId() != null) {
            DeptRespDTO dept = deptApi.getDept(user.getDeptId());
            respVO.setDeptName(dept != null ? dept.getName() : null);
        }
    }

    /**
     * 填充考试、大题与试题：大题取试卷的大题结构，试题取答卷中冻结的快照与作答
     *
     * @param respVO 答卷详情
     * @param exam 考试；已删除时为空
     * @param answer 答卷
     */
    private void fillQuestions(ExamAnswerDetailRespVO respVO, ExamExaminationDO exam, ExamAnswerDO answer) {
        ExamPaperDO paper = paperService.getPaper(answer.getPaperId());
        List<ExamAnswerQuestionDO> questions = answerService.getAnswerQuestionList(answer.getId());
        List<ExamPaperDO.Section> sections = paper != null ? paper.getSections() : Collections.emptyList();
        respVO.setExaminationId(answer.getExaminationId()).setExamName(exam != null ? exam.getName() : null)
                .setSections(BeanUtils.toBean(sections, ExamAnswerDetailRespVO.Section.class))
                .setQuestions(convertList(questions, this::buildQuestion));
    }

    /**
     * 拼装答卷试题：题干、多媒体、选项、标准答案、判分规则与解析取自答卷中冻结的快照，选项按考生看到的乱序排列
     *
     * @param question 答卷试题
     * @return 答卷试题 VO
     */
    private ExamAnswerDetailRespVO.Question buildQuestion(ExamAnswerQuestionDO question) {
        ExamQuestionDO.Snapshot snapshot = question.getSnapshot();
        Map<String, ExamQuestionDO.Option> optionMap = convertMap(snapshot.getOptions(), ExamQuestionDO.Option::getKey);
        return BeanUtils.toBean(question, ExamAnswerDetailRespVO.Question.class)
                .setType(question.getQuestionType()).setStem(snapshot.getStem()).setMediaConfig(snapshot.getMediaConfig())
                .setOptions(convertList(question.getOptionOrder(), optionMap::get)).setStandardAnswer(snapshot.getStandardAnswer())
                .setScoreRule(snapshot.getScoreRule()).setAnalysis(snapshot.getAnalysis());
    }

}
