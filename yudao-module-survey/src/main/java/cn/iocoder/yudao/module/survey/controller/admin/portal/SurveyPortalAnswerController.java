package cn.iocoder.yudao.module.survey.controller.admin.portal;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyFormQuotaRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyFormRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyOcrRecognizeRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveySubmitRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyUploadRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.portal.vo.SurveyPortalAnswerDetailRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.portal.vo.SurveyPortalAnswerRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.portal.vo.SurveyPortalDeptSimpleRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.portal.vo.SurveyPortalDraftSaveReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.portal.vo.SurveyPortalOcrRecognizeReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.portal.vo.SurveyPortalOptionSearchReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.portal.vo.SurveyPortalSmsCodeSendReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.portal.vo.SurveyPortalSubmitReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.portal.vo.SurveyPortalUploadReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.portal.vo.SurveyPortalUserSimpleRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyRespondentDO;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerAuditStatusEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyResultTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyLogicEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.score.SurveyScoreEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyRandomDrawUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerQueryService;
import cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerUpdateService;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveySubmitReqBO;
import cn.iocoder.yudao.module.survey.service.survey.SurveyOptionSourceService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyRespondentService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyVersionService;
import cn.iocoder.yudao.module.survey.util.SurveyRespondentUtils;
import cn.iocoder.yudao.module.survey.util.SurveySettingUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.servlet.ServletUtils.getClientIP;
import static cn.iocoder.yudao.framework.common.util.servlet.ServletUtils.getUserAgent;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.ANSWER_NOT_EXISTS;

@Tag(name = "管理后台 - SURVEY 员工自助 - 问卷填答")
@RestController
@RequestMapping("/survey/portal/answer")
@Validated
public class SurveyPortalAnswerController {

    @Resource
    private SurveyAnswerQueryService answerQueryService;
    @Resource
    private SurveyAnswerUpdateService answerUpdateService;
    @Resource
    private SurveyService surveyService;
    @Resource
    private SurveyOptionSourceService optionSourceService;
    @Resource
    private SurveyRespondentService respondentService;
    @Resource
    private SurveyVersionService versionService;

    @GetMapping("/get-form")
    @Operation(summary = "查询内部问卷填报表单", description = "同时累计浏览数")
    @Parameter(name = "id", description = "问卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:portal-survey:query')")
    @ApiAccessLog(enable = false)
    public CommonResult<SurveyFormRespVO> getForm(@RequestParam("id") Long id) {
        // 1. 校验
        SurveyDO survey = surveyService.validateInternalSurvey(id);
        surveyService.increaseViewCount(id);
        SurveyRespondentDO respondent = respondentService.validateUserRespondent(survey, getLoginUserId());
        answerQueryService.validateShareOpen(survey);
        SurveyRespondentUtils.validateRespondentLimit(survey, respondent);

        // 2. 获得表单，并记录首次访问与首次打开时间
        respondentService.updateRespondentVisited(survey, respondent);
        SurveySubmitReqBO submitBO = new SurveySubmitReqBO().setSurvey(survey).setUserId(getLoginUserId())
                .setRespondent(respondent);
        return success(answerQueryService.getForm(survey, getLoginUserId(), respondent).setSurveyId(id)
                .setElapsedDuration(answerUpdateService.openAnswerForm(submitBO))
                .setDrawnQuestionKeys(answerUpdateService.drawQuestionList(submitBO)));
    }

    @GetMapping("/get-quota")
    @Operation(summary = "查询内部问卷名额余量", description = "不累计浏览数；版本号变化时，需重新查询填报表单")
    @Parameter(name = "id", description = "问卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:portal-survey:query')")
    @ApiAccessLog(enable = false)
    public CommonResult<SurveyFormQuotaRespVO> getQuota(@RequestParam("id") Long id) {
        SurveyDO survey = surveyService.validateInternalSurvey(id);
        respondentService.validateUserRespondent(survey, getLoginUserId());
        return success(answerQueryService.getFormQuota(survey));
    }

    @GetMapping("/option-search")
    @Operation(summary = "搜索内部问卷选择题的选项")
    @PreAuthorize("@ss.hasPermission('survey:portal-survey:query')")
    @ApiAccessLog(enable = false)
    public CommonResult<List<SurveyOption>> searchOptionList(@Valid SurveyPortalOptionSearchReqVO reqVO) {
        SurveyDO survey = surveyService.validateInternalSurvey(reqVO.getSurveyId());
        respondentService.validateUserRespondent(survey, getLoginUserId());
        return success(answerQueryService.searchOptionList(survey, reqVO.getVersion(), reqVO.getQuestionKey(),
                reqVO.getKeyword(), reqVO.getLimit()));
    }

    @GetMapping("/user-simple-list")
    @Operation(summary = "查询成员选择题的用户精简列表", description = "只包含已启用的用户，用于填答与设计器预览")
    @PreAuthorize("@ss.hasAnyPermissions('survey:portal-survey:query', 'survey:survey:query')")
    @ApiAccessLog(enable = false)
    public CommonResult<List<SurveyPortalUserSimpleRespVO>> getSimpleUserList() {
        return success(answerQueryService.getSimpleUserList());
    }

    @GetMapping("/dept-simple-list")
    @Operation(summary = "查询部门选择题的部门精简列表", description = "只包含已启用的部门，用于填答与设计器预览")
    @PreAuthorize("@ss.hasAnyPermissions('survey:portal-survey:query', 'survey:survey:query')")
    @ApiAccessLog(enable = false)
    public CommonResult<List<SurveyPortalDeptSimpleRespVO>> getSimpleDeptList() {
        return success(answerQueryService.getSimpleDeptList());
    }

    @PostMapping("/upload")
    @Operation(summary = "上传内部问卷的填报文件")
    @PreAuthorize("@ss.hasPermission('survey:portal-survey:query')")
    @ApiAccessLog(enable = false)
    public CommonResult<SurveyUploadRespVO> uploadFile(@Valid SurveyPortalUploadReqVO reqVO) {
        // 1. 校验
        SurveyDO survey = surveyService.validateInternalSurvey(reqVO.getSurveyId());
        SurveyRespondentDO respondent = respondentService.validateUserRespondent(survey, getLoginUserId());
        answerQueryService.validateShareOpen(survey);
        SurveyRespondentUtils.validateRespondentLimit(survey, respondent);

        // 2. 上传
        return success(answerUpdateService.uploadFile(survey, reqVO.getVersion(), reqVO.getQuestionKey(), reqVO.getFile()));
    }

    @PostMapping("/ocr-recognize")
    @Operation(summary = "识别图片并返回可回填的字段", description = "只支持已开启 OCR 识图填表的题目，识别场景以题目配置为准")
    @PreAuthorize("@ss.hasPermission('survey:portal-survey:query')")
    @ApiAccessLog(enable = false)
    public CommonResult<SurveyOcrRecognizeRespVO> recognizeOcr(@Valid SurveyPortalOcrRecognizeReqVO reqVO) {
        // 1. 校验
        SurveyDO survey = surveyService.validateInternalSurvey(reqVO.getSurveyId());
        SurveyRespondentDO respondent = respondentService.validateUserRespondent(survey, getLoginUserId());
        answerQueryService.validateShareOpen(survey);
        SurveyRespondentUtils.validateRespondentLimit(survey, respondent);

        // 2. 识别，按用户限制频率
        return success(answerUpdateService.recognizeOcr(survey, reqVO.getVersion(), reqVO.getQuestionKey(),
                reqVO.getFile(), "user:" + getLoginUserId(), null));
    }

    @PostMapping("/send-sms-code")
    @Operation(summary = "发送内部问卷手机号题的短信验证码")
    @PreAuthorize("@ss.hasPermission('survey:portal-survey:query')")
    @ApiAccessLog(enable = false, sanitizeKeys = {"mobile"}) // 关闭入库后，控制台仍会打印请求参数
    public CommonResult<Boolean> sendSmsCode(@Valid @RequestBody SurveyPortalSmsCodeSendReqVO reqVO) {
        // 1. 校验；发送频率由短信服务按手机号与 IP 限制
        SurveyDO survey = surveyService.validateInternalSurvey(reqVO.getSurveyId());
        SurveyRespondentDO respondent = respondentService.validateUserRespondent(survey, getLoginUserId());
        answerQueryService.validateShareOpen(survey);
        SurveyRespondentUtils.validateRespondentLimit(survey, respondent);

        // 2. 发送
        answerUpdateService.sendSmsCode(survey, reqVO.getQuestionKey(), reqVO.getMobile(), getClientIP());
        return success(true);
    }

    @PostMapping("/submit")
    @Operation(summary = "提交内部问卷")
    @PreAuthorize("@ss.hasPermission('survey:portal-survey:query')")
    @ApiAccessLog(enable = false, sanitizeKeys = {"clientAnswerId", "answers", "ext", "smsCodes"}) // 关闭入库后，控制台仍会打印请求参数
    public CommonResult<SurveySubmitRespVO> submit(@Valid @RequestBody SurveyPortalSubmitReqVO reqVO) {
        // 1. 校验；开放状态与限次由提交逻辑在幂等之后校验
        SurveyDO survey = surveyService.validateInternalSurvey(reqVO.getSurveyId());
        SurveyRespondentDO respondent = respondentService.validateUserRespondent(survey, getLoginUserId());

        // 2. 提交
        return success(answerUpdateService.submit(new SurveySubmitReqBO().setSurvey(survey).setRespondent(respondent)
                .setUserId(getLoginUserId()).setClientAnswerId(reqVO.getClientAnswerId())
                .setVersion(reqVO.getVersion()).setAnswers(reqVO.getAnswers()).setExt(reqVO.getExt())
                .setDrawnQuestionKeys(reqVO.getDrawnQuestionKeys())
                .setDuration(reqVO.getDuration()).setAutoSubmit(reqVO.getAutoSubmit())
                .setSwitchScreenCount(reqVO.getSwitchScreenCount()).setSmsCodes(reqVO.getSmsCodes())
                .setUserIp(getClientIP()).setUserAgent(getUserAgent())));
    }

    @PostMapping("/save-draft")
    @Operation(summary = "云端暂存内部问卷草稿")
    @PreAuthorize("@ss.hasPermission('survey:portal-survey:query')")
    @ApiAccessLog(enable = false, sanitizeKeys = {"answers"}) // 关闭入库后，控制台仍会打印请求参数
    public CommonResult<Boolean> saveDraft(@Valid @RequestBody SurveyPortalDraftSaveReqVO reqVO) {
        // 1. 校验；是否开启暂存、开放状态与限次由暂存逻辑校验
        SurveyDO survey = surveyService.validateInternalSurvey(reqVO.getSurveyId());
        SurveyRespondentDO respondent = respondentService.validateUserRespondent(survey, getLoginUserId());

        // 2. 暂存
        answerUpdateService.saveAnswerDraft(new SurveySubmitReqBO().setSurvey(survey).setRespondent(respondent)
                .setUserId(getLoginUserId()).setVersion(reqVO.getVersion()).setAnswers(reqVO.getAnswers())
                .setDrawnQuestionKeys(reqVO.getDrawnQuestionKeys())
                .setDuration(reqVO.getDuration()).setSwitchScreenCount(reqVO.getSwitchScreenCount()));
        return success(true);
    }

    @DeleteMapping("/delete-draft")
    @Operation(summary = "删除我在云端暂存的内部问卷草稿")
    @Parameter(name = "surveyId", description = "问卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:portal-survey:query')")
    @ApiAccessLog(enable = false)
    public CommonResult<Boolean> deleteDraft(@RequestParam("surveyId") Long surveyId) {
        answerUpdateService.deleteAnswerDraft(surveyId, null, getLoginUserId(), null);
        return success(true);
    }

    @GetMapping("/list")
    @Operation(summary = "查询我在某问卷的答卷列表", description = "匿名问卷返回空列表")
    @Parameter(name = "surveyId", description = "问卷编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('survey:portal-survey:query')")
    @ApiAccessLog(enable = false)
    public CommonResult<List<SurveyPortalAnswerRespVO>> getAnswerList(@RequestParam("surveyId") Long surveyId) {
        SurveyDO survey = surveyService.getActiveSurvey(surveyId);
        if (survey == null || Boolean.TRUE.equals(survey.getAnonymous())) {
            return success(Collections.emptyList());
        }
        List<SurveyAnswerDO> answers = answerQueryService.getAnswerListBySurveyIdAndUserId(surveyId, getLoginUserId());
        return success(buildAnswerVOList(answers, survey));
    }

    @GetMapping("/get")
    @Operation(summary = "查询我的答卷详情", description = "匿名答卷按不存在处理")
    @Parameters({
            @Parameter(name = "surveyId", description = "问卷编号", required = true, example = "1024"),
            @Parameter(name = "clientAnswerId", description = "提交标识", required = true, example = "3f2504e0-4f89-41d3-9a0c-0305e82c3301")
    })
    @PreAuthorize("@ss.hasPermission('survey:portal-survey:query')")
    @ApiAccessLog(enable = false)
    public CommonResult<SurveyPortalAnswerDetailRespVO> getAnswer(@RequestParam("surveyId") Long surveyId,
                                                                  @RequestParam("clientAnswerId") String clientAnswerId) {
        // 1. 校验
        SurveyAnswerDO answer = answerQueryService.getAnswerByClientAnswerId(surveyId, clientAnswerId,
                getLoginUserId());
        if (answer == null || Boolean.TRUE.equals(answer.getAnonymous())) {
            throw exception(ANSWER_NOT_EXISTS);
        }
        SurveyDO survey = surveyService.getActiveSurvey(surveyId);
        if (survey == null) {
            throw exception(ANSWER_NOT_EXISTS);
        }

        // 2. 拼装详情；动态选项包含该答卷已选的历史选项
        SurveySchema schema = SurveyRandomDrawUtils.buildAnswerSchema(optionSourceService.resolveSchemaOptions(
                versionService.getSchema(surveyId, answer.getVersion()), answer.getAnswers()),
                answer.getDrawnQuestionKeys(), Collections.singletonList(answer.getAnswers()));
        return success(buildAnswerDetailVO(answer, survey, schema));
    }

    // ========== VO 拼装 ==========

    private static List<SurveyPortalAnswerRespVO> buildAnswerVOList(List<SurveyAnswerDO> answers, SurveyDO survey) {
        boolean scoreVisible = isScoreVisible(survey);
        return convertList(answers, answer -> {
            SurveyPortalAnswerRespVO respVO = BeanUtils.toBean(answer, SurveyPortalAnswerRespVO.class);
            return scoreVisible ? respVO : respVO.setTotalScore(null);
        });
    }

    private static SurveyPortalAnswerDetailRespVO buildAnswerDetailVO(SurveyAnswerDO answer, SurveyDO survey,
                                                                      SurveySchema schema) {
        Map<String, Object> answers = answer.getAnswers();
        // 备注也用于作废等内部处理，只有审核结论的备注才展示给填写人
        SurveyPortalAnswerDetailRespVO respVO = new SurveyPortalAnswerDetailRespVO().setAnswers(answers)
                .setEndTime(answer.getEndTime()).setAuditStatus(answer.getAuditStatus());
        boolean valid = SurveyAnswerStatusEnum.VALID.getStatus().equals(answer.getStatus());
        if (valid) {
            respVO.setCheckInCode(SurveyAnswerAuditStatusEnum.isCheckInAllowed(answer.getAuditStatus()) ? answer.getCheckInCode() : null)
                    .setCheckInTime(answer.getCheckInTime())
                    .setReviewRemark(SurveyAnswerAuditStatusEnum.isAudited(answer.getAuditStatus()) ? answer.getReviewRemark() : null);
        }
        if (valid && isScoreVisible(survey)) {
            respVO.setEvaluation(SurveyScoreEngine.score(schema, SurveyLogicEngine.evaluate(schema, answers), answers));
        }
        return respVO.setSchema(SurveySchemaUtils.stripForPublic(schema));
    }

    /**
     * 得分是否对填写人可见，与提交后的结果页保持一致
     */
    private static boolean isScoreVisible(SurveyDO survey) {
        return SurveyResultTypeEnum.EVALUATION.getType().equals(SurveySettingUtils.getCollect(survey).getResultType());
    }

}
