package cn.iocoder.yudao.module.exam.controller.admin.portal;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamRankRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerBaseReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerDetailRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerEnterReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerEnterRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerPlayAudioReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerPlayAudioRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerStartReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerStateRespVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.mark.ExamMarkRecordDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.paper.ExamPaperDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerStatusEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamPortalAnswerResultEnum;
import cn.iocoder.yudao.module.exam.enums.favorite.ExamFavoriteBizTypeEnum;
import cn.iocoder.yudao.module.exam.enums.mark.ExamMarkActionTypeEnum;
import cn.iocoder.yudao.module.exam.service.answer.ExamAnswerService;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationService;
import cn.iocoder.yudao.module.exam.service.exam.ExamStatisticsService;
import cn.iocoder.yudao.module.exam.service.favorite.ExamUserFavoriteService;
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

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.sumBigDecimal;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - EXAM 考试中心 - 答卷")
@RestController
@RequestMapping("/exam/portal/answer")
@Validated
public class ExamPortalAnswerController {

    @Resource
    private ExamAnswerService answerService;
    @Resource
    private ExamExaminationService examService;
    @Resource
    private ExamPaperService paperService;
    @Resource
    private ExamMarkService markService;
    @Resource
    private ExamStatisticsService statisticsService;
    @Resource
    private ExamUserFavoriteService userFavoriteService;

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private DeptApi deptApi;

    @PostMapping("/start")
    @Operation(summary = "开考", description = "返回答卷编号；已有答题中的答卷时，直接返回")
    @PreAuthorize("@ss.hasPermission('exam:portal-exam:query')")
    @ApiAccessLog(requestEnable = false) // 请求包含考场口令，不记录日志
    public CommonResult<Long> startAnswer(@Valid @RequestBody ExamPortalAnswerStartReqVO startReqVO) {
        return success(answerService.startAnswer(startReqVO, ServletUtils.getClientIP(), getLoginUserId()));
    }

    @PostMapping("/enter")
    @Operation(summary = "进入考场", description = "返回试题与已保存的作答，不包含答案与解析")
    @PreAuthorize("@ss.hasPermission('exam:portal-exam:query')")
    public CommonResult<ExamPortalAnswerEnterRespVO> enterAnswer(@Valid @RequestBody ExamPortalAnswerEnterReqVO enterReqVO) {
        Long userId = getLoginUserId();
        ExamPortalAnswerEnterRespVO respVO = answerService.enterAnswer(enterReqVO, userId);
        fillCandidate(respVO, userId);
        return success(respVO);
    }

    @PutMapping("/save-answer-list")
    @Operation(summary = "保存作答")
    @PreAuthorize("@ss.hasPermission('exam:portal-exam:query')")
    @ApiAccessLog(enable = false) // 答题时频繁调用，且包含作答内容，不记录日志
    public CommonResult<ExamPortalAnswerStateRespVO> saveAnswerList(@Valid @RequestBody ExamPortalAnswerSaveReqVO saveReqVO) {
        return success(answerService.saveAnswerList(saveReqVO, getLoginUserId()));
    }

    @PutMapping("/heartbeat")
    @Operation(summary = "考场心跳")
    @PreAuthorize("@ss.hasPermission('exam:portal-exam:query')")
    @ApiAccessLog(enable = false) // 前端会不断轮询该接口，记录日志没有意义
    public CommonResult<ExamPortalAnswerStateRespVO> heartbeat(@Valid @RequestBody ExamPortalAnswerBaseReqVO reqVO) {
        return success(answerService.heartbeat(reqVO, getLoginUserId()));
    }

    @PostMapping("/report-switch")
    @Operation(summary = "上报切屏")
    @PreAuthorize("@ss.hasPermission('exam:portal-exam:query')")
    public CommonResult<ExamPortalAnswerStateRespVO> reportSwitch(@Valid @RequestBody ExamPortalAnswerBaseReqVO reqVO) {
        return success(answerService.reportSwitch(reqVO, ServletUtils.getClientIP(), getLoginUserId()));
    }

    @PostMapping("/play-audio")
    @Operation(summary = "播放听力音频", description = "每次开始播放前调用，记录 1 次播放；达到播放上限时报错")
    @PreAuthorize("@ss.hasPermission('exam:portal-exam:query')")
    public CommonResult<ExamPortalAnswerPlayAudioRespVO> playAudio(@Valid @RequestBody ExamPortalAnswerPlayAudioReqVO reqVO) {
        return success(answerService.playAudio(reqVO, getLoginUserId()));
    }

    @PostMapping("/submit")
    @Operation(summary = "交卷")
    @PreAuthorize("@ss.hasPermission('exam:portal-exam:query')")
    public CommonResult<ExamPortalAnswerStateRespVO> submitAnswer(@Valid @RequestBody ExamPortalAnswerBaseReqVO reqVO) {
        return success(answerService.submitAnswer(reqVO, getLoginUserId()));
    }

    @GetMapping("/page")
    @Operation(summary = "查询我的历史答卷分页")
    @PreAuthorize("@ss.hasPermission('exam:portal-exam:query')")
    public CommonResult<PageResult<ExamPortalAnswerRespVO>> getAnswerPage(@Valid PageParam pageParam) {
        Long userId = getLoginUserId();
        PageResult<ExamAnswerDO> pageResult = answerService.getSubmittedAnswerPage(pageParam, userId);
        Map<Long, ExamExaminationDO> examMap = examService.getExamMap(
                convertSet(pageResult.getList(), ExamAnswerDO::getExaminationId));
        List<Long> favoriteExaminationIds = userFavoriteService.getFavoriteBizIds(
                userId, ExamFavoriteBizTypeEnum.EXAM.getType());
        return success(new PageResult<>(convertList(pageResult.getList(),
                answer -> buildAnswer(answer, examMap.get(answer.getExaminationId()))
                        .setFavorite(favoriteExaminationIds.contains(answer.getExaminationId()))),
                pageResult.getTotal()));
    }

    @GetMapping("/get-detail")
    @Operation(summary = "查询我的答卷详情")
    @Parameter(name = "id", description = "答卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('exam:portal-exam:query')")
    public CommonResult<ExamPortalAnswerDetailRespVO> getAnswerDetail(@RequestParam("id") Long id) {
        // 1. 校验本人的答卷，且成绩已公布
        ExamAnswerDO answer = answerService.validateAnswerVisible(id, getLoginUserId());
        ExamExaminationDO exam = examService.getExam(answer.getExaminationId());

        // 2. 拼接答卷、试题
        boolean answerVisible = examService.isAnswerVisible(exam, answer);
        List<ExamAnswerQuestionDO> questions = answerService.getAnswerQuestionList(id);
        // 退回重阅没有直接改分，不视为调整过成绩
        List<ExamMarkRecordDO> records = filterList(markService.getMarkRecordListByAnswerId(id), record ->
                ObjUtil.notEqual(record.getActionType(), ExamMarkActionTypeEnum.RETURN_REMARK.getType()));
        ExamPortalAnswerDetailRespVO respVO = BeanUtils.toBean(answer, ExamPortalAnswerDetailRespVO.class);
        respVO.setExamName(exam.getName()).setPassScore(exam.getPassScore()).setAnswerVisible(answerVisible)
                .setAdjusted(!records.isEmpty())
                .setSections(buildSectionList(answer, questions, answerVisible))
                .setQuestions(convertList(questions, question -> buildQuestion(question, answerVisible)));

        // 3. 拼接本场排名：按考生的最终成绩计算，与查看的是第几次作答无关；违纪作废的答卷已在步骤 1 拦截
        boolean rankVisible = ExamAnswerUtils.isRankVisible(exam);
        respVO.setRankVisible(rankVisible);
        if (rankVisible) {
            ExamRankRespVO rank = statisticsService.getExamRankByUserId(exam.getId(), answer.getUserId());
            respVO.setRank(rank.getMyRank()).setRankTotal(rank.getTotalCount());
        }
        return success(respVO);
    }

    // ========== VO 拼装 ==========

    /**
     * 填充考生的姓名与部门；未能进入考场时不填充，用户或部门已删除时留空
     */
    private void fillCandidate(ExamPortalAnswerEnterRespVO respVO, Long userId) {
        if (ObjUtil.notEqual(respVO.getResult(), ExamPortalAnswerResultEnum.OK.getResult())) {
            return;
        }
        AdminUserRespDTO user = adminUserApi.getUser(userId);
        if (user == null) {
            return;
        }
        respVO.setNickname(user.getNickname());
        if (user.getDeptId() != null) {
            DeptRespDTO dept = deptApi.getDept(user.getDeptId());
            respVO.setDeptName(dept != null ? dept.getName() : null);
        }
    }

    private ExamPortalAnswerRespVO buildAnswer(ExamAnswerDO answer, ExamExaminationDO exam) {
        boolean scoreVisible = exam != null && ExamAnswerUtils.isFinished(answer)
                && ExamAnswerUtils.isScoreVisible(exam, answer);
        ExamPortalAnswerRespVO respVO = new ExamPortalAnswerRespVO().setId(answer.getId())
                .setExaminationId(answer.getExaminationId()).setExamName(exam != null ? exam.getName() : null)
                .setAttemptIndex(answer.getAttemptIndex()).setSubmitTime(answer.getSubmitTime())
                .setSubmitType(answer.getSubmitType()).setFullScore(answer.getFullScore())
                .setInvalid(ObjUtil.equal(answer.getStatus(), ExamAnswerStatusEnum.INVALID.getStatus()))
                .setScoreVisible(scoreVisible).setRankVisible(ExamAnswerUtils.isRankVisible(exam));
        // 成绩未公布时不返回，不能只依赖前端隐藏
        if (scoreVisible) {
            respVO.setTotalScore(answer.getTotalScore()).setPassed(answer.getPassed());
        }
        return respVO;
    }

    private List<ExamPortalAnswerDetailRespVO.Section> buildSectionList(ExamAnswerDO answer,
                                                                         List<ExamAnswerQuestionDO> questions,
                                                                         boolean answerVisible) {
        ExamPaperDO paper = paperService.getPaper(answer.getPaperId());
        Map<String, List<ExamAnswerQuestionDO>> questionMap = convertMultiMap(
                questions, ExamAnswerQuestionDO::getSectionKey);
        List<ExamPaperDO.Section> sections = paper != null ? paper.getSections() : Collections.emptyList();
        return convertList(sections, section -> {
            List<ExamAnswerQuestionDO> sectionQuestions = questionMap.getOrDefault(
                    section.getKey(), Collections.emptyList());
            ExamPortalAnswerDetailRespVO.Section respVO = new ExamPortalAnswerDetailRespVO.Section()
                    .setKey(section.getKey()).setTitle(section.getTitle())
                    .setFullScore(sumBigDecimal(sectionQuestions, ExamAnswerQuestionDO::getFullScore));
            // 答案不可见时，大题得分同样不返回，避免只有 1 题的大题反推对错
            if (answerVisible) {
                respVO.setScore(sumBigDecimal(sectionQuestions, ExamAnswerQuestionDO::getFinalScore));
            }
            return respVO;
        });
    }

    private ExamPortalAnswerDetailRespVO.Question buildQuestion(ExamAnswerQuestionDO question,
                                                                 boolean answerVisible) {
        ExamQuestionDO.Snapshot snapshot = question.getSnapshot();
        Map<String, ExamQuestionDO.Option> optionMap = convertMap(snapshot.getOptions(), ExamQuestionDO.Option::getKey);
        ExamPortalAnswerDetailRespVO.Question respVO = new ExamPortalAnswerDetailRespVO.Question()
                .setId(question.getId()).setSectionKey(question.getSectionKey()).setSort(question.getSort())
                .setType(question.getQuestionType()).setFullScore(question.getFullScore()).setStem(snapshot.getStem())
                .setMediaConfig(snapshot.getMediaConfig())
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
