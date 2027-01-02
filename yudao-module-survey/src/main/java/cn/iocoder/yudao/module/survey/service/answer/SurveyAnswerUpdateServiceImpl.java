package cn.iocoder.yudao.module.survey.service.answer;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.date.LocalDateTimeUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.io.IoUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.string.StrUtils;
import cn.iocoder.yudao.framework.common.util.validation.ValidationUtils;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.web.config.WebProperties;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerAuditReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerBatchRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerCheckInReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerCheckInRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerCreateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerImportRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerOcrRecognizeReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerUpdateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerUpdateStatusReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerUpdateStatusRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerUploadReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyOcrRecognizeRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveySubmitRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyUploadRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyRespondentDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyVersionDO;
import cn.iocoder.yudao.module.survey.dal.mysql.answer.SurveyAnswerMapper;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyAnswerDraftRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyAnswerOpenTimeRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyIpLimitRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyDrawPoolRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyUploadSizeRedisDAO;
import cn.iocoder.yudao.module.survey.enums.MessageTemplateConstants;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerAuditStatusEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerFilterOperatorEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerSourceEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveySubmitOutcomeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyResultTypeEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookEventEnum;
import cn.iocoder.yudao.module.survey.framework.config.SurveyProperties;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyAnswerEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyAnswerError;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyAnswerNormalizer;
import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyEvaluateResult;
import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyLogicEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyPipingEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.score.SurveyScoreEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.score.SurveyScoreResult;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyRandomNumberUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyRandomDrawUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlot;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlotKeyUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyTextUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyAnswerFilterReqBO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyAnswerQueryReqBO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyAnswerSubmitReqBO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyExportExcelRespBO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveySubmitReqBO;
import cn.iocoder.yudao.module.survey.service.ocr.SurveyOcrService;
import cn.iocoder.yudao.module.survey.service.statistics.SurveyStatisticsService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyOptionQuotaService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyOptionSourceService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyPermissionService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyRespondentService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyVersionService;
import cn.iocoder.yudao.module.survey.service.webhook.SurveyWebhookLogService;
import cn.iocoder.yudao.module.survey.util.SurveyAnswerExportUtils;
import cn.iocoder.yudao.module.survey.util.SurveyAnswerImportUtils;
import cn.iocoder.yudao.module.survey.util.SurveyAnswerUtils;
import cn.iocoder.yudao.module.survey.util.SurveyContentUtils;
import cn.iocoder.yudao.module.survey.util.SurveyFileUtils;
import cn.iocoder.yudao.module.survey.util.SurveyPrivacyUtils;
import cn.iocoder.yudao.module.survey.util.SurveyRespondentUtils;
import cn.iocoder.yudao.module.survey.util.SurveySettingUtils;
import cn.iocoder.yudao.module.survey.util.SurveySlotUtils;
import cn.iocoder.yudao.module.survey.util.SurveyUrlUtils;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.mail.MailSendApi;
import cn.iocoder.yudao.module.system.api.mail.dto.MailSendSingleToUserReqDTO;
import cn.iocoder.yudao.module.system.api.sms.SmsCodeApi;
import cn.iocoder.yudao.module.system.api.sms.dto.code.SmsCodeSendReqDTO;
import cn.iocoder.yudao.module.system.api.sms.dto.code.SmsCodeUseReqDTO;
import cn.iocoder.yudao.module.system.api.sms.dto.code.SmsCodeValidateReqDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import cn.iocoder.yudao.module.system.enums.sms.SmsSceneEnum;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.Function;

import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.INTERNAL_SERVER_ERROR;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.*;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.survey.util.SurveyWebhookUtils.ACTION_CREATE;
import static cn.iocoder.yudao.module.survey.util.SurveyWebhookUtils.ACTION_DELETE;
import static cn.iocoder.yudao.module.survey.util.SurveyWebhookUtils.ACTION_INVALID;
import static cn.iocoder.yudao.module.survey.util.SurveyWebhookUtils.ACTION_RESTORE;
import static cn.iocoder.yudao.module.survey.util.SurveyWebhookUtils.ACTION_UPDATE;

/**
 * 答卷【写】Service 实现类：答卷补录、编辑、导入、作废、恢复与删除，以及公开填报与内部填报共用的附件上传、提交与修改
 *
 * 答卷的写入方法按相同的顺序更新：问卷总量 → 答卷 → 填报对象 → 名额（按题目 Key、名额项 Key 排序）→ 投递日志。
 * 总量、填报次数与名额都用条件更新，影响 0 行即回滚。
 * 修改、作废、恢复与删除先用 {@link SurveyService#lockSurvey(Long)} 锁定问卷再读取答卷，避免按旧答案计算名额
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class SurveyAnswerUpdateServiceImpl implements SurveyAnswerUpdateService {

    /**
     * 不限周期的 IP 计数，在 Redis 中的保留时长；过期后从数据库恢复
     */
    private static final Duration IP_LIMIT_TOTAL_TIMEOUT = Duration.ofDays(30);
    /**
     * 不限周期的设备计数，在 Redis 中的保留时长；设备标识没有落库，过期后重新计数
     */
    private static final Duration DEVICE_LIMIT_TOTAL_TIMEOUT = Duration.ofDays(365);
    /**
     * 不限周期的微信号计数，在 Redis 中的保留时长；匿名答卷不保存微信身份，过期后重新计数
     */
    private static final Duration WECHAT_LIMIT_TOTAL_TIMEOUT = Duration.ofDays(365);
    /**
     * 随机编号与已有答卷重复时，最多生成的次数
     */
    private static final int RANDOM_NUMBER_MAX_TIMES = 5;

    /**
     * 核销码的前缀
     */
    private static final String CHECK_IN_CODE_PREFIX = "CK";
    /**
     * 核销码前缀之后的随机字符数量
     */
    private static final int CHECK_IN_CODE_RANDOM_LENGTH = 8;
    /**
     * 核销码与已有答卷重复时，最多生成的次数
     */
    private static final int CHECK_IN_CODE_MAX_TIMES = 5;

    /**
     * 首次打开表单时间的保留时长；设置了答题限时的，再加上答题限时
     */
    private static final Duration OPEN_TIME_TIMEOUT = Duration.ofDays(1);
    /**
     * 自动提交允许早于答题限时的秒数，兼容前后端计时的误差
     */
    private static final int AUTO_SUBMIT_EARLY_SECONDS = 5;
    /**
     * 超过答题限时后，仍可以提交的秒数，兼容网络延迟与失败重试
     */
    private static final int ANSWER_TIMEOUT_GRACE_SECONDS = 60;

    @Resource
    private SurveyAnswerMapper answerMapper;

    @Resource
    private SurveyIpLimitRedisDAO ipLimitRedisDAO;
    @Resource
    private SurveyAnswerDraftRedisDAO answerDraftRedisDAO;
    @Resource
    private SurveyAnswerOpenTimeRedisDAO answerOpenTimeRedisDAO;
    @Resource
    private SurveyDrawPoolRedisDAO drawPoolRedisDAO;
    @Resource
    private SurveyUploadSizeRedisDAO uploadSizeRedisDAO;

    @Resource
    private SurveyAnswerQueryService answerQueryService;
    @Resource
    private SurveyPermissionService permissionService;
    @Resource
    private SurveyVersionService versionService;
    @Resource
    private SurveyOptionQuotaService optionQuotaService;
    @Resource
    private SurveyOptionSourceService optionSourceService;
    @Resource
    private SurveyRespondentService respondentService;
    @Resource
    private SurveyWebhookLogService webhookLogService;
    @Resource
    private SurveyStatisticsService statisticsService;
    @Resource
    private SurveyOcrService ocrService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private SurveyService surveyService;

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private DeptApi deptApi;
    @Resource
    private FileApi fileApi;
    @Resource
    private MailSendApi mailSendApi;
    @Resource
    private SmsCodeApi smsCodeApi;

    @Resource
    private WebProperties webProperties;
    @Resource
    private SurveyProperties surveyProperties;

    // ========== 答卷管理 ==========

    @Override
    public Long createAnswer(SurveyAnswerCreateReqVO createReqVO, Long userId) {
        // 1. 校验
        SurveyDO survey = permissionService.validateSurveyWritable(createReqVO.getSurveyId(), userId);
        SurveyVersionDO version = validatePublishedVersion(survey);

        // 2. 补录
        String clientAnswerId = SurveyAnswerSourceEnum.ADMIN.getPrefix() + IdUtil.fastSimpleUUID();
        return createAnswer(new SurveySubmitReqBO().setSurvey(survey).setClientAnswerId(clientAnswerId)
                .setAnswers(createReqVO.getAnswers()).setChannelCode(createReqVO.getChannelCode()),
                version, getResolvedSchema(survey, version), createReqVO.getReviewRemark(), null);
    }

    /**
     * 校验问卷已发布，返回当前线上版本
     */
    @VisibleForTesting
    SurveyVersionDO validatePublishedVersion(SurveyDO survey) {
        validateSurveyPublished(survey);
        return validateVersion(survey, survey.getVersion());
    }

    /**
     * 校验问卷已发布；草稿没有线上版本，不能补录与上传
     */
    @VisibleForTesting
    static void validateSurveyPublished(SurveyDO survey) {
        if (survey.getVersion() == null || survey.getVersion() < 1) {
            throw exception(SURVEY_NOT_PUBLISHED);
        }
    }

    /**
     * 获得版本内容，并填充当前可选的动态选项
     */
    private SurveySchema getResolvedSchema(SurveyDO survey, SurveyVersionDO version) {
        return optionSourceService.resolveSchemaOptions(versionService.getSchema(survey.getId(), version.getVersion()));
    }

    /**
     * 校验答案并写入一份补录的答卷；不校验权限，由调用方负责
     *
     * @param submitBO 补录的内容
     * @param endTime 批量导入的提交时间，开始时间与它一致；单份补录时为空，使用当前时间且不记录开始时间
     * @return 答卷编号
     */
    private Long createAnswer(SurveySubmitReqBO submitBO, SurveyVersionDO version, SurveySchema schema,
                              String reviewRemark, LocalDateTime endTime) {
        // 1. 校验答案，并以版本内容为准重算逻辑与得分
        SurveyAnswerSubmitReqBO answerSubmitBO = buildAnswerSubmitBO(
                submitBO.setVersion(version.getVersion()).setAdminCreate(true), version,
                SurveyRandomDrawUtils.buildAnswerSchema(schema, Collections.singletonList(submitBO.getAnswers())));
        // 操作人不是填写人，因此不记录身份与 IP；没有作答过程，因此不记录开始时间与用时
        SurveyAnswerDO answer = answerSubmitBO.getAnswer().setStartTime(null).setDuration(null)
                .setReviewRemark(StrUtil.emptyToNull(reviewRemark));
        if (endTime != null) {
            answer.setStartTime(endTime).setEndTime(endTime);
        }

        // 2. 落库
        getSelf().createAnswerAndOccupy(answerSubmitBO);
        return answer.getId();
    }

    @Override
    public void updateAnswer(SurveyAnswerUpdateReqVO updateReqVO, Long userId) {
        // 1. 校验
        SurveyAnswerDO answer = answerQueryService.validateAnswerExists(updateReqVO.getId());
        permissionService.validateSurveyWritable(answer.getSurveyId(), userId);

        // 2. 填充动态选项，已选的历史选项仍然有效；可能请求外部接口，因此在事务外执行
        SurveySchema schema = optionSourceService.resolveSchemaOptions(
                versionService.getSchema(answer.getSurveyId(), answer.getVersion()), answer.getAnswers());

        // 3. 在事务内读取最新的答卷，再校验状态与答案
        getSelf().updateAnswer(answer.getSurveyId(), answer.getId(), latestAnswer -> {
            SurveySchema answerSchema = SurveyRandomDrawUtils.buildAnswerSchema(schema, latestAnswer.getDrawnQuestionKeys(),
                    Arrays.asList(latestAnswer.getAnswers(), updateReqVO.getAnswers()));
            validateQuestionDrawn(schema, answerSchema, updateReqVO.getAnswers());
            return buildUpdateAnswer(latestAnswer, answerSchema, updateReqVO);
        });
    }

    /**
     * 校验没有填写未抽中的题目
     *
     * @param schema 答卷所属版本的内容
     * @param answerSchema 只包含抽中题目的内容
     * @param answers 修改后的答案
     */
    @VisibleForTesting
    static void validateQuestionDrawn(SurveySchema schema, SurveySchema answerSchema, Map<String, Object> answers) {
        Set<String> drawnKeys = convertSet(answerSchema.getQuestions(), SurveyQuestion::getKey);
        SurveyQuestion undrawnQuestion = findFirst(schema.getQuestions(), question -> !drawnKeys.contains(question.getKey())
                && !SurveyValueUtils.isEmptyValue(answers.get(question.getKey())));
        if (undrawnQuestion != null) {
            throw exception(ANSWER_UPDATE_UNDRAWN,
                    SurveyTextUtils.truncate(SurveyTextUtils.toPlainText(undrawnQuestion.getTitle()), 30));
        }
    }

    /**
     * 按答卷所属版本重新校验、清洗与计分，构建需要更新的答卷
     *
     * @param answer 最新的答卷
     * @param schema 答卷所属版本的内容，已填充动态选项
     */
    private SurveyAnswerDO buildUpdateAnswer(SurveyAnswerDO answer, SurveySchema schema,
                                             SurveyAnswerUpdateReqVO updateReqVO) {
        if (ObjUtil.notEqual(answer.getStatus(), SurveyAnswerStatusEnum.VALID.getStatus())) {
            throw exception(ANSWER_UPDATE_NOT_VALID);
        }
        // 1.1 校验答案；随机编号沿用原值，不接受前端传入的编号
        List<SurveyQuestion> randomNumberQuestions = filterList(schema.getQuestions(), SurveyAnswerUpdateServiceImpl::isRandomNumber);
        Map<String, Object> rawAnswers = removeRandomNumbers(schema, updateReqVO.getAnswers());
        randomNumberQuestions.forEach(question ->
                rawAnswers.put(question.getKey(), answer.getAnswers().get(question.getKey())));
        SurveyEvaluateResult result = SurveyLogicEngine.evaluate(schema, rawAnswers);
        validateAnswers(schema, result, rawAnswers);
        if (SurveyLogicEngine.FINISH_SCREEN.equals(result.getFinish())) {
            throw exception(ANSWER_UPDATE_SCREENED);
        }
        // 1.2 校验成员、部门；没有修改的沿用原名称，已离职或停用时不影响编辑其它题目
        Map<String, Object> answers = SurveyAnswerEngine.clean(schema, result, rawAnswers);
        fillOrganizationNames(schema, answers, answer.getAnswers());
        SurveyAnswerEngine.fillOptionLabels(schema, answers, answer.getAnswers());
        // 1.3 只有新选择的预约时段需要校验是否截止
        optionQuotaService.validateBookingNotExpired(schema, answers, CollUtil.subtractToList(
                SurveySlotKeyUtils.build(schema, answers), SurveySlotKeyUtils.build(schema, answer.getAnswers())));
        // 1.4 修改后才显示的随机编号题，补充生成编号
        fillRandomNumbers(answer.getSurveyId(), schema, result, answers);

        // 2. 重新计分
        SurveyAnswerDO updateObj = new SurveyAnswerDO().setAnswers(answers).setReviewRemark(updateReqVO.getReviewRemark());
        SurveyScoreResult score = SurveyScoreEngine.score(schema, result, answers);
        if (score != null) {
            updateObj.setTotalScore(score.getTotal()).setDimensionScores(score.getDimensions());
        }
        return updateObj;
    }

    @Override
    public SurveyUploadRespVO uploadFile(SurveyAnswerUploadReqVO uploadReqVO, Long userId) {
        // 1. 校验
        SurveyDO survey = permissionService.validateSurveyWritable(uploadReqVO.getSurveyId(), userId);
        validateSurveyPublished(survey);

        // 2. 上传
        return uploadFile(survey, uploadReqVO.getVersion(), uploadReqVO.getQuestionKey(), uploadReqVO.getFile());
    }

    @Override
    public SurveyOcrRecognizeRespVO recognizeOcr(SurveyAnswerOcrRecognizeReqVO reqVO, Long userId) {
        // 1. 校验
        SurveyDO survey = permissionService.validateSurveyWritable(reqVO.getSurveyId(), userId);
        validateSurveyPublished(survey);

        // 2. 识别，按用户限制频率
        return recognizeOcr(survey, reqVO.getVersion(), reqVO.getQuestionKey(), reqVO.getFile(), "user:" + userId, null);
    }

    @Override
    public SurveyOcrRecognizeRespVO recognizeOcr(SurveyDO survey, Integer version, String questionKey, MultipartFile file,
                                                 String rateLimitKey, Integer surveyMaxCount) {
        Integer validVersion = version != null ? validateVersion(survey, version).getVersion() : survey.getVersion();
        return ocrService.recognizeQuestion(survey.getId(), validVersion, questionKey, file, rateLimitKey, surveyMaxCount);
    }

    @Override
    public SurveyExportExcelRespBO getImportTemplate(Long surveyId, Long userId) {
        // 1. 校验
        SurveyDO survey = permissionService.validateSurveyWritable(surveyId, userId);
        Map<String, SurveyQuestion> headQuestionMap = getImportQuestionMap(
                getResolvedSchema(survey, validatePublishedVersion(survey)));

        // 2. 第 1 行为表头，第 2 行为填写说明
        return new SurveyExportExcelRespBO(SurveyAnswerExportUtils.buildFilename(survey, "答卷导入模板", ".xlsx"),
                SurveyAnswerImportUtils.buildHeads(headQuestionMap),
                Collections.singletonList(SurveyAnswerImportUtils.buildHintRow(headQuestionMap)));
    }

    /**
     * 获得支持导入的题目，没有时抛出异常
     *
     * @return 题目 Map，Key 为表头文案
     */
    private static Map<String, SurveyQuestion> getImportQuestionMap(SurveySchema schema) {
        Map<String, SurveyQuestion> headQuestionMap = SurveyAnswerImportUtils.getHeadQuestionMap(schema);
        if (CollUtil.isEmpty(headQuestionMap)) {
            throw exception(IMPORT_QUESTION_EMPTY);
        }
        return headQuestionMap;
    }

    @Override
    public SurveyAnswerImportRespVO importAnswerList(Long surveyId, MultipartFile file, Long userId) {
        // 1.1 校验权限与版本
        SurveyDO survey = permissionService.validateSurveyWritable(surveyId, userId);
        SurveyVersionDO version = validatePublishedVersion(survey);
        SurveySchema schema = getResolvedSchema(survey, version); // 整批使用相同的动态选项
        getImportQuestionMap(schema); // 校验存在支持导入的题目
        // 1.2 读取文件
        byte[] content = readImportFile(file);
        SurveyAnswerImportUtils.ImportSheet sheet = SurveyAnswerImportUtils.parseSheet(schema,
                SurveyAnswerImportUtils.readRows(content));

        // 2. 逐行补录，每行独立事务；同一文件重复上传时，跳过已导入的行
        SurveyAnswerImportRespVO respVO = new SurveyAnswerImportRespVO();
        respVO.setTotalCount(sheet.getRows().size());
        respVO.setIgnoredHeads(new ArrayList<>(sheet.getIgnoredHeads()));
        LocalDateTime now = LocalDateTime.now().withNano(0);
        for (SurveyAnswerImportUtils.ImportRow row : sheet.getRows()) {
            try {
                String clientAnswerId = SurveyAnswerImportUtils.buildClientAnswerId(content, row.getRowNum());
                if (answerMapper.selectIdBySurveyIdAndClientAnswerId(surveyId, clientAnswerId) != null) {
                    respVO.setSkipCount(respVO.getSkipCount() + 1);
                    continue;
                }
                LocalDateTime endTime = ObjUtil.defaultIfNull(
                        SurveyAnswerImportUtils.parseEndTime(sheet.getEndTimeIndex(), row), now);
                createAnswer(new SurveySubmitReqBO().setSurvey(survey).setClientAnswerId(clientAnswerId)
                                .setAnswers(SurveyAnswerImportUtils.parseAnswers(sheet.getColumnMap(), row)),
                        version, schema, null, endTime);
                respVO.setSuccessCount(respVO.getSuccessCount() + 1);
            } catch (ServiceException e) {
                // 同一文件同时上传时，另一个请求已导入该行
                if (ANSWER_EXISTS.getCode().equals(e.getCode())) {
                    respVO.setSkipCount(respVO.getSkipCount() + 1);
                    continue;
                }
                respVO.getFailures().add(new SurveyAnswerImportRespVO.Failure(row.getRowNum(), e.getMessage()));
            } catch (Exception e) {
                // 前面的行已经提交，不能让一行的意外错误丢掉整批结果
                log.error("[importAnswerList][surveyId({}) rowNum({}) 导入答卷失败]", surveyId, row.getRowNum(), e);
                respVO.getFailures().add(new SurveyAnswerImportRespVO.Failure(row.getRowNum(), INTERNAL_SERVER_ERROR.getMsg()));
            }
        }
        respVO.setFailureCount(respVO.getFailures().size());
        return respVO;
    }

    /**
     * 校验导入文件的类型、大小与内容，并返回文件内容
     */
    @SneakyThrows
    private byte[] readImportFile(MultipartFile file) {
        String extension = StrUtil.nullToEmpty(FileUtil.extName(file.getOriginalFilename())).toLowerCase();
        if (!StrUtil.equalsAny(extension, "xlsx", "xls")) {
            throw exception(IMPORT_FILE_INVALID, "只支持 .xlsx、.xls 文件");
        }
        if (file.isEmpty()) {
            throw exception(IMPORT_FILE_INVALID, "文件内容为空");
        }
        Integer maxUploadMb = answerQueryService.getMaxUploadMb();
        if (file.getSize() > maxUploadMb * 1024L * 1024L) {
            throw exception(IMPORT_FILE_INVALID, "文件不能超过 " + maxUploadMb + " MB");
        }
        byte[] content = IoUtil.readBytes(file.getInputStream());
        SurveyFileUtils.validateFileContent(extension, content);
        return content;
    }

    @Override
    public SurveyAnswerUpdateStatusRespVO updateAnswerStatusList(SurveyAnswerUpdateStatusReqVO updateReqVO, Long userId) {
        // 1. 先由答卷查出问卷，再逐个问卷鉴权；任一问卷无权限时整批拒绝
        Map<Long, Long> surveyIdMap = convertMap(answerMapper.selectSimpleListByIds(updateReqVO.getIds()),
                SurveyAnswerDO::getId, SurveyAnswerDO::getSurveyId);
        new HashSet<>(surveyIdMap.values()).forEach(surveyId ->
                permissionService.validateSurveyWritable(surveyId, userId));
        // 2. 逐份处理，每份独立事务
        SurveyAnswerUpdateStatusRespVO respVO = new SurveyAnswerUpdateStatusRespVO();
        for (Long id : new TreeSet<>(updateReqVO.getIds())) {
            try {
                Long surveyId = surveyIdMap.get(id);
                if (surveyId == null) {
                    throw exception(ANSWER_NOT_EXISTS);
                }
                if (updateAnswerStatus(surveyId, id, updateReqVO.getStatus(), updateReqVO.getRemark())) {
                    respVO.setSuccess(respVO.getSuccess() + 1);
                } else {
                    respVO.setSkipped(respVO.getSkipped() + 1);
                }
            } catch (ServiceException e) {
                respVO.getFailures().add(new SurveyAnswerUpdateStatusRespVO.Failure(id, e.getMessage()));
            } catch (Exception e) {
                // 前面的答卷已经提交，不能让一份的意外错误丢掉整批结果
                log.error("[updateAnswerStatusList][id({}) status({}) 处理答卷失败]", id, updateReqVO.getStatus(), e);
                respVO.getFailures().add(new SurveyAnswerUpdateStatusRespVO.Failure(id, INTERNAL_SERVER_ERROR.getMsg()));
            }
        }
        return respVO;
    }

    /**
     * 作废或恢复一份答卷；经代理对象调用，每份独立事务
     *
     * @return 是否发生变更
     */
    private boolean updateAnswerStatus(Long surveyId, Long id, Integer status, String remark) {
        return SurveyAnswerStatusEnum.VALID.getStatus().equals(status)
                ? getSelf().restoreAnswer(surveyId, id, remark) : getSelf().invalidAnswer(surveyId, id, remark);
    }

    @Override
    public SurveyAnswerBatchRespVO auditAnswerList(SurveyAnswerAuditReqVO auditReqVO, Long userId) {
        // 1. 先由答卷查出问卷，再逐个问卷鉴权；任一问卷无权限时整批拒绝
        Map<Long, Long> surveyIdMap = convertMap(answerMapper.selectSimpleListByIds(auditReqVO.getIds()),
                SurveyAnswerDO::getId, SurveyAnswerDO::getSurveyId);
        new HashSet<>(surveyIdMap.values()).forEach(surveyId ->
                permissionService.validateSurveyWritable(surveyId, userId));
        // 2. 逐份审核；只更新审核状态与备注，不影响答卷状态、统计与名额
        String remark = StrUtil.emptyToNull(auditReqVO.getRemark());
        SurveyAnswerBatchRespVO respVO = new SurveyAnswerBatchRespVO();
        for (Long id : new TreeSet<>(auditReqVO.getIds())) {
            try {
                if (!surveyIdMap.containsKey(id)) {
                    throw exception(ANSWER_NOT_EXISTS);
                }
                updateAuditStatus(id, auditReqVO.getAuditStatus(), remark);
                respVO.setSuccess(respVO.getSuccess() + 1);
            } catch (ServiceException e) {
                respVO.getFailures().add(new SurveyAnswerBatchRespVO.Failure(id, e.getMessage()));
            } catch (Exception e) {
                // 前面的答卷已经审核，不能让一份的意外错误丢掉整批结果
                log.error("[auditAnswerList][id({}) auditStatus({}) 审核答卷失败]", id, auditReqVO.getAuditStatus(), e);
                respVO.getFailures().add(new SurveyAnswerBatchRespVO.Failure(id, INTERNAL_SERVER_ERROR.getMsg()));
            }
        }
        return respVO;
    }

    /**
     * 更新一份答卷的审核状态；影响 0 行时重新读取答卷，提示具体原因
     */
    private void updateAuditStatus(Long id, Integer auditStatus, String remark) {
        Integer validStatus = SurveyAnswerStatusEnum.VALID.getStatus();
        if (answerMapper.updateAuditStatusByIdAndStatus(id, validStatus, auditStatus, remark) > 0) {
            return;
        }
        SurveyAnswerDO answer = answerQueryService.validateAnswerExists(id);
        throw exception(validStatus.equals(answer.getStatus()) ? ANSWER_AUDIT_CHECKED_IN : ANSWER_AUDIT_NOT_VALID);
    }

    @Override
    public SurveyAnswerCheckInRespVO checkInAnswer(SurveyAnswerCheckInReqVO checkInReqVO, Long userId) {
        // 1. 校验权限，定位答卷并校验可以核销
        SurveyDO survey = permissionService.validateSurveyWritable(checkInReqVO.getSurveyId(), userId);
        SurveyAnswerDO answer = getCheckInAnswer(checkInReqVO);
        validateAnswerCheckIn(survey, answer);

        // 2. 条件更新；影响 0 行说明同时被他人核销，或状态已变化，重新读取后提示具体原因
        LocalDateTime now = LocalDateTime.now();
        if (answerMapper.updateCheckInTimeByIdAndStatus(
                answer.getId(), SurveyAnswerStatusEnum.VALID.getStatus(), now) == 0) {
            validateAnswerCheckIn(survey, getCheckInAnswer(checkInReqVO));
            throw exception(ANSWER_STATUS_CHANGED);
        }
        return new SurveyAnswerCheckInRespVO().setAnswerId(answer.getId()).setCheckInCode(answer.getCheckInCode())
                .setUserName(answerQueryService.getAnswerUserName(answer)).setCheckInTime(now).setRepeated(false);
    }

    /**
     * 按核销码或答卷编号定位要核销的答卷
     */
    private SurveyAnswerDO getCheckInAnswer(SurveyAnswerCheckInReqVO checkInReqVO) {
        Long surveyId = checkInReqVO.getSurveyId();
        if (StrUtil.isNotBlank(checkInReqVO.getCheckInCode())) {
            SurveyAnswerDO answer = answerMapper.selectBySurveyIdAndCheckInCode(surveyId,
                    SurveyAnswerUtils.normalizeCheckInCode(checkInReqVO.getCheckInCode()));
            if (answer == null) {
                throw exception(ANSWER_CHECK_IN_CODE_NOT_EXISTS);
            }
            return answer;
        }
        SurveyAnswerDO answer = answerMapper.selectById(checkInReqVO.getAnswerId());
        if (answer == null || ObjUtil.notEqual(answer.getSurveyId(), surveyId)) {
            throw exception(ANSWER_NOT_EXISTS);
        }
        return answer;
    }

    /**
     * 校验答卷可以核销；关闭签到核销后，已生成核销码的答卷仍可核销
     */
    @VisibleForTesting
    static void validateAnswerCheckIn(SurveyDO survey, SurveyAnswerDO answer) {
        if (Boolean.TRUE.equals(answer.getAnonymous())
                || (answer.getCheckInCode() == null && !SurveySettingUtils.isCheckInEnabled(survey))) {
            throw exception(ANSWER_CHECK_IN_NOT_SUPPORTED);
        }
        if (ObjUtil.notEqual(answer.getStatus(), SurveyAnswerStatusEnum.VALID.getStatus())) {
            throw exception(ANSWER_CHECK_IN_NOT_VALID);
        }
        if (answer.getCheckInTime() != null) {
            throw exception(ANSWER_CHECK_IN_REPEATED, LocalDateTimeUtil.formatNormal(answer.getCheckInTime()));
        }
        if (!SurveyAnswerAuditStatusEnum.isCheckInAllowed(answer.getAuditStatus())) {
            throw exception(ANSWER_CHECK_IN_NOT_APPROVED);
        }
    }

    @Override
    public void deleteAnswer(Long id, Long userId) {
        // 1. 校验
        SurveyAnswerDO answer = answerQueryService.validateAnswerExists(id);
        permissionService.validateSurveyOwner(answer.getSurveyId(), userId);

        // 2. 删除
        getSelf().deleteAnswerAndRelease(answer.getSurveyId(), id);
    }

    @Override
    public void restoreRecycledAnswer(Long id, Long userId) {
        // 1. 校验
        SurveyAnswerDO answer = validateRecycledAnswerExists(id);
        permissionService.validateSurveyOwner(answer.getSurveyId(), userId);

        // 2. 恢复
        getSelf().restoreRecycledAnswerAndOccupy(answer);
    }

    @Override
    public SurveyAnswerBatchRespVO restoreRecycledAnswerList(Collection<Long> ids, Long userId) {
        return processRecycledAnswerList(ids, userId, answer -> getSelf().restoreRecycledAnswerAndOccupy(answer));
    }

    @Override
    public void purgeRecycledAnswer(Long id, Long userId) {
        // 1. 校验
        SurveyAnswerDO answer = validateRecycledAnswerExists(id);
        permissionService.validateSurveyOwner(answer.getSurveyId(), userId);

        // 2. 彻底删除
        getSelf().purgeRecycledAnswerAndLog(id);
    }

    @Override
    public SurveyAnswerBatchRespVO purgeRecycledAnswerList(Collection<Long> ids, Long userId) {
        return processRecycledAnswerList(ids, userId, answer -> getSelf().purgeRecycledAnswerAndLog(answer.getId()));
    }

    /**
     * 校验答卷在回收站中
     */
    @VisibleForTesting
    SurveyAnswerDO validateRecycledAnswerExists(Long id) {
        SurveyAnswerDO answer = CollUtil.getFirst(answerMapper.selectRecycleListByIds(Collections.singleton(id)));
        if (answer == null) {
            throw exception(ANSWER_NOT_RECYCLED);
        }
        return answer;
    }

    /**
     * 逐份处理回收站中的答卷，单份失败不影响其它
     *
     * @param consumer 处理逻辑，须经代理对象调用，使每份独立事务
     */
    private SurveyAnswerBatchRespVO processRecycledAnswerList(Collection<Long> ids, Long userId,
                                                              Consumer<SurveyAnswerDO> consumer) {
        // 1. 先由答卷查出问卷，再逐个问卷鉴权；任一问卷无权限时整批拒绝
        Map<Long, SurveyAnswerDO> answerMap = convertMap(answerMapper.selectRecycleListByIds(ids), SurveyAnswerDO::getId);
        convertSet(answerMap.values(), SurveyAnswerDO::getSurveyId).forEach(surveyId ->
                permissionService.validateSurveyOwner(surveyId, userId));
        // 2. 逐份处理
        SurveyAnswerBatchRespVO respVO = new SurveyAnswerBatchRespVO();
        for (Long id : new TreeSet<>(ids)) {
            try {
                SurveyAnswerDO answer = answerMap.get(id);
                if (answer == null) {
                    throw exception(ANSWER_NOT_RECYCLED);
                }
                consumer.accept(answer);
                respVO.setSuccess(respVO.getSuccess() + 1);
            } catch (ServiceException e) {
                respVO.getFailures().add(new SurveyAnswerBatchRespVO.Failure(id, e.getMessage()));
            } catch (Exception e) {
                // 前面的答卷已经提交，不能让一份的意外错误丢掉整批结果
                log.error("[processRecycledAnswerList][id({}) 处理答卷失败]", id, e);
                respVO.getFailures().add(new SurveyAnswerBatchRespVO.Failure(id, INTERNAL_SERVER_ERROR.getMsg()));
            }
        }
        return respVO;
    }

    @Override
    public void deleteAnswerListBySurveyId(Long surveyId) {
        answerMapper.deleteListBySurveyId(surveyId);
        uploadSizeRedisDAO.delete(surveyId);
    }

    // ========== 答卷写入，经代理对象调用使事务生效 ==========

    /**
     * 提交答卷：在一个事务内写入答卷与投递日志，更新填报次数、名额与回收数量
     *
     * @param submitBO 提交上下文
     */
    @Transactional(rollbackFor = Exception.class)
    public void submitAnswer(SurveyAnswerSubmitReqBO submitBO) {
        SurveyDO survey = submitBO.getSurvey();
        SurveyAnswerDO answer = submitBO.getAnswer();
        boolean screened = SurveyAnswerStatusEnum.SCREENED.getStatus().equals(answer.getStatus());
        // 1. 校验问卷仍在收集，有效答卷同时将总量加 1；甄别淘汰不计总量
        surveyService.updateAnswerCountForSubmit(survey.getId(), answer.getAnonymous(), screened);
        // 2.1 更新问卷后再按提交标识判重，重复时整体回滚
        if (answerMapper.selectIdBySurveyIdAndClientAnswerId(survey.getId(), answer.getClientAnswerId()) != null) {
            throw exception(ANSWER_EXISTS);
        }
        // 2.2 校验答案不可重复；同一问卷的提交已在更新问卷时排队，并发提交相同答案时只有一份成功
        if (!screened) {
            validateNotRepeat(survey.getId(), submitBO.getSchema(), answer.getAnswers(), null);
        }
        // 2.3 核销短信验证码；排在其它校验之后，避免提交失败时浪费验证码
        useSmsCodes(submitBO);
        // 2.4 生成随机编号与核销码，登记微信填写人，写入答卷
        fillRandomNumbers(submitBO);
        if (!screened) {
            fillCheckInCode(survey, answer);
        }
        if (submitBO.getWechatOpenid() != null) {
            answer.setRespondentId(respondentService.saveWechatRespondent(survey.getId(),
                    submitBO.getWechatOpenid(), submitBO.getWechatNickname()));
        }
        answerMapper.insert(answer);
        // 3. 登记填报对象的提交次数
        if (answer.getRespondentId() != null) {
            respondentService.increaseSubmitCount(survey, answer.getRespondentId(), answer.getEndTime());
        }
        // 甄别淘汰不占名额、不推送
        if (screened) {
            return;
        }
        // 4. 占用名额，写入投递日志
        optionQuotaService.updateQuotaUsedCount(survey.getId(), submitBO.getSchema(), answer.getAnswers(),
                Collections.emptyList(), submitBO.getSlots());
        webhookLogService.createWebhookLogList(survey, answer, SurveyWebhookEventEnum.ANSWER_SUBMIT, ACTION_CREATE);
    }

    /**
     * 写入后台补录的答卷：在一个事务内写入答卷与投递日志，更新名额与回收数量
     *
     * 与 {@link #submitAnswer(SurveyAnswerSubmitReqBO)} 的区别：不校验收集状态，没有填报对象，也不核销短信验证码
     *
     * @param submitBO 提交上下文
     */
    @Transactional(rollbackFor = Exception.class)
    public void createAnswerAndOccupy(SurveyAnswerSubmitReqBO submitBO) {
        Long surveyId = submitBO.getSurvey().getId();
        SurveyAnswerDO answer = submitBO.getAnswer();
        boolean screened = SurveyAnswerStatusEnum.SCREENED.getStatus().equals(answer.getStatus());
        // 1. 有效答卷将总量加 1，同时与其它提交排队；再确认问卷没有被删除，匿名设置也没有变化
        if (!screened) {
            surveyService.updateAnswerCountForCreate(surveyId);
        }
        SurveyDO survey = surveyService.validateSurveyExists(surveyId);
        validateVersion(survey, answer.getVersion());
        // 更新问卷后再按提交标识判重，避免同一文件同时上传时重复导入
        if (answerMapper.selectIdBySurveyIdAndClientAnswerId(surveyId, answer.getClientAnswerId()) != null) {
            throw exception(ANSWER_EXISTS);
        }
        // 2. 校验答案不可重复，生成随机编号与核销码，写入答卷；甄别淘汰不占名额、不推送
        if (screened) {
            answerMapper.insert(answer);
            return;
        }
        validateNotRepeat(surveyId, submitBO.getSchema(), answer.getAnswers(), null);
        fillRandomNumbers(submitBO);
        fillCheckInCode(survey, answer);
        answerMapper.insert(answer);
        // 3. 占用名额，写入投递日志
        optionQuotaService.updateQuotaUsedCount(surveyId, submitBO.getSchema(), answer.getAnswers(),
                Collections.emptyList(), submitBO.getSlots());
        webhookLogService.createWebhookLogList(survey, answer, SurveyWebhookEventEnum.ANSWER_SUBMIT, ACTION_CREATE);
    }

    /**
     * 生成问卷内唯一的核销码；没有开启签到核销，或匿名答卷不生成
     *
     * 须在更新问卷之后调用：同一问卷的提交已经排队，并发时不会生成相同的核销码
     */
    private void fillCheckInCode(SurveyDO survey, SurveyAnswerDO answer) {
        if (!SurveySettingUtils.isCheckInEnabled(survey) || Boolean.TRUE.equals(answer.getAnonymous())) {
            return;
        }
        for (int i = 0; i < CHECK_IN_CODE_MAX_TIMES; i++) {
            String checkInCode = CHECK_IN_CODE_PREFIX + StrUtils.randomReadableString(CHECK_IN_CODE_RANDOM_LENGTH);
            if (answerMapper.selectCountBySurveyIdAndCheckInCode(survey.getId(), checkInCode) == 0) {
                answer.setCheckInCode(checkInCode);
                return;
            }
        }
        throw exception(ANSWER_CHECK_IN_CODE_GENERATE_FAIL);
    }

    /**
     * 核销手机号题的短信验证码；答案已清洗，只包含可见且已填写的题目
     */
    private void useSmsCodes(SurveyAnswerSubmitReqBO submitBO) {
        SurveyAnswerDO answer = submitBO.getAnswer();
        Set<String> usedMobiles = new HashSet<>();
        for (SurveyQuestion question : submitBO.getSchema().getQuestions()) {
            String mobile = SurveyValueUtils.isVerifySms(question)
                    ? SurveyValueUtils.toText(answer.getAnswers().get(question.getKey())) : null;
            if (StrUtil.isEmpty(mobile)) {
                continue;
            }
            String code = getSmsCode(submitBO.getSmsCodes(), question.getKey());
            if (StrUtil.isEmpty(code)) {
                throw exception(ANSWER_SMS_CODE_REQUIRED, SurveySlotUtils.getQuestionNumber(submitBO.getSchema(),
                        answer.getAnswers(), question.getKey()));
            }
            // 验证码只能使用一次，多道题填写同一手机号时只核销一次
            if (usedMobiles.add(mobile)) {
                smsCodeApi.useSmsCode(new SmsCodeUseReqDTO().setMobile(mobile).setCode(code)
                        .setScene(SmsSceneEnum.ADMIN_SURVEY_MOBILE_VERIFY.getScene()).setUsedIp(answer.getUserIp()));
            }
        }
    }

    /**
     * 获得题目的短信验证码，未填写时返回空
     */
    private static String getSmsCode(Map<String, String> smsCodes, String questionKey) {
        return smsCodes != null ? StrUtil.trim(smsCodes.get(questionKey)) : null;
    }

    /**
     * 为可见的随机编号题生成编号；同一问卷的提交已在更新问卷时排队，并发提交不会生成相同编号
     */
    private void fillRandomNumbers(SurveyAnswerSubmitReqBO submitBO) {
        SurveyAnswerDO answer = submitBO.getAnswer();
        for (SurveyQuestion question : submitBO.getRandomNumberQuestions()) {
            answer.getAnswers().put(question.getKey(),
                    generateRandomNumber(answer.getSurveyId(), question, answer.getEndTime().toLocalDate()));
        }
    }

    @Override
    public void fillRandomNumbers(Long surveyId, SurveySchema schema, SurveyEvaluateResult result, Map<String, Object> answers) {
        for (SurveyQuestion question : schema.getQuestions()) {
            if (isRandomNumber(question) && result.getVisibleKeys().contains(question.getKey())
                    && answers.get(question.getKey()) == null) {
                answers.put(question.getKey(), generateRandomNumber(surveyId, question, LocalDate.now()));
            }
        }
    }

    /**
     * 生成不与同一问卷有效答卷重复的编号
     */
    private String generateRandomNumber(Long surveyId, SurveyQuestion question, LocalDate date) {
        for (int i = 0; i < RANDOM_NUMBER_MAX_TIMES; i++) {
            String code = SurveyRandomNumberUtils.generate(question, date);
            SurveyAnswerFilterReqBO filter = new SurveyAnswerFilterReqBO().setQuestionKey(question.getKey())
                    .setOperator(SurveyAnswerFilterOperatorEnum.EQ.getOperator()).setValue(code);
            SurveyAnswerQueryReqBO query = new SurveyAnswerQueryReqBO().setSurveyId(surveyId)
                    .setStatus(SurveyAnswerStatusEnum.VALID.getStatus()).setFilters(Collections.singletonList(filter));
            if (CollUtil.isEmpty(answerQueryService.getMatchedAnswerList(query,
                    (answer, schema) -> code.equals(answer.getAnswers().get(question.getKey())), 1))) {
                return code;
            }
        }
        throw exception(ANSWER_RANDOM_NUMBER_GENERATE_FAIL);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateAnswer(Long surveyId, Long id, Function<SurveyAnswerDO, SurveyAnswerDO> function) {
        // 1.1 先锁定问卷，与提交、作废等操作排队；必须是事务内的第一条 SQL，否则后续会读到加锁之前的旧答卷
        surveyService.lockSurvey(surveyId);
        // 1.2 读取最新的答卷，再计算修改后的答案
        SurveyDO survey = surveyService.validateSurveyExists(surveyId);
        SurveyAnswerDO answer = answerQueryService.validateAnswerExists(id);
        SurveyAnswerDO updateObj = function.apply(answer).setId(id);
        // 2.1 校验答案不可重复，排除自身
        SurveySchema schema = versionService.getSchema(surveyId, answer.getVersion());
        Integer status = ObjUtil.defaultIfNull(updateObj.getStatus(), answer.getStatus());
        if (SurveyAnswerStatusEnum.VALID.getStatus().equals(status)) {
            validateNotRepeat(surveyId, schema, updateObj.getAnswers(), id);
        }
        // 2.2 更新答卷，并按前后差异更新名额
        optionQuotaService.updateQuotaUsedCount(surveyId, schema, updateObj.getAnswers(),
                SurveySlotKeyUtils.build(schema, answer.getAnswers()),
                SurveySlotKeyUtils.build(schema, updateObj.getAnswers()));
        int updateCount = answerMapper.updateByIdAndStatus(updateObj, answer.getStatus());
        if (updateCount == 0) {
            // 答卷已被作废或删除，名额已经释放，须整体回滚
            throw exception(ANSWER_STATUS_CHANGED);
        }
        // 3. 写入投递日志
        webhookLogService.createWebhookLogList(survey, answerMapper.selectById(id),
                SurveyWebhookEventEnum.ANSWER_UPDATE, ACTION_UPDATE);
    }

    /**
     * 校验开启了「答案不可重复」的题目，答案没有出现在其它有效答卷中；没有这类题目或都未作答时，不查询数据库
     *
     * @param excludeAnswerId 不参与比对的答卷编号，修改答卷时为自身，可为空
     */
    @VisibleForTesting
    void validateNotRepeat(Long surveyId, SurveySchema schema, Map<String, Object> answers, Long excludeAnswerId) {
        for (SurveyQuestion question : schema.getQuestions()) {
            String value = SurveyAnswerUtils.isNotRepeat(question)
                    ? SurveyAnswerUtils.getNotRepeatValue(question, answers.get(question.getKey())) : null;
            if (value == null) {
                continue;
            }
            // 由数据库先按答案缩小范围，再在内存中精确比对；数值写法不唯一，只按题目缩小范围
            boolean number = SurveyQuestionTypeEnum.INPUT_NUMBER.getType().equals(question.getType());
            SurveyAnswerFilterReqBO filter = new SurveyAnswerFilterReqBO().setQuestionKey(question.getKey())
                    .setOperator(SurveyAnswerFilterOperatorEnum.EQ.getOperator()).setValue(value)
                    .setNumberValue(number ? SurveyValueUtils.toDecimal(value) : null);
            SurveyAnswerQueryReqBO query = new SurveyAnswerQueryReqBO().setSurveyId(surveyId)
                    .setStatus(SurveyAnswerStatusEnum.VALID.getStatus()).setFilters(Collections.singletonList(filter));
            List<SurveyAnswerDO> repeatedAnswers = answerQueryService.getMatchedAnswerList(query, (item, itemSchema) ->
                    ObjUtil.notEqual(item.getId(), excludeAnswerId)
                            && value.equals(SurveyAnswerUtils.getNotRepeatValue(question, item.getAnswers().get(question.getKey()))), 1);
            if (CollUtil.isNotEmpty(repeatedAnswers)) {
                throw exception(ANSWER_DUPLICATE_VALUE, SurveySlotUtils.getQuestionNumber(schema, answers, question.getKey()),
                        SurveyTextUtils.truncate(SurveyTextUtils.toPlainText(question.getTitle()), 30));
            }
        }
    }

    /**
     * 作废答卷，释放填报次数、名额与回收数量
     *
     * @param surveyId 答卷所属的问卷编号；由调用方在事务外查询
     * @param id 答卷编号
     * @param remark 备注
     * @return 是否发生变更；状态已不是有效时返回 false
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean invalidAnswer(Long surveyId, Long id, String remark) {
        // 1.1 先锁定问卷再读取答卷，避免答卷同时被修改时，按旧答案释放名额
        surveyService.lockSurvey(surveyId);
        // 1.2 更新状态
        SurveyAnswerDO answer = answerQueryService.validateAnswerExists(id);
        SurveyDO survey = surveyService.validateSurveyExists(surveyId);
        if (ObjUtil.notEqual(answer.getStatus(), SurveyAnswerStatusEnum.VALID.getStatus())
                || !updateStatus(answer, SurveyAnswerStatusEnum.INVALID, remark)) {
            return false;
        }
        // 2. 释放填报次数、名额与总量
        releaseAnswer(answer);
        // 3. 写入投递日志
        webhookLogService.createWebhookLogList(survey, answer,
                SurveyWebhookEventEnum.ANSWER_STATUS_CHANGE, ACTION_INVALID);
        return true;
    }

    /**
     * 释放有效答卷的全部占用：填报次数、名额与总量
     */
    private void releaseAnswer(SurveyAnswerDO answer) {
        // 1. 填报次数减 1；公开访问的答卷没有填报对象
        if (answer.getRespondentId() != null) {
            respondentService.decreaseSubmitCount(answer.getRespondentId());
        }
        // 2. 释放答案占用的名额
        SurveySchema schema = versionService.getSchema(answer.getSurveyId(), answer.getVersion());
        optionQuotaService.updateQuotaUsedCount(answer.getSurveyId(), schema, answer.getAnswers(),
                SurveySlotKeyUtils.build(schema, answer.getAnswers()), Collections.emptyList());
        // 3. 回收总量减 1
        surveyService.decreaseAnswerCount(answer.getSurveyId());
    }

    /**
     * 恢复答卷，重新占用填报次数、名额与回收数量；不足，或答案与其它有效答卷重复时抛出异常
     *
     * @param surveyId 答卷所属的问卷编号；由调用方在事务外查询
     * @param id 答卷编号
     * @param remark 备注
     * @return 是否发生变更；状态已不是作废时返回 false
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean restoreAnswer(Long surveyId, Long id, String remark) {
        // 1.1 先锁定问卷再读取答卷，与提交、修改等操作排队
        surveyService.lockSurvey(surveyId);
        // 1.2 更新状态
        SurveyAnswerDO answer = answerQueryService.validateAnswerExists(id);
        SurveyDO survey = surveyService.validateSurveyExists(surveyId);
        if (SurveyAnswerStatusEnum.SCREENED.getStatus().equals(answer.getStatus())) {
            throw exception(ANSWER_SCREENED_CANNOT_RESTORE);
        }
        if (SurveyAnswerStatusEnum.VALID.getStatus().equals(answer.getStatus())
                || !updateStatus(answer, SurveyAnswerStatusEnum.VALID, remark)) {
            return false;
        }
        // 2.1 校验答案不可重复；作废期间，相同答案可能已被他人提交
        SurveySchema schema = versionService.getSchema(surveyId, answer.getVersion());
        validateNotRepeat(surveyId, schema, answer.getAnswers(), id);
        // 2.2 重新登记填报次数，占用名额
        occupyAnswer(survey, answer, schema);
        // 2.3 总量加 1
        surveyService.updateAnswerCountForRestore(surveyId);
        // 3. 写入投递日志
        webhookLogService.createWebhookLogList(survey, answer,
                SurveyWebhookEventEnum.ANSWER_STATUS_CHANGE, ACTION_RESTORE);
        return true;
    }

    /**
     * 恢复答卷时，重新登记填报次数并占用名额；不足时抛出异常。总量由调用方更新
     */
    private void occupyAnswer(SurveyDO survey, SurveyAnswerDO answer, SurveySchema schema) {
        // 1. 填报次数加 1；公开访问与后台补录的答卷没有填报对象
        if (answer.getRespondentId() != null) {
            Long respondentId = respondentService.increaseSubmitCountForRestore(survey, answer.getRespondentId(), answer.getUserId());
            // 原对象已移除时，会关联到同一员工的新对象
            if (ObjUtil.notEqual(respondentId, answer.getRespondentId())) {
                answerMapper.updateById(new SurveyAnswerDO().setId(answer.getId()).setRespondentId(respondentId));
                answer.setRespondentId(respondentId);
            }
        }
        // 2. 占用名额
        optionQuotaService.updateQuotaUsedCount(answer.getSurveyId(), schema, answer.getAnswers(),
                Collections.emptyList(), SurveySlotKeyUtils.build(schema, answer.getAnswers()));
    }

    /**
     * 从回收站恢复答卷；有效答卷重新占用填报次数、名额与回收数量，作废与甄别淘汰的答卷只恢复记录
     *
     * @param recycledAnswer 回收站中的答卷；须在事务外查询，否则查重时会读到更新问卷之前的旧数据
     */
    @Transactional(rollbackFor = Exception.class)
    public void restoreRecycledAnswerAndOccupy(SurveyAnswerDO recycledAnswer) {
        Long id = recycledAnswer.getId();
        Long surveyId = recycledAnswer.getSurveyId();
        boolean valid = SurveyAnswerStatusEnum.VALID.getStatus().equals(recycledAnswer.getStatus());
        // 1.1 先锁定问卷，与其它提交排队
        surveyService.lockSurvey(surveyId);
        // 1.2 有效答卷将总量加 1
        if (valid) {
            surveyService.updateAnswerCountForRestore(surveyId);
        }
        SurveyDO survey = surveyService.validateSurveyExists(surveyId);

        // 2. 恢复答卷；删除后填写人可能用同一个提交标识重新提交过，不能同时存在两份
        if (answerMapper.selectIdBySurveyIdAndClientAnswerId(surveyId, recycledAnswer.getClientAnswerId()) != null) {
            throw exception(ANSWER_RESTORE_EXISTS);
        }
        int updateCount = answerMapper.restoreByIdAndStatus(id, recycledAnswer.getStatus(), LocalDateTime.now());
        if (updateCount == 0) {
            throw exception(ANSWER_NOT_RECYCLED);
        }
        if (!valid) {
            return;
        }

        // 3. 校验答案不可重复，重新登记填报次数、占用名额
        SurveyAnswerDO answer = answerQueryService.validateAnswerExists(id);
        SurveySchema schema = versionService.getSchema(surveyId, answer.getVersion());
        validateNotRepeat(surveyId, schema, answer.getAnswers(), id);
        occupyAnswer(survey, answer, schema);

        // 4. 写入投递日志
        webhookLogService.createWebhookLogList(survey, answer,
                SurveyWebhookEventEnum.ANSWER_STATUS_CHANGE, ACTION_RESTORE);
    }

    /**
     * 物理删除回收站中的答卷及其投递日志；占用在移入回收站时已经释放
     *
     * @param id 答卷编号
     */
    @Transactional(rollbackFor = Exception.class)
    public void purgeRecycledAnswerAndLog(Long id) {
        int deleteCount = answerMapper.deleteRecycledById(id);
        if (deleteCount == 0) {
            throw exception(ANSWER_NOT_RECYCLED);
        }
        webhookLogService.deleteWebhookLogListByAnswerId(id);
    }

    /**
     * 更新答卷状态，并同步到传入的答卷对象，供后续推送使用
     *
     * @return 是否更新成功；状态已被其他请求修改时返回 false，避免重复释放或占用
     */
    private boolean updateStatus(SurveyAnswerDO answer, SurveyAnswerStatusEnum status, String remark) {
        if (answerMapper.updateStatusByIdAndStatus(answer.getId(), answer.getStatus(), status.getStatus(), remark) == 0) {
            return false;
        }
        answer.setStatus(status.getStatus()).setReviewRemark(remark);
        return true;
    }

    /**
     * 删除答卷，移入回收站，并释放全部占用；不校验权限，由调用方负责
     *
     * @param surveyId 答卷所属的问卷编号；由调用方在事务外查询
     * @param id 答卷编号
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteAnswerAndRelease(Long surveyId, Long id) {
        // 1.1 先锁定问卷再读取答卷，避免答卷同时被修改时，按旧答案释放名额
        surveyService.lockSurvey(surveyId);
        // 1.2 删除答卷，有效答卷同时释放占用
        SurveyAnswerDO answer = answerQueryService.validateAnswerExists(id);
        SurveyDO survey = surveyService.validateSurveyExists(surveyId);
        if (answerMapper.deleteByIdAndStatus(id, answer.getStatus()) == 0) {
            throw exception(ANSWER_NOT_EXISTS);
        }
        if (SurveyAnswerStatusEnum.VALID.getStatus().equals(answer.getStatus())) {
            releaseAnswer(answer);
        }
        // 2.1 清空投递日志中的答卷内容，并终止未完成的投递
        webhookLogService.clearRequestBodyByAnswerId(id);
        // 2.2 写入删除事件的投递日志；必须在清空之后，否则会被一并清空
        webhookLogService.createWebhookLogList(survey, answer, SurveyWebhookEventEnum.ANSWER_DELETE, ACTION_DELETE);
    }

    // ========== 作答计时 ==========

    @Override
    public Integer openAnswerForm(SurveySubmitReqBO submitBO) {
        // 1. 只有设置了答题限时或最短答题时长，且能识别填写人时，才需要计时
        SurveyDO survey = submitBO.getSurvey();
        SurveyDO.Collect collect = SurveySettingUtils.getCollect(survey);
        String identity = buildOpenIdentity(submitBO);
        if (identity == null || (collect.getAnswerTimeLimit() == null && collect.getMinAnswerDuration() == null)) {
            return null;
        }

        // 2. 记录首次打开时间；此前暂存过的，从已累计的作答用时继续计算
        Duration timeout = OPEN_TIME_TIMEOUT.plusMinutes(ObjUtil.defaultIfNull(collect.getAnswerTimeLimit(), 0));
        answerOpenTimeRedisDAO.setIfAbsent(survey.getId(), identity,
                LocalDateTime.now().minusSeconds(getDraftDuration(submitBO)), timeout);
        return getElapsedDuration(submitBO);
    }

    @Override
    public List<String> drawQuestionList(SurveySubmitReqBO submitBO) {
        // 1. 没有开启时无需抽题
        SurveyDO survey = submitBO.getSurvey();
        SurveySchema schema = versionService.getSchema(survey.getId(), survey.getVersion());
        if (!SurveyRandomDrawUtils.isEnabled(schema)) {
            return null;
        }

        // 2. 优先复用已有的结果，其次使用云端草稿中的结果；都没有时重新抽题
        List<String> drawnQuestionKeys = getDrawnQuestionKeys(submitBO, survey.getVersion(), schema);
        boolean drawn = drawnQuestionKeys != null;
        if (!drawn) {
            drawnQuestionKeys = getDraftDrawnQuestionKeys(submitBO, schema);
        }
        if (drawnQuestionKeys == null) {
            drawnQuestionKeys = SurveyRandomDrawUtils.draw(schema);
        }

        // 3. 保存结果；无法识别填写人时不保存，提交时校验前端传回的结果
        String identity = buildOpenIdentity(submitBO);
        if (identity == null) {
            return drawnQuestionKeys;
        }
        SurveyDrawPoolRedisDAO.DrawData data = new SurveyDrawPoolRedisDAO.DrawData().setVersion(survey.getVersion())
                .setDrawnQuestionKeys(drawnQuestionKeys);
        if (!drawn && !drawPoolRedisDAO.saveIfAbsent(survey.getId(), identity, data)) {
            // 同时打开的另一个页面已经抽题，使用它的结果；此前版本的结果则直接覆盖
            List<String> latestKeys = getDrawnQuestionKeys(submitBO, survey.getVersion(), schema);
            data.setDrawnQuestionKeys(ObjUtil.defaultIfNull(latestKeys, drawnQuestionKeys));
        }
        drawPoolRedisDAO.save(survey.getId(), identity, data);
        return data.getDrawnQuestionKeys();
    }

    /**
     * 获得服务端保存的抽题结果；没有保存、版本不一致或不再合法时返回空
     */
    private List<String> getDrawnQuestionKeys(SurveySubmitReqBO submitBO, Integer version, SurveySchema schema) {
        String identity = buildOpenIdentity(submitBO);
        SurveyDrawPoolRedisDAO.DrawData data = identity != null
                ? drawPoolRedisDAO.get(submitBO.getSurvey().getId(), identity) : null;
        return data != null && version.equals(data.getVersion())
                && SurveyRandomDrawUtils.isValid(schema, data.getDrawnQuestionKeys()) ? data.getDrawnQuestionKeys() : null;
    }

    /**
     * 获得云端草稿中的抽题结果；草稿的保留时间更长，避免恢复草稿后换题
     */
    private List<String> getDraftDrawnQuestionKeys(SurveySubmitReqBO submitBO, SurveySchema schema) {
        SurveyDO survey = submitBO.getSurvey();
        String identity = buildDraftIdentity(submitBO);
        if (identity == null || !SurveySettingUtils.isTempSaveEnabled(survey)) {
            return null;
        }
        SurveyAnswerDraftRedisDAO.DraftData draft = answerDraftRedisDAO.get(survey.getId(), identity);
        return draft != null && survey.getVersion().equals(draft.getVersion())
                && SurveyRandomDrawUtils.isValid(schema, draft.getDrawnQuestionKeys()) ? draft.getDrawnQuestionKeys() : null;
    }

    /**
     * 获得本次提交的抽题结果，不合法时抛出异常；没有开启抽题时返回空
     */
    private List<String> getSubmitDrawnQuestionKeys(SurveySubmitReqBO submitBO, SurveyVersionDO version, SurveySchema schema) {
        if (!SurveyRandomDrawUtils.isEnabled(schema)) {
            return null;
        }
        // 1. 以服务端保存的结果为准；没有时使用前端传回的结果，并校验合法
        List<String> submitKeys = submitBO.getDrawnQuestionKeys();
        List<String> drawnQuestionKeys = getDrawnQuestionKeys(submitBO, version.getVersion(), schema);
        if (drawnQuestionKeys == null) {
            drawnQuestionKeys = submitKeys;
        }
        // 2. 两者不一致时，页面展示的不是当前抽中的题目，不能继续提交
        if (!SurveyRandomDrawUtils.isValid(schema, drawnQuestionKeys)
                || (submitKeys != null && !new HashSet<>(submitKeys).equals(new HashSet<>(drawnQuestionKeys)))) {
            throw exception(ANSWER_RANDOM_DRAW_INVALID);
        }
        return drawnQuestionKeys;
    }

    /**
     * 构建首次打开时间与抽题结果的填写人标识；打开表单与提交时须一致
     */
    private static String buildOpenIdentity(SurveySubmitReqBO submitBO) {
        return SurveyAnswerOpenTimeRedisDAO.buildIdentity(submitBO.getSurvey().getId(), submitBO.getUserId(),
                submitBO.getRespondent(), submitBO.getWechatOpenid(), submitBO.getDeviceId());
    }

    /**
     * 构建云端暂存草稿的填写人标识；没有稳定身份时返回空
     */
    private static String buildDraftIdentity(SurveySubmitReqBO submitBO) {
        return SurveyAnswerDraftRedisDAO.buildIdentity(submitBO.getUserId(), submitBO.getRespondent(),
                submitBO.getWechatOpenid());
    }

    /**
     * 获得云端暂存草稿已累计的作答用时，单位：秒；没有草稿时返回 0
     */
    private int getDraftDuration(SurveySubmitReqBO submitBO) {
        String identity = buildDraftIdentity(submitBO);
        if (identity == null || !SurveySettingUtils.isTempSaveEnabled(submitBO.getSurvey())) {
            return 0;
        }
        SurveyAnswerDraftRedisDAO.DraftData draft = answerDraftRedisDAO.get(submitBO.getSurvey().getId(), identity);
        return draft != null ? ObjUtil.defaultIfNull(draft.getDuration(), 0) : 0;
    }

    /**
     * 获得服务端确认的已用时，从首次打开表单开始计算
     *
     * @return 已用时，单位：秒；没有首次打开的记录时返回空，此时只能使用前端上报的用时
     */
    private Integer getElapsedDuration(SurveySubmitReqBO submitBO) {
        String identity = buildOpenIdentity(submitBO);
        LocalDateTime openTime = identity != null
                ? answerOpenTimeRedisDAO.get(submitBO.getSurvey().getId(), identity) : null;
        return openTime != null ? (int) Math.max(0, Duration.between(openTime, LocalDateTime.now()).getSeconds()) : null;
    }

    // ========== 上传附件 ==========

    @Override
    @SneakyThrows
    public SurveyUploadRespVO uploadFile(SurveyDO survey, Integer version, String questionKey,
                                         MultipartFile file) {
        // 1.1 获得题目；口径与提交答卷一致：接受打开时的旧版本，匿名口径已变化的除外
        Integer validVersion = version != null ? validateVersion(survey, version).getVersion() : survey.getVersion();
        SurveyQuestion question = SurveyFileUtils.findQuestion(
                versionService.getSchema(survey.getId(), validVersion).getQuestions(), questionKey);
        // 1.2 校验文件的类型与大小
        String originalName = FileUtil.getName(StrUtil.nullToEmpty(file.getOriginalFilename()));
        String extension = StrUtil.nullToEmpty(FileUtil.extName(originalName)).toLowerCase();
        SurveyFileUtils.validateFile(question, extension, file.getSize(), answerQueryService.getMaxUploadMb());
        // 1.3 校验单个问卷的附件总大小
        Integer maxSurveyUploadMb = surveyProperties.getMaxSurveyUploadMb();
        if (uploadSizeRedisDAO.get(survey.getId()) + file.getSize() > maxSurveyUploadMb * 1024L * 1024L) {
            throw exception(SHARE_UPLOAD_QUOTA_EXCEEDED, maxSurveyUploadMb);
        }
        // 1.4 校验文件的内容与扩展名一致
        byte[] content = IoUtil.readBytes(file.getInputStream());
        SurveyFileUtils.validateFileContent(extension, content);

        // 2. 上传，成功后累计大小；文件名由后端生成，避免覆盖与猜测
        String fileName = IdUtil.fastSimpleUUID() + "." + extension;
        String url = fileApi.createFile(content, fileName, null, FileUtil.getMimeType(fileName));
        uploadSizeRedisDAO.increment(survey.getId(), file.getSize());
        // 匿名问卷不返回原始文件名，它可能含有姓名
        return new SurveyUploadRespVO(Boolean.TRUE.equals(survey.getAnonymous()) ? fileName : originalName,
                url, file.getSize());
    }

    // ========== 短信验证码 ==========

    @Override
    public void sendSmsCode(SurveyDO survey, String questionKey, String mobile, String userIp) {
        // 1.1 校验题目；子表单内的手机号不支持短信验证码
        SurveySchema schema = versionService.getSchema(survey.getId(), survey.getVersion());
        SurveyQuestion question = CollUtil.findOne(schema.getQuestions(), item -> item.getKey().equals(questionKey));
        if (question == null || !SurveyValueUtils.isVerifySms(question)) {
            throw exception(ANSWER_SMS_QUESTION_INVALID);
        }
        // 1.2 校验手机号；与提交时使用相同的标准化规则，保证核销时手机号一致
        String validMobile = SurveyValueUtils.toText(SurveyAnswerNormalizer.normalize(question, mobile));
        if (!ValidationUtils.isMobile(validMobile)) {
            throw exception(ANSWER_INVALID, "手机号格式不正确");
        }

        // 2. 发送
        smsCodeApi.sendSmsCode(new SmsCodeSendReqDTO().setMobile(validMobile)
                .setScene(SmsSceneEnum.ADMIN_SURVEY_MOBILE_VERIFY.getScene()).setCreateIp(userIp));
    }

    // ========== 提交答卷 ==========

    @Override
    public SurveySubmitRespVO submit(SurveySubmitReqBO submitBO) {
        // 1. 幂等；排在状态、限次与验证码之前，断网重试时不会误报已截止或验证码失效
        if (answerMapper.selectIdBySurveyIdAndClientAnswerId(
                submitBO.getSurvey().getId(), submitBO.getClientAnswerId()) != null) {
            return new SurveySubmitRespVO().setOutcome(SurveySubmitOutcomeEnum.DUPLICATED.getOutcome());
        }
        // 2. 校验渠道没有停用
        SurveySettingUtils.validateChannelEnabled(submitBO.getSurvey(), submitBO.getChannelCode());
        // 3. 提交
        return submitNewAnswer(submitBO);
    }

    /**
     * 提交新答卷
     */
    private SurveySubmitRespVO submitNewAnswer(SurveySubmitReqBO submitBO) {
        // 1.1 校验状态、限次与答题限时
        SurveyDO survey = submitBO.getSurvey();
        SurveyDO.Collect collect = SurveySettingUtils.getCollect(survey);
        answerQueryService.validateShareOpen(survey);
        SurveyRespondentUtils.validateRespondentLimit(survey, submitBO.getRespondent());
        validateAnswerTimeLimit(submitBO, collect);
        // 1.2 校验人机验证与版本
        if (submitBO.getUserId() == null && answerQueryService.isCaptchaRequired(survey, submitBO.getUserIp())) {
            // 未传入校验逻辑时拒绝提交，避免新增入口遗漏后跳过人机验证
            if (submitBO.getCaptchaValidator() == null) {
                log.error("[submitNewAnswer][问卷({}) 已开启滑块验证，但未传入校验逻辑，拒绝提交]", survey.getId());
                throw exception(SHARE_CAPTCHA_ERROR);
            }
            submitBO.getCaptchaValidator().run();
        }
        SurveyVersionDO version = validateVersion(survey, submitBO.getVersion());
        // 2.1 校验答案，以版本内容为准重算逻辑与得分；没有抽中的题目不校验、不保存
        SurveySchema schema = getResolvedSchema(survey, version);
        List<String> drawnQuestionKeys = getSubmitDrawnQuestionKeys(submitBO, version, schema);
        SurveyAnswerSubmitReqBO answerSubmitBO = buildAnswerSubmitBO(submitBO, version, drawnQuestionKeys != null
                ? SurveyRandomDrawUtils.buildDrawnSchema(schema, drawnQuestionKeys) : schema);
        answerSubmitBO.getAnswer().setDrawnQuestionKeys(drawnQuestionKeys);
        validateMinAnswerDuration(submitBO, answerSubmitBO.getAnswer());
        // 2.2 全员问卷的员工在提交事务之前登记为填报对象
        SurveyRespondentDO respondent = submitBO.getRespondent();
        if (respondent == null && submitBO.getUserId() != null) {
            respondent = respondentService.ensureRespondentExists(survey, submitBO.getUserId());
        }
        answerSubmitBO.getAnswer().setRespondentId(respondent != null ? respondent.getId() : null);
        // 已通过白名单识别填写人时不再登记；匿名答卷不能关联微信身份，只按散列限次
        if (respondent == null && !Boolean.TRUE.equals(answerSubmitBO.getAnswer().getAnonymous())) {
            answerSubmitBO.setWechatOpenid(submitBO.getWechatOpenid()).setWechatNickname(submitBO.getWechatNickname());
        }
        // 3. 落库
        submitAnswerWithLimit(submitBO, collect, answerSubmitBO);
        // 4. 清除云端草稿、打开时间与抽题结果，提醒负责人，并构建提交结果
        clearAnswerDraft(submitBO);
        clearAnswerOpenTime(submitBO);
        clearDrawPool(submitBO);
        if (SurveyAnswerStatusEnum.VALID.getStatus().equals(answerSubmitBO.getAnswer().getStatus())) {
            sendOwnerMail(survey, collect);
        }
        return buildResult(survey, collect, answerSubmitBO);
    }

    /**
     * 校验版本；接受打开时的旧版本，匿名设置已变化的除外
     */
    @VisibleForTesting
    SurveyVersionDO validateVersion(SurveyDO survey, Integer version) {
        SurveyVersionDO versionDO = versionService.getVersion(survey.getId(), version);
        if (versionDO == null || ObjUtil.notEqual(survey.getAnonymous(), versionDO.getAnonymous())) {
            throw exception(SHARE_VERSION_OUTDATED);
        }
        return versionDO;
    }

    /**
     * 校验答题限时，并用服务端确认的已用时修正前端上报的自动提交标识与作答用时
     */
    @VisibleForTesting
    void validateAnswerTimeLimit(SurveySubmitReqBO submitBO, SurveyDO.Collect collect) {
        Integer elapsedDuration = getElapsedDuration(submitBO);
        // 1. 服务端确认已到限时，或切屏达到上限，才按自动提交处理；否则按正常提交校验，避免伪造标识绕过必填与最短时长
        Integer timeLimit = collect.getAnswerTimeLimit();
        if (timeLimit != null) {
            int timeLimitSeconds = timeLimit * 60;
            boolean autoSubmit = isSwitchScreenExceeded(submitBO)
                    || (Boolean.TRUE.equals(submitBO.getAutoSubmit()) && elapsedDuration != null
                    && elapsedDuration >= timeLimitSeconds - AUTO_SUBMIT_EARLY_SECONDS);
            if (!autoSubmit && elapsedDuration != null && elapsedDuration > timeLimitSeconds + ANSWER_TIMEOUT_GRACE_SECONDS) {
                throw exception(SHARE_ANSWER_TIMEOUT, timeLimit);
            }
            submitBO.setAutoSubmit(autoSubmit);
        }
        // 2. 作答用时不能超过服务端确认的已用时，避免上报过大的用时绕过最短时长
        if (elapsedDuration != null) {
            submitBO.setDuration(Math.min(ObjUtil.defaultIfNull(submitBO.getDuration(), 0), elapsedDuration));
        }
    }

    /**
     * 是否按答题限时结束，或切屏达到上限后的自动提交处理；两者都没有设置时始终为否，避免绕过必填校验
     */
    private static boolean isAutoSubmit(SurveySubmitReqBO submitBO) {
        return Boolean.TRUE.equals(submitBO.getAutoSubmit())
                && (SurveySettingUtils.getCollect(submitBO.getSurvey()).getAnswerTimeLimit() != null
                || isSwitchScreenExceeded(submitBO));
    }

    /**
     * 是否为切屏达到上限后的自动提交；没有设置切屏上限，或切屏次数未达到上限时为否
     */
    private static boolean isSwitchScreenExceeded(SurveySubmitReqBO submitBO) {
        Integer maxSwitchScreenCount = SurveySettingUtils.getMaxSwitchScreenCount(submitBO.getSurvey());
        return Boolean.TRUE.equals(submitBO.getAutoSubmit()) && maxSwitchScreenCount != null
                && submitBO.getSwitchScreenCount() != null && submitBO.getSwitchScreenCount() >= maxSwitchScreenCount;
    }

    /**
     * 校验最短答题时长；自动提交与甄别淘汰的答卷不校验
     */
    @VisibleForTesting
    static void validateMinAnswerDuration(SurveySubmitReqBO submitBO, SurveyAnswerDO answer) {
        Integer minAnswerDuration = SurveySettingUtils.getCollect(submitBO.getSurvey()).getMinAnswerDuration();
        if (minAnswerDuration == null || isAutoSubmit(submitBO)
                || SurveyAnswerStatusEnum.SCREENED.getStatus().equals(answer.getStatus())) {
            return;
        }
        if (answer.getDuration() < minAnswerDuration) {
            throw exception(SHARE_DURATION_TOO_SHORT, minAnswerDuration);
        }
    }

    /**
     * 校验答案，并构建要保存的答卷
     *
     * @param schema 版本内容，已填充当前可选的动态选项
     */
    private SurveyAnswerSubmitReqBO buildAnswerSubmitBO(SurveySubmitReqBO submitBO, SurveyVersionDO version,
                                                        SurveySchema schema) {
        SurveyDO survey = submitBO.getSurvey();
        // 1.1 公开填报不支持成员、部门选择题；问卷发布后仍可修改访问模式，因此提交时再次校验
        if (submitBO.getUserId() == null && !Boolean.TRUE.equals(submitBO.getAdminCreate())
                && SurveySchemaUtils.hasOrganizationSelect(schema)) {
            throw exception(SHARE_QUESTION_NOT_SUPPORTED);
        }
        // 1.2 校验答案；自动提交时不要求答完，只剔除不合法的答案
        boolean autoSubmit = isAutoSubmit(submitBO);
        Map<String, Object> rawAnswers = removeRandomNumbers(schema, submitBO.getAnswers());
        if (autoSubmit) {
            removeUnverifiedAnswers(schema, rawAnswers, submitBO.getSmsCodes());
            rawAnswers = SurveyAnswerEngine.removeInvalidAnswers(schema, rawAnswers);
        }
        SurveyEvaluateResult result = SurveyLogicEngine.evaluate(schema, rawAnswers);
        if (!autoSubmit) {
            validateAnswers(schema, result, rawAnswers);
        }
        Map<String, Object> answers = SurveyAnswerEngine.clean(schema, result, rawAnswers);
        // 1.3 校验成员、部门，并以真实名称作为快照；动态选项同样保存文案快照
        fillOrganizationNames(schema, answers, Collections.emptyMap());
        SurveyAnswerEngine.fillOptionLabels(schema, answers, Collections.emptyMap());
        // 2. 组装答卷；甄别淘汰不计分、不占名额，甄别淘汰与后台补录也无需审核
        boolean screened = SurveyLogicEngine.FINISH_SCREEN.equals(result.getFinish());
        LocalDateTime now = LocalDateTime.now();
        int duration = calibrateDuration(submitBO.getDuration(), version, now);
        boolean auditRequired = !screened && !Boolean.TRUE.equals(submitBO.getAdminCreate())
                && SurveySettingUtils.isAuditEnabled(survey);
        int switchScreenCount = SurveySettingUtils.isSwitchScreenMonitorEnabled(survey)
                ? ObjUtil.defaultIfNull(submitBO.getSwitchScreenCount(), 0) : 0;
        SurveyAnswerDO answer = new SurveyAnswerDO().setClientAnswerId(submitBO.getClientAnswerId())
                .setSurveyId(survey.getId()).setVersion(version.getVersion()).setChannelCode(getChannelCode(submitBO))
                .setStatus((screened ? SurveyAnswerStatusEnum.SCREENED : SurveyAnswerStatusEnum.VALID).getStatus())
                .setAuditStatus((auditRequired ? SurveyAnswerAuditStatusEnum.PENDING : SurveyAnswerAuditStatusEnum.NONE).getStatus())
                .setAnswers(answers).setStartTime(now.minusSeconds(duration)).setEndTime(now).setDuration(duration)
                .setSwitchScreenCount(switchScreenCount).setAnonymous(version.getAnonymous());
        fillIdentity(submitBO, answer);
        SurveyAnswerSubmitReqBO answerSubmitBO = new SurveyAnswerSubmitReqBO().setSurvey(survey).setSchema(schema).setAnswer(answer)
                .setSmsCodes(submitBO.getSmsCodes());
        if (screened) {
            return answerSubmitBO;
        }
        answerSubmitBO.setRandomNumberQuestions(filterList(schema.getQuestions(), question ->
                isRandomNumber(question) && result.getVisibleKeys().contains(question.getKey())));
        SurveyScoreResult score = SurveyScoreEngine.score(schema, result, answers);
        if (score != null) {
            answer.setTotalScore(score.getTotal()).setDimensionScores(score.getDimensions());
        }
        List<SurveySlot> slots = SurveySlotKeyUtils.build(schema, answers);
        optionQuotaService.validateBookingNotExpired(schema, answers, slots);
        return answerSubmitBO.setSlots(slots);
    }

    /**
     * 校验可见题的答案，提示首个错误
     */
    @VisibleForTesting
    static void validateAnswers(SurveySchema schema, SurveyEvaluateResult result, Map<String, Object> answers) {
        SurveyAnswerError error = CollUtil.getFirst(SurveyAnswerEngine.validate(schema, result, answers));
        if (error != null) {
            throw exception(ANSWER_INVALID, error.getMessage());
        }
    }

    /**
     * 剔除随机编号题的答案，不接受前端传入的编号；返回新的 Map，不修改入参
     */
    private static Map<String, Object> removeRandomNumbers(SurveySchema schema, Map<String, Object> answers) {
        Map<String, Object> result = new LinkedHashMap<>(answers);
        result.keySet().removeAll(convertSet(schema.getQuestions(), SurveyQuestion::getKey,
                SurveyAnswerUpdateServiceImpl::isRandomNumber));
        return result;
    }

    /**
     * 判断是否为随机编号题
     */
    private static boolean isRandomNumber(SurveyQuestion question) {
        return SurveyQuestionTypeEnum.RANDOM_NUMBER.getType().equals(question.getType());
    }

    /**
     * 自动提交时，剔除已失效的成员、部门，以及没有通过短信验证的手机号，避免整份答卷提交失败
     */
    private void removeUnverifiedAnswers(SurveySchema schema, Map<String, Object> answers, Map<String, String> smsCodes) {
        Map<Long, String> userNames = getOrganizationNameMap(schema, answers, SurveyQuestionTypeEnum.USER_SELECT);
        Map<Long, String> deptNames = getOrganizationNameMap(schema, answers, SurveyQuestionTypeEnum.DEPT_SELECT);
        for (SurveyQuestion question : schema.getQuestions()) {
            Object answer = answers.get(question.getKey());
            if (answer == null) {
                continue;
            }
            SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
            boolean organizationInvalid = type != null && type.isOrganizationSelect()
                    && !(type == SurveyQuestionTypeEnum.USER_SELECT ? userNames : deptNames).keySet()
                            .containsAll(getOrganizationIds(question, answer));
            boolean mobileInvalid = SurveyValueUtils.isVerifySms(question)
                    && !isSmsCodeValid(SurveyValueUtils.toText(SurveyAnswerNormalizer.normalize(question, answer)),
                            getSmsCode(smsCodes, question.getKey()));
            if (organizationInvalid || mobileInvalid) {
                answers.remove(question.getKey());
            }
        }
    }

    /**
     * 判断短信验证码是否有效，不核销
     */
    private boolean isSmsCodeValid(String mobile, String code) {
        if (StrUtil.isEmpty(code) || !ValidationUtils.isMobile(mobile)) {
            return false;
        }
        try {
            smsCodeApi.validateSmsCode(new SmsCodeValidateReqDTO().setMobile(mobile).setCode(code)
                    .setScene(SmsSceneEnum.ADMIN_SURVEY_MOBILE_VERIFY.getScene()));
            return true;
        } catch (ServiceException e) {
            return false;
        }
    }

    /**
     * 校验所选的成员、部门存在且已启用，并用真实名称覆盖快照，不信任前端传入的名称
     *
     * @param oldAnswers 修改前的答案，所选编号没有变化的题目沿用原快照；新提交时为空
     */
    private void fillOrganizationNames(SurveySchema schema, Map<String, Object> answers, Map<String, Object> oldAnswers) {
        Map<Long, String> userNames = getOrganizationNameMap(schema, answers, SurveyQuestionTypeEnum.USER_SELECT);
        Map<Long, String> deptNames = getOrganizationNameMap(schema, answers, SurveyQuestionTypeEnum.DEPT_SELECT);
        for (SurveyQuestion question : schema.getQuestions()) {
            SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
            Object answer = answers.get(question.getKey());
            if (answer == null || type == null || !type.isOrganizationSelect()) {
                continue;
            }
            boolean user = type == SurveyQuestionTypeEnum.USER_SELECT;
            Map<Long, String> names = user ? userNames : deptNames;
            List<Long> ids = getOrganizationIds(question, answer);
            Object oldAnswer = oldAnswers.get(question.getKey());
            if (ids.equals(getOrganizationIds(question, oldAnswer))) {
                answers.put(question.getKey(), oldAnswer);
                continue;
            }
            if (!names.keySet().containsAll(ids)) {
                throw exception(ANSWER_ORGANIZATION_INVALID,
                        SurveySlotUtils.getQuestionNumber(schema, answers, question.getKey()), user ? "成员" : "部门");
            }
            answers.put(question.getKey(), MapUtil.<String, Object>builder(new LinkedHashMap<>())
                    .put("ids", ids).put("names", convertList(ids, names::get)).build());
        }
    }

    /**
     * 获得答案中已启用的成员或部门的名称，不受当前用户的数据权限限制
     *
     * @param type 题型，成员选择或部门选择
     * @return 名称 Map，Key 为用户编号或部门编号；不存在、已停用的不返回
     */
    private Map<Long, String> getOrganizationNameMap(SurveySchema schema, Map<String, Object> answers,
                                                     SurveyQuestionTypeEnum type) {
        // 1. 汇总全部同类题目所选的编号
        Set<Long> ids = new HashSet<>();
        schema.getQuestions().stream().filter(question -> type.getType().equals(question.getType()))
                .forEach(question -> ids.addAll(getOrganizationIds(question, answers.get(question.getKey()))));
        if (ids.isEmpty()) {
            return Collections.emptyMap();
        }
        // 2. 查询名称
        if (type == SurveyQuestionTypeEnum.USER_SELECT) {
            return convertMap(filterList(adminUserApi.getUserMap(ids).values(),
                            user -> CommonStatusEnum.isEnable(user.getStatus())),
                    AdminUserRespDTO::getId, user -> StrUtil.nullToEmpty(user.getNickname()));
        }
        Map<Long, DeptRespDTO> deptMap = DataPermissionUtils.executeIgnore(() -> deptApi.getDeptMap(ids));
        return convertMap(filterList(deptMap.values(), dept -> CommonStatusEnum.isEnable(dept.getStatus())),
                DeptRespDTO::getId, dept -> StrUtil.nullToEmpty(dept.getName()));
    }

    /**
     * 获得成员、部门选择题所选的编号，按题目设置去重；未作答时返回空列表
     */
    private static List<Long> getOrganizationIds(SurveyQuestion question, Object answer) {
        Object value = SurveyAnswerNormalizer.normalize(question, answer);
        return convertList(SurveyValueUtils.asList(SurveyValueUtils.asMap(value).get("ids")), SurveyValueUtils::toId);
    }

    /**
     * 校准作答用时：前端时钟不可信，不能为负，也不能早于版本发布
     */
    private static int calibrateDuration(Integer duration, SurveyVersionDO version, LocalDateTime now) {
        long maxDuration = version.getCreateTime() != null
                ? Math.max(0, Duration.between(version.getCreateTime(), now).getSeconds()) : Integer.MAX_VALUE;
        return (int) Math.min(Math.max(0, ObjUtil.defaultIfNull(duration, 0)), maxDuration);
    }

    /**
     * 获得渠道码；未配置的渠道码归为默认，避免任意取值影响渠道统计
     */
    private static String getChannelCode(SurveySubmitReqBO submitBO) {
        String channelCode = submitBO.getChannelCode();
        boolean exists = SurveySettingUtils.CHANNEL_MAIL.equals(channelCode)
                || anyMatch(CollUtil.emptyIfNull(submitBO.getSurvey().getChannels()),
                        channel -> channel.getCode().equals(channelCode));
        return submitBO.getUserId() == null && exists ? channelCode : SurveySettingUtils.CHANNEL_DEFAULT;
    }

    /**
     * 填充身份与环境信息；匿名答卷同样保存，对外展示时由 {@link SurveyPrivacyUtils} 统一隐藏
     */
    private void fillIdentity(SurveySubmitReqBO submitBO, SurveyAnswerDO answer) {
        answer.setUserIp(submitBO.getUserIp())
                .setUserAgent(StrUtil.sub(submitBO.getUserAgent(), 0, SurveyAnswerDO.USER_AGENT_MAX_LENGTH))
                .setExtValue(StrUtil.emptyToNull(StrUtil.sub(submitBO.getExt(), 0, SurveyAnswerDO.EXT_VALUE_MAX_LENGTH)));
        if (submitBO.getUserId() == null) {
            return;
        }
        AdminUserRespDTO user = adminUserApi.getUser(submitBO.getUserId());
        answer.setUserId(submitBO.getUserId()).setDeptId(user != null ? user.getDeptId() : null);
    }

    /**
     * 占用设备、IP、微信号次数后落库；没有写入新答卷时，退回已占用的全部次数
     */
    private void submitAnswerWithLimit(SurveySubmitReqBO submitBO, SurveyDO.Collect collect,
                                       SurveyAnswerSubmitReqBO answerSubmitBO) {
        // 1. 内部员工按账号限次，同一出口 IP、同一设备会有多名员工，因此不限 IP、设备与微信号
        if (submitBO.getUserId() != null) {
            getSelf().submitAnswer(answerSubmitBO);
            return;
        }
        // 2. 依次占用设备、IP、微信号次数，再落库；任一步失败时，退回已占用的次数
        List<String> limitKeys = new ArrayList<>();
        boolean success = false;
        try {
            if (SurveySettingUtils.isDeviceLimitEnabled(collect)) {
                limitKeys.add(acquireDeviceLimit(submitBO, collect));
            }
            if (SurveySettingUtils.isIpLimitEnabled(collect)) {
                limitKeys.add(acquireIpLimit(submitBO, collect));
            }
            if (SurveySettingUtils.isWechatLimitEnabled(submitBO.getSurvey())) {
                limitKeys.add(acquireWechatLimit(submitBO, collect));
            }
            getSelf().submitAnswer(answerSubmitBO);
            success = true;
        } finally {
            if (!success) {
                limitKeys.forEach(this::releaseLimit);
            }
        }
    }

    /**
     * 占用 1 次设备次数，已达上限或无法识别设备时抛出异常
     *
     * @return 计数键
     */
    private String acquireDeviceLimit(SurveySubmitReqBO submitBO, SurveyDO.Collect collect) {
        if (StrUtil.isEmpty(submitBO.getDeviceId())) {
            throw exception(SHARE_DEVICE_LIMIT_EXCEEDED);
        }
        LocalDateTime now = LocalDateTime.now();
        Integer period = collect.getDeviceLimitPeriod();
        String key = SurveyIpLimitRedisDAO.formatDeviceKey(submitBO.getSurvey().getId(), period,
                SurveySettingUtils.getLimitBeginTime(period, now), submitBO.getDeviceId());
        Duration timeout = ObjUtil.defaultIfNull(SurveySettingUtils.getLimitTimeout(period, now), DEVICE_LIMIT_TOTAL_TIMEOUT);
        // 答卷没有保存设备标识，计数键不存在时从 0 开始
        if (!ipLimitRedisDAO.tryAcquire(key, collect.getDeviceLimitCount(), timeout, () -> 0L)) {
            throw exception(SHARE_DEVICE_LIMIT_EXCEEDED);
        }
        return key;
    }

    /**
     * 占用 1 次 IP 次数，已达上限时抛出异常
     *
     * @return 计数键
     */
    private String acquireIpLimit(SurveySubmitReqBO submitBO, SurveyDO.Collect collect) {
        LocalDateTime now = LocalDateTime.now();
        Integer period = collect.getIpLimitPeriod();
        LocalDateTime beginTime = SurveySettingUtils.getLimitBeginTime(period, now);
        Duration timeout = ObjUtil.defaultIfNull(SurveySettingUtils.getLimitTimeout(period, now), IP_LIMIT_TOTAL_TIMEOUT);
        // 计数键丢失时按已落库的答卷恢复
        Long surveyId = submitBO.getSurvey().getId();
        String key = SurveyIpLimitRedisDAO.formatKey(surveyId, period, beginTime, submitBO.getUserIp());
        if (!ipLimitRedisDAO.tryAcquire(key, collect.getIpLimitCount(), timeout,
                () -> answerMapper.selectCountBySurveyIdAndUserIp(surveyId, submitBO.getUserIp(), beginTime))) {
            throw exception(SHARE_IP_LIMIT_EXCEEDED);
        }
        return key;
    }

    /**
     * 占用 1 次微信号次数，已达上限或没有完成微信授权时抛出异常
     *
     * @return 计数键
     */
    private String acquireWechatLimit(SurveySubmitReqBO submitBO, SurveyDO.Collect collect) {
        if (StrUtil.isEmpty(submitBO.getWechatOpenid())) {
            throw exception(SURVEY_WECHAT_AUTH_REQUIRED);
        }
        LocalDateTime now = LocalDateTime.now();
        Integer period = collect.getWechatLimitPeriod();
        String key = SurveyIpLimitRedisDAO.formatWechatKey(submitBO.getSurvey().getId(), period,
                SurveySettingUtils.getLimitBeginTime(period, now), submitBO.getWechatOpenid());
        Duration timeout = ObjUtil.defaultIfNull(SurveySettingUtils.getLimitTimeout(period, now), WECHAT_LIMIT_TOTAL_TIMEOUT);
        // 匿名答卷没有保存微信身份，无法从数据库恢复，计数键不存在时从 0 开始
        if (!ipLimitRedisDAO.tryAcquire(key, collect.getWechatLimitCount(), timeout, () -> 0L)) {
            throw exception(SURVEY_WECHAT_LIMIT_EXCEEDED);
        }
        return key;
    }

    /**
     * 退回占用的次数；失败只记录日志，避免影响其它次数的退回，或掩盖提交失败的原因
     */
    private void releaseLimit(String key) {
        try {
            ipLimitRedisDAO.release(key);
        } catch (Exception e) {
            log.error("[releaseLimit][计数键({}) 退回提交次数失败]", key, e);
        }
    }

    /**
     * 清除填写人的云端草稿；答卷已经提交成功，清除失败只记录日志，草稿到期后自动删除
     */
    private void clearAnswerDraft(SurveySubmitReqBO submitBO) {
        Long surveyId = submitBO.getSurvey().getId();
        try {
            deleteAnswerDraft(surveyId, submitBO.getRespondent(), submitBO.getUserId(), submitBO.getWechatOpenid());
        } catch (Exception e) {
            log.error("[clearAnswerDraft][问卷({}) 清除云端草稿失败]", surveyId, e);
        }
    }

    /**
     * 清除首次打开时间，下次填写时重新计时；答卷已经提交成功，清除失败只记录日志，到期后自动删除
     */
    private void clearAnswerOpenTime(SurveySubmitReqBO submitBO) {
        Long surveyId = submitBO.getSurvey().getId();
        String identity = buildOpenIdentity(submitBO);
        if (identity == null) {
            return;
        }
        try {
            answerOpenTimeRedisDAO.delete(surveyId, identity);
        } catch (Exception e) {
            log.error("[clearAnswerOpenTime][问卷({}) 清除首次打开时间失败]", surveyId, e);
        }
    }

    /**
     * 清除抽题结果，下次填写时重新抽题；答卷已经提交成功，清除失败只记录日志，到期后自动删除
     */
    private void clearDrawPool(SurveySubmitReqBO submitBO) {
        Long surveyId = submitBO.getSurvey().getId();
        String identity = buildOpenIdentity(submitBO);
        if (identity == null) {
            return;
        }
        try {
            drawPoolRedisDAO.delete(surveyId, identity);
        } catch (Exception e) {
            log.error("[clearDrawPool][问卷({}) 清除抽题结果失败]", surveyId, e);
        }
    }

    /**
     * 提醒负责人有新答卷；答卷已经提交成功，提醒失败只记录日志
     */
    private void sendOwnerMail(SurveyDO survey, SurveyDO.Collect collect) {
        if (!Boolean.TRUE.equals(collect.getOwnerMailEnabled())) {
            return;
        }
        try {
            getSelf().sendOwnerMailAsync(survey.getId());
        } catch (Exception e) {
            log.error("[sendOwnerMail][问卷({}) 提醒负责人失败]", survey.getId(), e);
        }
    }

    /**
     * 异步向负责人与额外通知邮箱发送新答卷邮件
     */
    @Async
    public void sendOwnerMailAsync(Long surveyId) {
        // 1. 问卷可能已被删除，或移入回收站
        SurveyDO survey = surveyService.getActiveSurvey(surveyId);
        if (survey == null) {
            return;
        }

        // 2.1 通知负责人，由邮件服务按用户编号查询邮箱
        sendNewAnswerMail(survey, new MailSendSingleToUserReqDTO().setUserId(survey.getOwnerId()));
        // 2.2 逐封通知额外邮箱，收件人之间互不可见
        List<String> notifyEmails = SurveySettingUtils.getCollect(survey).getNotifyEmails();
        if (CollUtil.isEmpty(notifyEmails)) {
            return;
        }
        AdminUserRespDTO owner = adminUserApi.getUser(survey.getOwnerId());
        for (String email : notifyEmails) {
            // 负责人已在 2.1 通知，不重复发送
            if (owner != null && StrUtil.equalsIgnoreCase(email, owner.getEmail())) {
                continue;
            }
            sendNewAnswerMail(survey, new MailSendSingleToUserReqDTO().setToMails(Collections.singletonList(email)));
        }
    }

    /**
     * 发送 1 封新答卷邮件；失败只记录日志，不影响其它收件人
     *
     * @param survey 问卷
     * @param reqDTO 发送请求，已设置收件人
     */
    private void sendNewAnswerMail(SurveyDO survey, MailSendSingleToUserReqDTO reqDTO) {
        try {
            mailSendApi.sendSingleMailToAdmin(reqDTO
                    .setTemplateCode(MessageTemplateConstants.MAIL_OWNER_NEW_RESPONSE)
                    .setTemplateParams(MapUtil.<String, Object>builder()
                            .put("title", SurveyContentUtils.truncateMessageTitle(survey.getTitle()))
                            .put("total", survey.getAnswerCount())
                            .put("url", SurveyUrlUtils.buildDataUrl(webProperties.getAdminUi().getUrl(), survey.getId()))
                            .build()));
        } catch (Exception e) {
            log.error("[sendNewAnswerMail][问卷({}) 收件用户({}) 收件邮箱({}) 发送新答卷邮件失败]",
                    survey.getId(), reqDTO.getUserId(), reqDTO.getToMails(), e);
        }
    }

    /**
     * 构建提交结果；没有自定义提示时不返回，由前端按填写语言展示默认文案
     */
    private SurveySubmitRespVO buildResult(SurveyDO survey, SurveyDO.Collect collect, SurveyAnswerSubmitReqBO answerSubmitBO) {
        // 1. 甄别淘汰
        SurveySubmitRespVO respVO = new SurveySubmitRespVO().setResultType(SurveyResultTypeEnum.THANKS.getType());
        if (SurveyAnswerStatusEnum.SCREENED.getStatus().equals(answerSubmitBO.getAnswer().getStatus())) {
            return respVO.setOutcome(SurveySubmitOutcomeEnum.SCREENED_OUT.getOutcome());
        }
        SurveyAnswerDO answer = answerSubmitBO.getAnswer();
        respVO.setOutcome(SurveySubmitOutcomeEnum.SUBMITTED.getOutcome())
                .setMessage(StrUtil.blankToDefault(collect.getResultMessage(), null))
                .setResultImageUrl(collect.getResultImageUrl())
                .setCheckInCode(SurveyAnswerAuditStatusEnum.isCheckInAllowed(answer.getAuditStatus())
                        ? answer.getCheckInCode() : null);
        // 2. 补充随机编号，以及结果页类型对应的内容；此时答卷已经落库，出错时退回感谢语，不能让用户误以为提交失败
        try {
            respVO.setGeneratedCodes(buildGeneratedCodes(answerSubmitBO));
            fillResult(survey, collect, answerSubmitBO, respVO);
        } catch (Exception e) {
            log.error("[buildResult][问卷({}) 组装结果页失败，展示感谢语]", survey.getId(), e);
        }
        return respVO;
    }

    /**
     * 构建在结果页展示的随机编号；没有时返回 null
     */
    private static List<SurveySubmitRespVO.GeneratedCode> buildGeneratedCodes(SurveyAnswerSubmitReqBO answerSubmitBO) {
        Map<String, Object> answers = answerSubmitBO.getAnswer().getAnswers();
        List<SurveySubmitRespVO.GeneratedCode> codes = convertList(answerSubmitBO.getRandomNumberQuestions(), question ->
                new SurveySubmitRespVO.GeneratedCode().setQuestionKey(question.getKey())
                        .setTitle(SurveyTextUtils.toPlainText(SurveyPipingEngine.render(question.getTitle(),
                                answerSubmitBO.getSchema(), answers, null, true)))
                        .setCode(SurveyValueUtils.toText(answers.get(question.getKey()))),
                SurveyRandomNumberUtils::isShowOnResult);
        return CollUtil.isNotEmpty(codes) ? codes : null;
    }

    /**
     * 填充提交后的展示内容：跳转地址、投票结果或测评结果
     */
    private void fillResult(SurveyDO survey, SurveyDO.Collect collect, SurveyAnswerSubmitReqBO answerSubmitBO,
                            SurveySubmitRespVO respVO) {
        Integer resultType = collect.getResultType();
        if (SurveyResultTypeEnum.REDIRECT.getType().equals(resultType)) {
            Long answerId = answerSubmitBO.getAnswer().getId();
            boolean withAnswerId = SurveySettingUtils.isRedirectWithAnswerId(survey) && answerId != null;
            respVO.setRedirectUrl(withAnswerId ? SurveyUrlUtils.appendAnswerId(collect.getRedirectUrl(), answerId)
                    : collect.getRedirectUrl()).setResultType(resultType);
        } else if (SurveyResultTypeEnum.VOTE.getType().equals(resultType)) {
            // 匿名问卷不公开投票结果：答卷较少时，前后两次结果相减就能得到某个人的选择
            List<String> questionKeys = Boolean.TRUE.equals(survey.getAnonymous()) ? Collections.emptyList()
                    : convertList(answerSubmitBO.getSchema().getQuestions(), SurveyQuestion::getKey,
                            question -> SurveyQuestionTypeEnum.isVotable(question.getType()));
            if (CollUtil.isNotEmpty(questionKeys)) {
                respVO.setVotes(statisticsService.getVoteStatList(survey.getId(), questionKeys)).setResultType(resultType);
            }
        } else if (SurveyResultTypeEnum.EVALUATION.getType().equals(resultType)
                && answerSubmitBO.getAnswer().getTotalScore() != null) {
            SurveySchema schema = answerSubmitBO.getSchema();
            Map<String, Object> answers = answerSubmitBO.getAnswer().getAnswers();
            respVO.setEvaluation(SurveyScoreEngine.score(schema, SurveyLogicEngine.evaluate(schema, answers), answers))
                    .setResultType(resultType);
        }
    }

    // ========== 云端暂存 ==========

    @Override
    public void saveAnswerDraft(SurveySubmitReqBO submitBO) {
        // 1.1 校验问卷已开启暂存，且能识别填写人
        SurveyDO survey = submitBO.getSurvey();
        String identity = buildDraftIdentity(submitBO);
        if (identity == null || !SurveySettingUtils.isTempSaveEnabled(survey)) {
            throw exception(SHARE_DRAFT_DISABLED);
        }
        // 1.2 校验收集状态、限次与版本；不能再提交时，暂存没有意义
        answerQueryService.validateShareOpen(survey);
        SurveyRespondentUtils.validateRespondentLimit(survey, submitBO.getRespondent());
        SurveyVersionDO version = validateVersion(survey, submitBO.getVersion());

        // 2. 保存草稿；用时不能超过服务端确认的已用时，再次打开时会从该用时继续计算
        Integer duration = submitBO.getDuration();
        Integer elapsedDuration = getElapsedDuration(submitBO);
        if (duration != null && elapsedDuration != null) {
            duration = Math.min(duration, elapsedDuration);
        }
        SurveyAnswerDraftRedisDAO.DraftData draft = new SurveyAnswerDraftRedisDAO.DraftData()
                .setVersion(version.getVersion()).setAnswers(submitBO.getAnswers())
                .setDrawnQuestionKeys(submitBO.getDrawnQuestionKeys()).setDuration(duration).setSwitchScreenCount(submitBO.getSwitchScreenCount()).setSavedAt(LocalDateTime.now());
        answerDraftRedisDAO.save(survey.getId(), identity, draft);
    }

    @Override
    public void deleteAnswerDraft(Long surveyId, SurveyRespondentDO respondent, Long userId, String wechatOpenid) {
        String identity = SurveyAnswerDraftRedisDAO.buildIdentity(userId, respondent, wechatOpenid);
        if (identity != null) {
            answerDraftRedisDAO.delete(surveyId, identity);
        }
    }

    /**
     * 获得自身的代理对象，解决事务与 @Async 在类内调用时不生效的问题
     *
     * @return 自己
     */
    private SurveyAnswerUpdateServiceImpl getSelf() {
        return SpringUtil.getBean(getClass());
    }

}
