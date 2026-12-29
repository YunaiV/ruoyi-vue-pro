package cn.iocoder.yudao.module.survey.service.share;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.biz.system.tenant.TenantCommonApi;
import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.fill.SurveyFormQuotaRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.fill.SurveyFormRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.fill.SurveySubmitRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.fill.SurveyUploadRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareGateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryAnswerDetailRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryAnswerReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryAnswerRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryUpdateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareSubmitReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareUploadReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyRespondentDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyVersionDO;
import cn.iocoder.yudao.module.survey.dal.redis.share.SurveyShareFailRedisDAO;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyCollectStateEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentSourceEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyAnswerEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyEvaluateResult;
import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyLogicEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.score.SurveyScoreEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.score.SurveyScoreResult;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlotKeyUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyTextUtils;
import cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerQueryService;
import cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerUpdateService;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyAnswerQueryBO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyCollectStateRespBO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveySubmitReqBO;
import cn.iocoder.yudao.module.survey.service.survey.SurveyOptionQuotaService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyRespondentService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyVersionService;
import cn.iocoder.yudao.module.survey.util.SurveyContentUtils;
import cn.iocoder.yudao.module.survey.util.SurveyPrivacyUtils;
import cn.iocoder.yudao.module.survey.util.SurveyPublicQueryUtils;
import cn.iocoder.yudao.module.survey.util.SurveyRespondentUtils;
import cn.iocoder.yudao.module.survey.util.SurveySettingUtils;
import com.anji.captcha.model.vo.CaptchaVO;
import com.anji.captcha.service.CaptchaService;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.*;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;

// TODO @AI：哪些是我们自己加的限制规则，可以做进一步简化的；
// TODO @AI：不全必要的方法内注释；
/**
 * 问卷分享 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class SurveyShareServiceImpl implements SurveyShareService {

    /**
     * 门禁校验失败的上限
     */
    private static final int GATE_MAX_FAIL_COUNT = 10;
    /**
     * 门禁校验失败次数的统计时长；达到上限后，到期前不能再校验
     */
    private static final Duration GATE_LOCK_DURATION = Duration.ofMinutes(15);

    /**
     * 公开查询单次最多返回的答卷数
     */
    private static final int QUERY_ANSWER_MAX_COUNT = 20;
    /**
     * 单 IP 对单个查询页的失败上限；查询密码与查询条件共用
     */
    private static final int QUERY_IP_MAX_FAIL_COUNT = 5;
    /**
     * 单 IP 对单个查询页失败次数的统计时长；达到上限后，到期前不能再查询
     */
    private static final Duration QUERY_IP_LOCK_DURATION = Duration.ofMinutes(15);
    /**
     * 单个查询页的失败上限，应对更换 IP 的枚举
     */
    private static final int QUERY_PAGE_MAX_FAIL_COUNT = 200;
    /**
     * 单个查询页失败次数的统计时长；达到上限后，到期前不能再查询
     */
    private static final Duration QUERY_PAGE_LOCK_DURATION = Duration.ofHours(1);

    /**
     * 平台验证码总开关，与后台登录共用
     */
    // TODO @AI：不要全局的验证码开关，使用自己的局部开关。
    // TODO @AI：大家有验证码么？还是我们独有的？
    @Value("${yudao.captcha.enable:true}")
    private Boolean captchaEnable;

    @Resource
    private SurveyShareFailRedisDAO shareFailRedisDAO;

    @Resource
    private SurveyService surveyService;
    @Resource
    private SurveyVersionService versionService;
    @Resource
    private SurveyRespondentService respondentService;
    @Resource
    private SurveyAnswerQueryService answerQueryService;
    @Resource
    private SurveyAnswerUpdateService answerUpdateService;
    @Resource
    private SurveyOptionQuotaService optionQuotaService;

    @Resource
    private TenantCommonApi tenantCommonApi;

    /**
     * 未引入验证码组件的环境没有该 Bean
     */
    @Resource
    private ObjectProvider<CaptchaService> captchaServiceProvider;

    // ========== 公开填报 ==========

    @Override
    public SurveyShareRespVO getSurvey(String code) {
        return executeByCode(code, survey -> {
            SurveyVersionDO version = versionService.getVersion(survey.getId(), survey.getVersion());
            SurveyShareRespVO respVO = new SurveyShareRespVO().setCode(survey.getCode())
                    .setTitle(version.getTitle()).setDescription(version.getDescription())
                    .setAnonymous(version.getAnonymous()).setAccessMode(survey.getAccessMode())
                    .setStyle(versionService.getSchema(survey.getId(), survey.getVersion()).getStyle());
            // 情况一：内部问卷需要登录后填写，由前端跳转，浏览数在内部填报页累计
            if (SurveyAccessModeEnum.PRIVATE.getMode().equals(survey.getAccessMode())) {
                return respVO.setSurveyId(survey.getId()).setCaptcha(false)
                        .setState(SurveyCollectStateEnum.NEED_LOGIN.getState());
            }
            // 情况二：公开问卷
            surveyService.increaseViewCount(survey.getId());
            SurveyCollectStateRespBO state = answerQueryService.getCollectState(survey);
            return respVO.setState(state.getState().getState()).setMessage(state.getMessage())
                    .setCaptcha(Boolean.TRUE.equals(SurveySettingUtils.getCollect(survey).getCaptchaEnabled())
                            && isCaptchaEnabled());
        });
    }

    @Override
    public SurveyFormRespVO getForm(SurveyShareGateReqVO reqVO, String ip) {
        return executeByCode(reqVO.getCode(), survey -> {
            SurveyRespondentDO respondent = validateGate(survey, reqVO, ip, PUBLIC_PASSWORD_ERROR);
            answerQueryService.validateOpen(survey);
            SurveyRespondentUtils.validateRespondentLimit(survey, respondent);
            return answerQueryService.getForm(survey);
        });
    }

    @Override
    public SurveyFormQuotaRespVO getQuota(SurveyShareGateReqVO reqVO, String ip) {
        return executeByCode(reqVO.getCode(), survey -> {
            validateGate(survey, reqVO, ip, PUBLIC_PASSWORD_CHANGED);
            return answerQueryService.getFormQuota(survey);
        });
    }

    @Override
    public SurveyUploadRespVO uploadFile(SurveyShareUploadReqVO reqVO, String ip) {
        return executeByCode(reqVO.getCode(), survey -> {
            SurveyRespondentDO respondent = validateGate(survey, reqVO, ip, PUBLIC_PASSWORD_CHANGED);
            answerQueryService.validateOpen(survey);
            SurveyRespondentUtils.validateRespondentLimit(survey, respondent);
            return answerUpdateService.uploadFile(survey, reqVO.getVersion(), reqVO.getQuestionKey(), reqVO.getFile());
        });
    }

    @Override
    public SurveySubmitRespVO submit(SurveyShareSubmitReqVO reqVO, String ip, String userAgent) {
        return executeByCode(reqVO.getCode(), survey -> {
            SurveyRespondentDO respondent = validateGate(survey, reqVO, ip, PUBLIC_PASSWORD_CHANGED);
            SurveySubmitReqBO submitBO = new SurveySubmitReqBO().setSurvey(survey).setRespondent(respondent)
                    .setClientAnswerId(reqVO.getClientAnswerId()).setVersion(reqVO.getVersion()).setAnswers(reqVO.getAnswers())
                    .setChannelCode(reqVO.getChannelCode()).setExt(reqVO.getExt()).setDuration(reqVO.getDuration())
                    .setUserIp(ip).setUserAgent(userAgent);
            // 凭证只能核销一次，由答卷提交在幂等、状态与限次校验之后执行
            if (Boolean.TRUE.equals(SurveySettingUtils.getCollect(survey).getCaptchaEnabled())) {
                submitBO.setCaptchaValidator(() -> validateCaptcha(reqVO.getCaptchaVerification()));
            }
            return answerUpdateService.submit(submitBO);
        });
    }

    /**
     * 校验门禁
     *
     * @param passwordErrorCode 密码不正确时的错误码；已进入填写后再出错，说明密码被修改
     * @return 白名单对象，其它门禁返回空
     */
    @VisibleForTesting
    SurveyRespondentDO validateGate(SurveyDO survey, SurveyShareGateReqVO reqVO, String ip,
                                    ErrorCode passwordErrorCode) {
        // 情况一：内部问卷，只能登录后填写
        if (SurveyAccessModeEnum.PRIVATE.getMode().equals(survey.getAccessMode())) {
            throw exception(PUBLIC_CODE_INVALID);
        }
        // 情况二：无门禁
        boolean password = SurveyAccessModeEnum.PASSWORD.getMode().equals(survey.getAccessMode());
        boolean whitelist = SurveyAccessModeEnum.WHITELIST.getMode().equals(survey.getAccessMode());
        if (!password && !whitelist) {
            return null;
        }

        // 情况三：密码、白名单；先登记 1 次尝试，通过后再撤销
        String object = survey.getId() + ":" + ip;
        if (!shareFailRedisDAO.tryAttempt("gate", object, GATE_MAX_FAIL_COUNT, GATE_LOCK_DURATION)) {
            throw exception(PUBLIC_RATE_LIMITED);
        }
        SurveyRespondentDO respondent = null;
        if (password) {
            if (!SurveyPrivacyUtils.equalsConstantTime(SurveySettingUtils.getCollect(survey).getPassword(),
                    reqVO.getPassword())) {
                throw exception(passwordErrorCode);
            }
        } else {
            respondent = respondentService.getRespondentByExtKey(survey.getId(),
                    StrUtil.trim(StrUtil.blankToDefault(reqVO.getK(), reqVO.getExtKey())));
            // 自动登记的是已移出名单的对象，不能再填写
            if (respondent == null || !SurveyRespondentSourceEnum.ASSIGNED.getSource().equals(respondent.getSource())) {
                throw exception(PUBLIC_IDENTITY_INVALID);
            }
        }
        shareFailRedisDAO.releaseAttempt("gate", object);
        return respondent;
    }

    /**
     * 判断系统是否开启验证码
     */
    private boolean isCaptchaEnabled() {
        return Boolean.TRUE.equals(captchaEnable);
    }

    /**
     * 核销滑块验证凭证，不通过时抛出异常；每个凭证只能使用一次
     *
     * @param captchaVerification 滑块验证凭证
     */
    @VisibleForTesting
    void validateCaptcha(String captchaVerification) {
        if (!isCaptchaEnabled()) {
            return;
        }
        CaptchaService captchaService = captchaServiceProvider.getIfAvailable();
        if (captchaService == null) {
            log.error("[validateCaptcha][已开启滑块验证，但未找到 CaptchaService，拒绝请求]");
            throw exception(PUBLIC_CAPTCHA_ERROR);
        }
        if (StrUtil.isBlank(captchaVerification)) {
            throw exception(PUBLIC_CAPTCHA_ERROR);
        }
        CaptchaVO captchaVO = new CaptchaVO();
        captchaVO.setCaptchaVerification(captchaVerification);
        if (!captchaService.verification(captchaVO).isSuccess()) {
            throw exception(PUBLIC_CAPTCHA_ERROR);
        }
    }

    /**
     * 在问卷所属租户内执行；不存在、未发布、已删除、租户停用均提示链接无效，避免泄露问卷是否存在
     *
     * @param code 问卷短码
     * @param function 执行逻辑，入参为问卷
     * @return 执行结果
     */
    private <T> T executeByCode(String code, Function<SurveyDO, T> function) {
        // 1. 忽略租户，按短码定位问卷
        SurveyDO survey = StrUtil.isBlank(code) ? null
                : TenantUtils.executeIgnore(() -> surveyService.getSurveyByCode(code));
        // 数据库排序规则可能不区分大小写，短码需要严格一致
        if (survey == null || !code.equals(survey.getCode()) || !SurveyContentUtils.isPublished(survey)) {
            throw exception(PUBLIC_CODE_INVALID);
        }
        // 2. 校验租户
        try {
            tenantCommonApi.validateTenant(survey.getTenantId());
        } catch (ServiceException e) {
            throw exception(PUBLIC_CODE_INVALID);
        }
        // 3. 切换租户执行
        return TenantUtils.execute(survey.getTenantId(), () -> function.apply(survey));
    }

    // ========== 公开查询 ==========

    @Override
    public SurveyShareQueryRespVO getQuery(String queryCode) {
        return executeByQueryCode(queryCode, (survey, publicQuery) -> {
            SurveySchema schema = versionService.getSchema(survey.getId(), survey.getVersion());
            return new SurveyShareQueryRespVO().setName(publicQuery.getName())
                    .setSurveyTitle(versionService.getPublishedTitle(survey))
                    .setHasPassword(StrUtil.isNotEmpty(publicQuery.getPassword()))
                    .setAllowUpdate(Boolean.TRUE.equals(publicQuery.getAllowUpdate())).setStyle(schema.getStyle())
                    .setConditions(convertList(SurveyPublicQueryUtils.getConditionQuestions(schema, publicQuery), question ->
                            new SurveyShareQueryRespVO.Condition().setQuestionKey(question.getKey())
                                    .setTitle(SurveyTextUtils.toPlainText(question.getTitle()))
                                    .setType(question.getType()).setOptions(question.getOptions())));
        });
    }

    @Override
    public List<SurveyShareQueryAnswerRespVO> getQueryAnswerList(SurveyShareQueryReqVO reqVO, String ip) {
        return executeByQueryCode(reqVO.getQueryCode(), (survey, publicQuery) -> {
            // 1. 校验条件已填全；未填全不计入失败次数
            SurveySchema schema = versionService.getSchema(survey.getId(), survey.getVersion());
            List<SurveyQuestion> questions = SurveyPublicQueryUtils.getConditionQuestions(schema, publicQuery);
            Map<String, Object> conditionAnswers = SurveyPublicQueryUtils.getConditionAnswers(questions,
                    reqVO.getConditions());

            // 2. 查询并校验密码；密码不正确时也执行查询，返回与没有匹配的答卷完全相同，避免试探密码
            beginAttempt(publicQuery, ip);
            List<SurveyAnswerDO> answers = getMatchedAnswerList(survey.getId(), questions, conditionAnswers);
            if (!isPasswordMatched(publicQuery, reqVO.getPassword()) || answers.isEmpty()) {
                return Collections.emptyList();
            }
            releaseAttempt(publicQuery, ip);

            // 3. 每份答卷按所属版本返回可见题目，同一版本只裁剪一次
            Map<Integer, SurveySchema> schemaMap = new HashMap<>();
            return convertList(answers, answer -> {
                SurveySchema visibleSchema = schemaMap.computeIfAbsent(answer.getVersion(), version -> {
                    SurveySchema answerSchema = versionService.getSchema(survey.getId(), version);
                    return SurveyPublicQueryUtils.buildVisibleSchema(answerSchema,
                            SurveyPublicQueryUtils.getFields(publicQuery, answerSchema).keySet());
                });
                return new SurveyShareQueryAnswerRespVO().setAnswerId(answer.getId())
                        .setAnswers(SurveyPublicQueryUtils.filterAnswers(answer.getAnswers(),
                                convertSet(visibleSchema.getQuestions(), SurveyQuestion::getKey)))
                        .setEndTime(answer.getEndTime()).setSchema(visibleSchema);
            });
        });
    }

    /**
     * 查询同时满足全部条件的答卷；分批读取后在内存中精确比较，取到满额为止
     */
    private List<SurveyAnswerDO> getMatchedAnswerList(Long surveyId, List<SurveyQuestion> questions,
                                                      Map<String, Object> conditionAnswers) {
        SurveyAnswerQueryBO query = new SurveyAnswerQueryBO().setSurveyId(surveyId).setAnonymous(false)
                .setStatus(SurveyAnswerStatusEnum.VALID.getStatus());
        return answerQueryService.getMatchedAnswerList(query, (answer, schema) ->
                SurveyPublicQueryUtils.isAnswersMatched(answer, schema, questions, conditionAnswers),
                QUERY_ANSWER_MAX_COUNT);
    }

    @Override
    public SurveyShareQueryAnswerDetailRespVO getQueryAnswer(SurveyShareQueryAnswerReqVO reqVO, String ip) {
        return executeByQueryCode(reqVO.getQueryCode(), (survey, publicQuery) -> {
            // 1. 校验允许修改，且密码、条件与答卷匹配
            Predicate<SurveyAnswerDO> matcher = buildUpdatableMatcher(survey, publicQuery, reqVO.getConditions());
            SurveyAnswerDO answer = validateAnswerMatched(publicQuery, reqVO, matcher, ip);

            // 2. 按答卷所属版本返回可见题目、字段权限，以及可修改题目的名额余量
            SurveySchema schema = versionService.getSchema(survey.getId(), answer.getVersion());
            Map<String, Integer> fields = SurveyPublicQueryUtils.getFields(publicQuery, schema);
            Set<String> writableKeys = SurveyPublicQueryUtils.getWritableKeys(fields);
            SurveyShareQueryAnswerDetailRespVO respVO = new SurveyShareQueryAnswerDetailRespVO().setFields(fields)
                    .setQuotas(writableKeys.isEmpty() ? Collections.emptyList()
                            : filterList(optionQuotaService.getPublicQuotaList(survey.getId(), schema),
                                    quota -> writableKeys.contains(quota.getQuestionKey())));
            respVO.setAnswerId(answer.getId()).setEndTime(answer.getEndTime())
                    .setAnswers(SurveyPublicQueryUtils.filterAnswers(answer.getAnswers(), fields.keySet()))
                    .setSchema(SurveyPublicQueryUtils.buildVisibleSchema(schema, fields.keySet()));
            return respVO;
        });
    }

    @Override
    public void updateQueryAnswer(SurveyShareQueryUpdateReqVO reqVO, String ip) {
        executeByQueryCode(reqVO.getQueryCode(), (survey, publicQuery) -> {
            // 1. 校验允许修改，且密码、条件与答卷匹配
            Predicate<SurveyAnswerDO> matcher = buildUpdatableMatcher(survey, publicQuery, reqVO.getConditions());
            SurveyAnswerDO answer = validateAnswerMatched(publicQuery, reqVO, matcher, ip);

            // 2. 更新；期间答卷可能已被修改或作废，需要重新校验
            answerUpdateService.updateAnswer(survey.getId(), answer.getId(), latestAnswer -> {
                if (!matcher.test(latestAnswer)) {
                    throw exception(ANSWER_NOT_EXISTS);
                }
                return buildUpdateAnswer(publicQuery, latestAnswer, reqVO.getAnswers());
            });
            return null;
        });
    }

    /**
     * 校验查询页允许修改且条件已填全，并构建答卷的匹配规则；不通过时不计入失败次数
     */
    private Predicate<SurveyAnswerDO> buildUpdatableMatcher(SurveyDO survey, SurveyDO.PublicQuery publicQuery,
                                                            Map<String, Object> conditions) {
        if (!Boolean.TRUE.equals(publicQuery.getAllowUpdate())) {
            throw exception(PUBLIC_QUERY_UPDATE_FORBIDDEN);
        }
        List<SurveyQuestion> questions = SurveyPublicQueryUtils.getConditionQuestions(
                versionService.getSchema(survey.getId(), survey.getVersion()), publicQuery);
        Map<String, Object> conditionAnswers = SurveyPublicQueryUtils.getConditionAnswers(questions, conditions);
        return answer -> isAnswerUpdatable(survey.getId(), answer, questions, conditionAnswers);
    }

    /**
     * 校验密码、条件与答卷；任一不符时提示相同并计入失败次数，避免试探
     */
    @VisibleForTesting
    SurveyAnswerDO validateAnswerMatched(SurveyDO.PublicQuery publicQuery, SurveyShareQueryAnswerReqVO reqVO,
                                         Predicate<SurveyAnswerDO> matcher, String ip) {
        beginAttempt(publicQuery, ip);
        SurveyAnswerDO answer = answerQueryService.validateAnswerExists(reqVO.getAnswerId());
        boolean answerMatched = matcher.test(answer);
        if (!isPasswordMatched(publicQuery, reqVO.getPassword()) || !answerMatched) {
            throw exception(ANSWER_NOT_EXISTS);
        }
        releaseAttempt(publicQuery, ip);
        return answer;
    }

    /**
     * 判断答卷属于当前问卷、状态有效，且满足全部查询条件
     */
    private boolean isAnswerUpdatable(Long surveyId, SurveyAnswerDO answer, List<SurveyQuestion> questions,
                                      Map<String, Object> conditionAnswers) {
        return surveyId.equals(answer.getSurveyId())
                && SurveyAnswerStatusEnum.VALID.getStatus().equals(answer.getStatus())
                && SurveyPublicQueryUtils.isAnswersMatched(answer,
                versionService.getSchema(surveyId, answer.getVersion()), questions, conditionAnswers);
    }

    /**
     * 合并修改的答案，并按答卷所属版本重新校验、清洗与计分
     */
    @VisibleForTesting
    SurveyAnswerDO buildUpdateAnswer(SurveyDO.PublicQuery publicQuery, SurveyAnswerDO answer,
                                     Map<String, Object> updateAnswers) {
        // 1. 校验字段权限
        SurveySchema schema = versionService.getSchema(answer.getSurveyId(), answer.getVersion());
        Map<String, Integer> fields = SurveyPublicQueryUtils.getFields(publicQuery, schema);
        if (!SurveyPublicQueryUtils.getWritableKeys(fields).containsAll(updateAnswers.keySet())) {
            throw exception(PUBLIC_QUERY_FIELD_FORBIDDEN);
        }

        // 2. 合并后校验
        Map<String, Object> rawAnswers = new LinkedHashMap<>(answer.getAnswers());
        rawAnswers.putAll(updateAnswers);
        SurveyEvaluateResult result = SurveyLogicEngine.evaluate(schema, rawAnswers);
        SurveyPublicQueryUtils.validateAnswers(schema, result, rawAnswers, updateAnswers.keySet(), fields.keySet());
        Map<String, Object> answers = SurveyAnswerEngine.clean(schema, result, rawAnswers);
        SurveyPublicQueryUtils.validateAnswersKept(schema, answer.getAnswers(), answers, updateAnswers);
        // 只有新选择的预约时段需要校验是否截止
        optionQuotaService.validateBookingNotExpired(schema, answers, CollUtil.subtractToList(
                SurveySlotKeyUtils.build(schema, answers), SurveySlotKeyUtils.build(schema, answer.getAnswers())));

        // 3. 重新计分
        SurveyAnswerDO updateObj = new SurveyAnswerDO().setAnswers(answers);
        SurveyScoreResult score = SurveyScoreEngine.score(schema, result, answers);
        if (score != null) {
            updateObj.setTotalScore(score.getTotal()).setDimensionScores(score.getDimensions());
        }
        return updateObj;
    }

    /**
     * 定位查询页并在所属租户内执行；停用、过期、问卷不可用均提示查询链接无效
     */
    private <T> T executeByQueryCode(String queryCode, BiFunction<SurveyDO, SurveyDO.PublicQuery, T> function) {
        try {
            // 查询码由问卷短码与随机串组成
            return executeByCode(StrUtil.subBefore(queryCode, "_", true), survey -> {
                SurveyDO.PublicQuery publicQuery = findFirst(survey.getPublicQueries(),
                        item -> item.getQueryCode().equals(queryCode));
                if (publicQuery == null || Boolean.TRUE.equals(survey.getAnonymous())
                        || !isPublicQueryEnabled(publicQuery)) {
                    throw exception(PUBLIC_QUERY_INVALID);
                }
                return function.apply(survey, publicQuery);
            });
        } catch (ServiceException e) {
            if (PUBLIC_CODE_INVALID.getCode().equals(e.getCode())) {
                throw exception(PUBLIC_QUERY_INVALID);
            }
            throw e;
        }
    }

    /**
     * 判断公开查询已开启，且在有效时间内
     */
    private static boolean isPublicQueryEnabled(SurveyDO.PublicQuery publicQuery) {
        LocalDateTime now = LocalDateTime.now();
        return Boolean.TRUE.equals(publicQuery.getEnabled())
                && (publicQuery.getStartTime() == null || !publicQuery.getStartTime().isAfter(now))
                && (publicQuery.getEndTime() == null || publicQuery.getEndTime().isAfter(now));
    }

    /**
     * 校验凭证前登记 1 次尝试，成功后撤销；并发试错时也不会超过上限
     */
    private void beginAttempt(SurveyDO.PublicQuery publicQuery, String ip) {
        String queryCode = publicQuery.getQueryCode();
        if (!shareFailRedisDAO.tryAttempt("query", queryCode + ":" + ip, QUERY_IP_MAX_FAIL_COUNT, QUERY_IP_LOCK_DURATION)) {
            throw exception(PUBLIC_RATE_LIMITED);
        }
        if (!shareFailRedisDAO.tryAttempt("query-page", queryCode, QUERY_PAGE_MAX_FAIL_COUNT, QUERY_PAGE_LOCK_DURATION)) {
            // 被整页暂停拦截时没有真正校验，不计入该 IP 的失败次数
            shareFailRedisDAO.releaseAttempt("query", queryCode + ":" + ip);
            throw exception(PUBLIC_RATE_LIMITED);
        }
    }

    /**
     * 凭证校验通过后，归还占用的尝试次数
     */
    private void releaseAttempt(SurveyDO.PublicQuery publicQuery, String ip) {
        shareFailRedisDAO.releaseAttempt("query", publicQuery.getQueryCode() + ":" + ip);
        shareFailRedisDAO.releaseAttempt("query-page", publicQuery.getQueryCode());
    }

    /**
     * 判断查询密码是否正确，未设置密码时直接通过
     */
    private static boolean isPasswordMatched(SurveyDO.PublicQuery publicQuery, String password) {
        return StrUtil.isEmpty(publicQuery.getPassword())
                || SurveyPrivacyUtils.equalsConstantTime(publicQuery.getPassword(), password);
    }

}
