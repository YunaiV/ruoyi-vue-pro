package cn.iocoder.yudao.module.survey.service.share;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.biz.system.tenant.TenantCommonApi;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyFormQuotaRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyFormRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyOcrRecognizeRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveySubmitRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyUploadRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyOpenSyncAnswerPageReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyOpenSyncAnswerRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyOpenSyncFieldsRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareDraftSaveReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareGateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareOcrRecognizeReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareOptionSearchReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryAnswerDetailRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryAnswerReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryAnswerRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryUpdateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryVerifyReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareReportDataRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareReportRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareReportVerifyReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareSmsCodeSendReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareSubmitReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareUploadReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareVerifyRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareWechatJsapiRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareWechatVerifyReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyStatisticsOverviewRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyRespondentDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyVersionDO;
import cn.iocoder.yudao.module.survey.dal.redis.share.SurveyPreviewCodeRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.share.SurveyPreviewCodeRedisDAO.SurveyPreviewCode;
import cn.iocoder.yudao.module.survey.dal.redis.share.SurveyShareFailRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.share.SurveyShareTokenRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.share.SurveyShareTokenRedisDAO.SurveyShareToken;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerAuditStatusEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyCollectStateEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentSourceEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyAnswerEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyEvaluateResult;
import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyLogicEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.score.SurveyScoreEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.score.SurveyScoreResult;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyRandomDrawUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlotKeyUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyTextUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils;
import cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerQueryService;
import cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerUpdateService;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyAnswerQueryReqBO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyCollectStateRespBO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyMergedQuestionRespBO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveySubmitReqBO;
import cn.iocoder.yudao.module.survey.service.ocr.SurveyOcrService;
import cn.iocoder.yudao.module.survey.service.statistics.SurveyStatisticsService;
import cn.iocoder.yudao.module.survey.service.statistics.bo.SurveyStatisticsReportRespBO;
import cn.iocoder.yudao.module.survey.service.survey.SurveyOptionQuotaService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyOptionSourceService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyRespondentService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyVersionService;
import cn.iocoder.yudao.module.survey.util.SurveyAnswerUtils;
import cn.iocoder.yudao.module.survey.util.SurveyClientInfoUtils;
import cn.iocoder.yudao.module.survey.util.SurveyContentUtils;
import cn.iocoder.yudao.module.survey.util.SurveyPrivacyUtils;
import cn.iocoder.yudao.module.survey.util.SurveyQuestionUtils;
import cn.iocoder.yudao.module.survey.util.SurveyRespondentUtils;
import cn.iocoder.yudao.module.survey.util.SurveySettingUtils;
import cn.iocoder.yudao.module.survey.util.SurveyShareQueryUtils;
import cn.iocoder.yudao.module.system.api.social.SocialClientApi;
import cn.iocoder.yudao.module.system.api.social.SocialUserApi;
import cn.iocoder.yudao.module.system.api.social.dto.SocialUserRespDTO;
import cn.iocoder.yudao.module.system.enums.social.SocialTypeEnum;
import com.anji.captcha.model.common.CaptchaTypeEnum;
import com.anji.captcha.model.vo.CaptchaVO;
import com.anji.captcha.service.CaptchaService;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.*;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;

/**
 * 问卷分享 Service 实现类：公开填报、草稿预览、公开查询、公开统计报表、开放数据同步
 *
 * 除生成预览码外无需登录，由短码、查询码或预览码定位问卷，切换到问卷所属租户后执行。
 * 公开填报、公开查询、公开统计报表先验证并签发访问凭证，后续请求只凭访问凭证访问；凭证按场景隔离，
 * 每次使用都重新校验问卷状态与访问设置，密码、访问模式变更或关闭分享后立即失效。
 * 公开填报、公开查询会校验门禁，并拒绝内部问卷；公开统计报表只校验报表密码，开放数据同步只校验密钥，都不限制访问模式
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
     * 单 IP 对单个问卷的数据同步 API 密钥失败上限
     */
    private static final int SYNC_IP_MAX_FAIL_COUNT = 10;
    /**
     * 单 IP 对单个问卷的密钥失败次数的统计时长；达到上限后，到期前不能再拉取
     */
    private static final Duration SYNC_IP_LOCK_DURATION = Duration.ofMinutes(15);

    /**
     * 单 IP 对单个问卷的公开统计报表密码失败上限
     */
    private static final int REPORT_IP_MAX_FAIL_COUNT = 10;
    /**
     * 单 IP 对单个问卷的公开统计报表密码失败次数的统计时长；达到上限后，到期前不能再查看
     */
    private static final Duration REPORT_IP_LOCK_DURATION = Duration.ofMinutes(15);

    /**
     * 单 IP 对单个问卷的短信验证码发送上限
     */
    private static final int SMS_IP_MAX_COUNT = 10;
    /**
     * 单 IP 对单个问卷的短信验证码发送次数的统计时长；达到上限后，到期前不能再发送
     */
    private static final Duration SMS_IP_LIMIT_DURATION = Duration.ofMinutes(15);

    /**
     * 单 IP 对单个问卷的附件上传上限
     */
    private static final int UPLOAD_IP_MAX_COUNT = 10;
    /**
     * 单个问卷的附件上传上限
     */
    private static final int UPLOAD_SURVEY_MAX_COUNT = 60;
    /**
     * 附件上传次数的统计时长；达到上限后，到期前不能再上传
     */
    private static final Duration UPLOAD_LIMIT_DURATION = Duration.ofMinutes(1);
    /**
     * 单个问卷每分钟的 OCR 识别上限，避免更换 IP 耗尽服务商的额度
     */
    private static final int OCR_SURVEY_MAX_COUNT = 60;

    @Resource
    private SurveyShareFailRedisDAO shareFailRedisDAO;
    @Resource
    private SurveyPreviewCodeRedisDAO previewCodeRedisDAO;
    @Resource
    private SurveyShareTokenRedisDAO shareTokenRedisDAO;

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
    private SurveyOptionSourceService optionSourceService;
    @Resource
    private SurveyStatisticsService statisticsService;
    @Resource
    private SurveyOcrService ocrService;
    @Autowired(required = false) // 由于 yudao.captcha.enable 配置项，可以关闭验证码的功能，所以这里只能不强制注入
    private CaptchaService captchaService;

    @Resource
    private TenantCommonApi tenantCommonApi;
    @Resource
    private SocialClientApi socialClientApi;
    @Resource
    private SocialUserApi socialUserApi;

    // ========== 公开填报 ==========

    @Override
    public SurveyShareRespVO getSurvey(String code, String channelCode, String ip, String deviceId) {
        return executeByChannel(code, channelCode, survey -> {
            SurveyVersionDO version = versionService.getVersion(survey.getId(), survey.getVersion());
            SurveyDO.Collect collect = SurveySettingUtils.getCollect(survey);
            boolean wechatAuthEnabled = SurveySettingUtils.isWechatAuthEnabled(survey);
            SurveyShareRespVO respVO = new SurveyShareRespVO().setCode(survey.getCode())
                    .setTitle(version.getTitle()).setDescription(version.getDescription())
                    .setAnonymous(version.getAnonymous()).setAccessMode(survey.getAccessMode())
                    .setStyle(versionService.getSchema(survey.getId(), survey.getVersion()).getStyle())
                    .setWechatOnly(SurveySettingUtils.isWechatOnly(survey)).setWechatAuthEnabled(wechatAuthEnabled)
                    .setWechatShareTitle(collect.getWechatShareTitle()).setWechatShareDesc(collect.getWechatShareDesc())
                    .setWechatShareImage(collect.getWechatShareImage());
            // 情况一：内部问卷需要登录后填写，由前端跳转，浏览数在内部填报页累计
            if (SurveyAccessModeEnum.PRIVATE.getMode().equals(survey.getAccessMode())) {
                return respVO.setSurveyId(survey.getId()).setCaptcha(false).setDeviceLimited(false)
                        .setState(SurveyCollectStateEnum.NEED_LOGIN.getState());
            }
            // 情况二：公开问卷；微信授权前后会各打开一次，因此在授权成功后才累计浏览数
            if (!wechatAuthEnabled) {
                surveyService.increaseViewCount(survey.getId());
            }
            SurveyCollectStateRespBO state = answerQueryService.getCollectState(survey);
            return respVO.setState(state.getState().getState()).setMessage(state.getMessage())
                    .setCaptcha(captchaService != null && answerQueryService.isCaptchaRequired(survey, ip))
                    .setDeviceLimited(answerQueryService.isDeviceLimited(survey, deviceId));
        });
    }

    @Override
    public SurveyShareVerifyRespVO verifySurvey(SurveyShareGateReqVO reqVO, String wechatToken, String ip, String userAgent) {
        return executeByChannel(reqVO.getCode(), reqVO.getChannelCode(), survey -> {
            // 1.1 校验微信环境与微信授权；排在门禁之前，避免浪费密码的尝试次数
            validateWechatBrowser(survey, userAgent);
            SurveyShareToken wechatSession = validateWechatToken(survey, wechatToken);
            // 1.2 校验门禁
            SurveyRespondentDO respondent = validateGate(survey, reqVO, ip);

            // 2. 签发访问凭证
            SurveyShareToken session = new SurveyShareToken().setScene(SurveyShareTokenRedisDAO.SCENE_FILL)
                    .setTenantId(survey.getTenantId()).setSurveyId(survey.getId()).setCode(survey.getCode())
                    .setChannelCode(reqVO.getChannelCode()).setAccessFingerprint(buildGateFingerprint(survey));
            if (respondent != null) {
                session.setRespondentId(respondent.getId()).setExtKey(respondent.getExtKey());
            }
            if (wechatSession != null) {
                session.setWechatOpenid(wechatSession.getWechatOpenid()).setWechatNickname(wechatSession.getWechatNickname());
            }
            return createShareToken(session);
        });
    }

    @Override
    public String getWechatAuthUrl(String code, String redirectUri) {
        return executeByCode(code, survey -> {
            validateWechatAuth(survey, redirectUri);
            return socialClientApi.getAuthorizeUrl(SocialTypeEnum.WECHAT_MP.getType(), UserTypeEnum.MEMBER.getValue(), redirectUri);
        });
    }

    @Override
    public SurveyShareVerifyRespVO verifyWechat(SurveyShareWechatVerifyReqVO reqVO, String userAgent) {
        return executeByChannel(reqVO.getCode(), reqVO.getChannelCode(), survey -> {
            // 1. 校验
            validateWechatAuth(survey, reqVO.getRedirectUri());
            validateWechatBrowser(survey, userAgent);
            // 2. 使用授权码换取微信身份
            SocialUserRespDTO socialUser = socialUserApi.getSocialUserByCode(UserTypeEnum.MEMBER.getValue(),
                    SocialTypeEnum.WECHAT_MP.getType(), reqVO.getWechatCode(), reqVO.getWechatState(), reqVO.getRedirectUri());
            if (socialUser == null || StrUtil.isBlank(socialUser.getOpenid())) {
                throw exception(SURVEY_WECHAT_AUTH_REQUIRED);
            }
            surveyService.increaseViewCount(survey.getId());
            // 3. 签发访问凭证；匿名问卷不保存昵称，以已发布的版本为准，草稿中的修改尚未生效
            Boolean anonymous = versionService.getVersion(survey.getId(), survey.getVersion()).getAnonymous();
            return createShareToken(new SurveyShareToken().setScene(SurveyShareTokenRedisDAO.SCENE_WECHAT)
                    .setTenantId(survey.getTenantId()).setSurveyId(survey.getId()).setCode(survey.getCode())
                    .setWechatOpenid(socialUser.getOpenid())
                    .setWechatNickname(Boolean.TRUE.equals(anonymous) ? null : socialUser.getNickname()));
        });
    }

    @Override
    public SurveyShareWechatJsapiRespVO getWechatJsapiSignature(String code, String url) {
        return executeByCode(code, survey -> {
            // 1. 校验；内部问卷不支持微信投放
            if (SurveyAccessModeEnum.PRIVATE.getMode().equals(survey.getAccessMode())) {
                throw exception(SHARE_CODE_INVALID);
            }
            validateWechatUrl(url);
            // 2. 签名；分享卡片不影响填写，失败时统一提示，由前端静默降级
            try {
                return BeanUtils.toBean(socialClientApi.createWxMpJsapiSignature(UserTypeEnum.MEMBER.getValue(),
                        StrUtil.subBefore(url, "#", false)), SurveyShareWechatJsapiRespVO.class);
            } catch (Exception e) {
                log.warn("[getWechatJsapiSignature][问卷({}) 获取微信 JS-SDK 签名失败]", survey.getId(), e);
                throw exception(SURVEY_WECHAT_NOT_CONFIGURED);
            }
        });
    }

    @Override
    public SurveyFormRespVO getForm(String shareToken, String userAgent, String deviceId) {
        SurveyShareToken session = validateShareToken(shareToken, SurveyShareTokenRedisDAO.SCENE_FILL);
        return executeByFillSession(session, true, (survey, respondent) -> {
            // 1. 校验微信环境、收集状态与填写次数
            validateWechatBrowser(survey, userAgent);
            answerQueryService.validateShareOpen(survey);
            SurveyRespondentUtils.validateRespondentLimit(survey, respondent);
            if (answerQueryService.isWechatLimited(survey, session.getWechatOpenid())) {
                throw exception(SURVEY_WECHAT_LIMIT_EXCEEDED);
            }
            // 成员、部门选择题只能由内部员工填写；问卷发布后仍可修改访问模式，因此打开时再次校验
            if (SurveySchemaUtils.hasOrganizationSelect(versionService.getSchema(survey.getId(), survey.getVersion()))) {
                throw exception(SHARE_QUESTION_NOT_SUPPORTED);
            }
            // 2. 获得表单，并记录首次访问与首次打开时间；填写人的识别方式须与提交时一致
            respondentService.updateRespondentVisited(survey, respondent);
            String wechatOpenid = getFillWechatOpenid(survey, session);
            SurveySubmitReqBO submitBO = new SurveySubmitReqBO().setSurvey(survey).setRespondent(respondent)
                    .setWechatOpenid(wechatOpenid).setDeviceId(deviceId);
            return answerQueryService.getForm(survey, null, respondent, wechatOpenid)
                    .setElapsedDuration(answerUpdateService.openAnswerForm(submitBO))
                    .setDrawnQuestionKeys(answerUpdateService.drawQuestionList(submitBO));
        });
    }

    @Override
    public SurveyFormQuotaRespVO getQuota(String shareToken) {
        SurveyShareToken session = validateShareToken(shareToken, SurveyShareTokenRedisDAO.SCENE_FILL);
        return executeByFillSession(session, true, (survey, respondent) -> answerQueryService.getFormQuota(survey));
    }

    @Override
    public List<SurveyOption> searchOptionList(String shareToken, SurveyShareOptionSearchReqVO reqVO) {
        SurveyShareToken session = validateShareToken(shareToken, SurveyShareTokenRedisDAO.SCENE_FILL);
        return executeByFillSession(session, true, (survey, respondent) -> answerQueryService.searchOptionList(survey,
                reqVO.getVersion(), reqVO.getQuestionKey(), reqVO.getKeyword(), reqVO.getLimit()));
    }

    @Override
    public SurveyUploadRespVO uploadFile(String shareToken, SurveyShareUploadReqVO reqVO, String ip) {
        SurveyShareToken session = validateShareToken(shareToken, SurveyShareTokenRedisDAO.SCENE_FILL);
        return executeByFillSession(session, true, (survey, respondent) -> {
            // 1.1 校验收集状态与填写次数
            answerQueryService.validateShareOpen(survey);
            SurveyRespondentUtils.validateRespondentLimit(survey, respondent);
            // 1.2 校验上传频率，每次请求都计数；先校验 IP，避免单个 IP 耗尽整个问卷的次数
            if (!shareFailRedisDAO.tryAttempt(SurveyShareFailRedisDAO.SCENE_UPLOAD_IP, survey.getId() + ":" + ip,
                    UPLOAD_IP_MAX_COUNT, UPLOAD_LIMIT_DURATION)
                    || !shareFailRedisDAO.tryAttempt(SurveyShareFailRedisDAO.SCENE_UPLOAD_SURVEY,
                    String.valueOf(survey.getId()), UPLOAD_SURVEY_MAX_COUNT, UPLOAD_LIMIT_DURATION)) {
                throw exception(SHARE_RATE_LIMITED);
            }

            // 2. 上传
            return answerUpdateService.uploadFile(survey, reqVO.getVersion(), reqVO.getQuestionKey(), reqVO.getFile());
        });
    }

    @Override
    public SurveyOcrRecognizeRespVO recognizeOcr(String shareToken, SurveyShareOcrRecognizeReqVO reqVO, String ip,
                                                 String userAgent) {
        SurveyShareToken session = validateShareToken(shareToken, SurveyShareTokenRedisDAO.SCENE_FILL);
        if (ObjUtil.notEqual(session.getCode(), reqVO.getCode())) {
            throw exception(SHARE_TOKEN_INVALID);
        }
        return executeByFillSession(session, true, (survey, respondent) -> {
            // 1. 校验微信环境、收集状态与填写次数
            validateWechatBrowser(survey, userAgent);
            answerQueryService.validateShareOpen(survey);
            SurveyRespondentUtils.validateRespondentLimit(survey, respondent);

            // 2. 识别，按 IP 与问卷限制频率
            return answerUpdateService.recognizeOcr(survey, reqVO.getVersion(), reqVO.getQuestionKey(),
                    reqVO.getFile(), "ip:" + ip, OCR_SURVEY_MAX_COUNT);
        });
    }

    @Override
    public void sendSmsCode(String shareToken, SurveyShareSmsCodeSendReqVO reqVO, String ip) {
        SurveyShareToken session = validateShareToken(shareToken, SurveyShareTokenRedisDAO.SCENE_FILL);
        executeByFillSession(session, true, (survey, respondent) -> {
            // 1.1 校验收集状态与填写次数
            answerQueryService.validateShareOpen(survey);
            SurveyRespondentUtils.validateRespondentLimit(survey, respondent);
            // 1.2 校验发送频率；每次请求都计数，不撤销
            if (!shareFailRedisDAO.tryAttempt(SurveyShareFailRedisDAO.SCENE_SMS, survey.getId() + ":" + ip,
                    SMS_IP_MAX_COUNT, SMS_IP_LIMIT_DURATION)) {
                throw exception(SHARE_RATE_LIMITED);
            }

            // 2. 发送
            answerUpdateService.sendSmsCode(survey, reqVO.getQuestionKey(), reqVO.getMobile(), ip);
            return null;
        });
    }

    @Override
    public SurveySubmitRespVO submit(String shareToken, SurveyShareSubmitReqVO reqVO, String ip, String userAgent,
                                     String deviceId) {
        SurveyShareToken session = validateShareToken(shareToken, SurveyShareTokenRedisDAO.SCENE_FILL);
        // 渠道、收集状态与填写次数由提交逻辑在幂等之后校验，断网重试时不会误报
        return executeByFillSession(session, false, (survey, respondent) -> {
            validateWechatBrowser(survey, userAgent);
            // 以凭证中的渠道码为准，避免提交时更换渠道码绕过停用校验
            String channelCode = StrUtil.blankToDefault(session.getChannelCode(), reqVO.getChannelCode());
            SurveySubmitReqBO submitBO = new SurveySubmitReqBO().setSurvey(survey).setRespondent(respondent)
                    .setClientAnswerId(reqVO.getClientAnswerId()).setVersion(reqVO.getVersion()).setAnswers(reqVO.getAnswers())
                    .setChannelCode(channelCode).setExt(reqVO.getExt()).setDuration(reqVO.getDuration())
                    .setAutoSubmit(reqVO.getAutoSubmit()).setSwitchScreenCount(reqVO.getSwitchScreenCount())
                    .setSmsCodes(reqVO.getSmsCodes()).setDrawnQuestionKeys(reqVO.getDrawnQuestionKeys())
                    .setDeviceId(deviceId).setUserIp(ip).setUserAgent(userAgent);
            if (SurveySettingUtils.isWechatAuthEnabled(survey)) {
                submitBO.setWechatOpenid(session.getWechatOpenid()).setWechatNickname(session.getWechatNickname());
            }
            // 凭证只能核销一次，由答卷提交在幂等、状态与限次校验之后，按触发条件执行
            if (Boolean.TRUE.equals(SurveySettingUtils.getCollect(survey).getCaptchaEnabled())) {
                submitBO.setCaptchaValidator(() -> validateCaptcha(reqVO.getCaptchaVerification()));
            }
            return answerUpdateService.submit(submitBO);
        });
    }

    @Override
    public void saveDraft(String shareToken, SurveyShareDraftSaveReqVO reqVO) {
        SurveyShareToken session = validateShareToken(shareToken, SurveyShareTokenRedisDAO.SCENE_FILL);
        executeByFillSession(session, true, (survey, respondent) -> {
            // 是否开启暂存、收集状态与填写次数由暂存逻辑校验
            answerUpdateService.saveAnswerDraft(new SurveySubmitReqBO().setSurvey(survey).setRespondent(respondent)
                    .setWechatOpenid(getFillWechatOpenid(survey, session)).setVersion(reqVO.getVersion())
                    .setAnswers(reqVO.getAnswers()).setDrawnQuestionKeys(reqVO.getDrawnQuestionKeys())
                    .setDuration(reqVO.getDuration())
                    .setSwitchScreenCount(reqVO.getSwitchScreenCount()));
            return null;
        });
    }

    @Override
    public void deleteDraft(String shareToken) {
        SurveyShareToken session = validateShareToken(shareToken, SurveyShareTokenRedisDAO.SCENE_FILL);
        executeByFillSession(session, true, (survey, respondent) -> {
            answerUpdateService.deleteAnswerDraft(survey.getId(), respondent, null, getFillWechatOpenid(survey, session));
            return null;
        });
    }

    /**
     * 获得用于识别填写人的微信 openid；问卷没有开启微信授权时返回空，不使用凭证中残留的授权
     */
    private static String getFillWechatOpenid(SurveyDO survey, SurveyShareToken session) {
        return SurveySettingUtils.isWechatAuthEnabled(survey) ? session.getWechatOpenid() : null;
    }

    /**
     * 校验门禁
     *
     * @return 白名单对象，其它门禁返回空
     */
    @VisibleForTesting
    SurveyRespondentDO validateGate(SurveyDO survey, SurveyShareGateReqVO reqVO, String ip) {
        // 情况一：内部问卷，只能登录后填写
        if (SurveyAccessModeEnum.PRIVATE.getMode().equals(survey.getAccessMode())) {
            throw exception(SHARE_CODE_INVALID);
        }
        // 情况二：无门禁
        boolean password = SurveyAccessModeEnum.PASSWORD.getMode().equals(survey.getAccessMode());
        boolean whitelist = SurveyAccessModeEnum.WHITELIST.getMode().equals(survey.getAccessMode());
        if (!password && !whitelist) {
            return null;
        }

        // 情况三：密码、白名单
        // 1. 先登记 1 次尝试，通过后再撤销，并发试错时也不会超过上限
        String object = survey.getId() + ":" + ip;
        if (!shareFailRedisDAO.tryAttempt(SurveyShareFailRedisDAO.SCENE_GATE, object,
                GATE_MAX_FAIL_COUNT, GATE_LOCK_DURATION)) {
            throw exception(SHARE_RATE_LIMITED);
        }
        // 2. 校验密码或白名单
        SurveyRespondentDO respondent = null;
        if (password) {
            if (!SurveyPrivacyUtils.equalsConstantTime(SurveySettingUtils.getCollect(survey).getPassword(),
                    reqVO.getPassword())) {
                throw exception(SHARE_PASSWORD_ERROR);
            }
        } else {
            respondent = validateRespondent(survey.getId(),
                    StrUtil.trim(StrUtil.blankToDefault(reqVO.getK(), reqVO.getExtKey())));
        }
        // 3. 校验通过，撤销登记
        shareFailRedisDAO.releaseAttempt(SurveyShareFailRedisDAO.SCENE_GATE, object);
        return respondent;
    }

    /**
     * 校验开启仅微信内填写的问卷，在微信内置浏览器中打开
     */
    @VisibleForTesting
    static void validateWechatBrowser(SurveyDO survey, String userAgent) {
        if (SurveySettingUtils.isWechatOnly(survey) && !SurveyClientInfoUtils.isWechatBrowser(userAgent)) {
            throw exception(SURVEY_WECHAT_ONLY);
        }
    }

    /**
     * 校验可以发起微信授权：问卷已开启微信授权，回调地址合法，且公众号已配置
     */
    @VisibleForTesting
    void validateWechatAuth(SurveyDO survey, String redirectUri) {
        if (!SurveySettingUtils.isWechatAuthEnabled(survey)) {
            throw exception(SHARE_CODE_INVALID);
        }
        validateWechatUrl(redirectUri);
        if (!surveyService.isWechatMpConfigured()) {
            throw exception(SURVEY_WECHAT_NOT_CONFIGURED);
        }
    }

    /**
     * 校验页面地址只使用 http 或 https 协议
     */
    @VisibleForTesting
    static void validateWechatUrl(String url) {
        if (!HttpUtils.isHttpUrl(url)) {
            throw exception(SURVEY_WECHAT_URL_INVALID);
        }
    }

    /**
     * 校验微信授权的访问凭证属于当前问卷，并续期
     *
     * @return 会话信息；没有开启微信授权时返回 null
     */
    @VisibleForTesting
    SurveyShareToken validateWechatToken(SurveyDO survey, String wechatToken) {
        if (!SurveySettingUtils.isWechatAuthEnabled(survey)) {
            return null;
        }
        SurveyShareToken session = StrUtil.isBlank(wechatToken) ? null : shareTokenRedisDAO.get(wechatToken);
        if (session == null || !SurveyShareTokenRedisDAO.SCENE_WECHAT.equals(session.getScene())
                || !survey.getId().equals(session.getSurveyId())) {
            throw exception(SURVEY_WECHAT_AUTH_REQUIRED);
        }
        shareTokenRedisDAO.renew(session.getToken());
        return session;
    }

    /**
     * 校验外部凭证在白名单中；自动登记的是已移出名单的对象，不能再填写
     */
    @VisibleForTesting
    SurveyRespondentDO validateRespondent(Long surveyId, String extKey) {
        SurveyRespondentDO respondent = respondentService.getRespondentByExtKey(surveyId, extKey);
        if (respondent == null || !SurveyRespondentSourceEnum.ASSIGNED.getSource().equals(respondent.getSource())) {
            throw exception(SHARE_IDENTITY_INVALID);
        }
        return respondent;
    }

    /**
     * 在公开填报会话所属的租户内执行；每次都重新校验问卷、渠道、访问设置、白名单与微信授权
     *
     * @param session 会话信息
     * @param validateChannel 是否校验投放渠道没有停用；提交时由提交逻辑校验
     * @param function 执行逻辑，入参为问卷与白名单对象，其它门禁的白名单对象为空
     * @return 执行结果
     */
    private <T> T executeByFillSession(SurveyShareToken session, boolean validateChannel,
                                       BiFunction<SurveyDO, SurveyRespondentDO, T> function) {
        return executeBySession(session, survey -> {
            // 1.1 校验渠道没有停用
            if (validateChannel) {
                SurveySettingUtils.validateChannelEnabled(survey, session.getChannelCode());
            }
            // 1.2 校验没有改为内部问卷，且访问模式、密码没有变更
            if (SurveyAccessModeEnum.PRIVATE.getMode().equals(survey.getAccessMode())) {
                throw exception(SHARE_CODE_INVALID);
            }
            boolean password = SurveyAccessModeEnum.PASSWORD.getMode().equals(survey.getAccessMode());
            validateAccessFingerprint(session, buildGateFingerprint(survey), password);
            // 1.3 校验仍在白名单中；移出后重新加入的是新对象，需要重新验证
            SurveyRespondentDO respondent = null;
            if (SurveyAccessModeEnum.WHITELIST.getMode().equals(survey.getAccessMode())) {
                respondent = validateRespondent(survey.getId(), session.getExtKey());
                if (!respondent.getId().equals(session.getRespondentId())) {
                    throw exception(SHARE_IDENTITY_INVALID);
                }
            }
            // 1.4 校验已绑定微信身份；签发凭证之后才开启微信授权的，需要重新验证
            if (SurveySettingUtils.isWechatAuthEnabled(survey) && StrUtil.isEmpty(session.getWechatOpenid())) {
                throw exception(SURVEY_WECHAT_AUTH_REQUIRED);
            }

            // 2. 续期后执行
            shareTokenRedisDAO.renew(session.getToken());
            return function.apply(survey, respondent);
        });
    }

    /**
     * 构建公开填报的访问设置指纹；密码只在密码访问时参与
     */
    private static String buildGateFingerprint(SurveyDO survey) {
        boolean password = SurveyAccessModeEnum.PASSWORD.getMode().equals(survey.getAccessMode());
        return buildAccessFingerprint(survey.getId() + ":" + survey.getAccessMode(),
                password ? SurveySettingUtils.getCollect(survey).getPassword() : null);
    }

    /**
     * 核销滑块验证凭证，不通过时抛出异常；每个凭证只能使用一次
     *
     * @param captchaVerification 滑块验证凭证
     */
    @VisibleForTesting
    void validateCaptcha(String captchaVerification) {
        // 如果验证码关闭，则不进行校验
        if (captchaService == null) {
            return;
        }

        // 1. 未完成滑块验证
        if (StrUtil.isBlank(captchaVerification)) {
            throw exception(SHARE_CAPTCHA_ERROR);
        }
        // 2. 核销凭证
        CaptchaVO captchaVO = new CaptchaVO();
        captchaVO.setCaptchaType(CaptchaTypeEnum.BLOCKPUZZLE.getCodeValue());
        captchaVO.setCaptchaVerification(captchaVerification);
        if (!captchaService.verification(captchaVO).isSuccess()) {
            throw exception(SHARE_CAPTCHA_ERROR);
        }
    }

    /**
     * 校验投放渠道没有停用后，在问卷所属租户内执行
     *
     * @param code 问卷短码
     * @param channelCode 渠道码，可为空
     * @param function 执行逻辑，入参为问卷
     * @return 执行结果
     */
    private <T> T executeByChannel(String code, String channelCode, Function<SurveyDO, T> function) {
        return executeByCode(code, survey -> {
            SurveySettingUtils.validateChannelEnabled(survey, channelCode);
            return function.apply(survey);
        });
    }

    /**
     * 在问卷所属租户内执行；不存在、未发布、已删除、租户停用均提示链接无效，避免泄露问卷是否存在
     *
     * @param code 问卷短码
     * @param function 执行逻辑，入参为问卷
     * @return 执行结果
     */
    private <T> T executeByCode(String code, Function<SurveyDO, T> function) {
        return executeByCode(code, SurveyContentUtils::isPublished, function);
    }

    /**
     * 在问卷所属租户内执行；不存在、已删除、不满足可用条件、租户停用均提示链接无效
     *
     * @param code 问卷短码
     * @param available 判断问卷是否可用
     * @param function 执行逻辑，入参为问卷
     * @return 执行结果
     */
    private <T> T executeByCode(String code, Predicate<SurveyDO> available, Function<SurveyDO, T> function) {
        // 1. 忽略租户，按短码定位问卷
        SurveyDO survey = StrUtil.isBlank(code) ? null
                : TenantUtils.executeIgnore(() -> surveyService.getSurveyByCode(code));
        // 数据库排序规则可能不区分大小写，短码需要严格一致
        if (survey == null || !code.equals(survey.getCode()) || !available.test(survey)) {
            throw exception(SHARE_CODE_INVALID);
        }
        // 2. 切换租户执行
        return executeByTenant(survey.getTenantId(), () -> function.apply(survey));
    }

    /**
     * 校验租户有效后，切换到该租户执行；租户停用时提示链接无效
     */
    private <T> T executeByTenant(Long tenantId, Callable<T> callable) {
        // 1. 校验租户
        try {
            tenantCommonApi.validateTenant(tenantId);
        } catch (ServiceException e) {
            throw exception(SHARE_CODE_INVALID);
        }
        // 2. 切换租户执行
        return TenantUtils.execute(tenantId, callable);
    }

    // ========== 访问凭证 ==========

    /**
     * 签发访问凭证
     */
    private SurveyShareVerifyRespVO createShareToken(SurveyShareToken session) {
        return new SurveyShareVerifyRespVO().setShareToken(shareTokenRedisDAO.create(session))
                .setExpiresIn(SurveyShareTokenRedisDAO.TIMEOUT.getSeconds());
    }

    /**
     * 校验访问凭证有效，且由当前场景签发；场景不符与不存在提示相同
     */
    @VisibleForTesting
    SurveyShareToken validateShareToken(String shareToken, String scene) {
        SurveyShareToken session = StrUtil.isBlank(shareToken) ? null : shareTokenRedisDAO.get(shareToken);
        if (session == null || !scene.equals(session.getScene())) {
            throw exception(SHARE_TOKEN_INVALID);
        }
        return session;
    }

    /**
     * 在会话所属租户内执行；租户与问卷只取自会话，未发布、已删除、租户停用均提示链接无效
     */
    private <T> T executeBySession(SurveyShareToken session, Function<SurveyDO, T> function) {
        return executeByTenant(session.getTenantId(), () -> {
            SurveyDO survey = surveyService.getActiveSurvey(session.getSurveyId());
            if (survey == null || !SurveyContentUtils.isPublished(survey)) {
                throw exception(SHARE_CODE_INVALID);
            }
            return function.apply(survey);
        });
    }

    /**
     * 校验签发凭证后，访问设置没有变更
     *
     * @param session 会话信息
     * @param accessFingerprint 最新的访问设置指纹
     * @param password 最新设置是否需要密码；需要时提示重新输入密码
     */
    @VisibleForTesting
    static void validateAccessFingerprint(SurveyShareToken session, String accessFingerprint, boolean password) {
        if (!accessFingerprint.equals(session.getAccessFingerprint())) {
            throw exception(password ? SHARE_PASSWORD_CHANGED : SHARE_TOKEN_INVALID);
        }
    }

    /**
     * 构建访问设置指纹，只保存散列，避免明文密码写入会话；没有设置密码与密码为空等价
     */
    private static String buildAccessFingerprint(String object, String password) {
        return DigestUtil.sha256Hex(object + ":" + StrUtil.nullToEmpty(password));
    }

    // ========== 草稿预览 ==========

    @Override
    public String createPreviewCode(Long id, Long userId) {
        SurveyDO survey = surveyService.getSurvey(id, userId);
        return previewCodeRedisDAO.create(survey.getTenantId(), survey.getId());
    }

    @Override
    public SurveyFormRespVO getPreviewForm(String code) {
        // 1. 校验预览码
        SurveyPreviewCode previewCode = previewCodeRedisDAO.get(code);
        if (previewCode == null) {
            throw exception(SHARE_CODE_INVALID);
        }

        // 2. 获得草稿；标题、说明与匿名设置同样取草稿态，不取线上版本
        return executeByTenant(previewCode.getTenantId(), () -> {
            SurveyDO survey = surveyService.getActiveSurvey(previewCode.getSurveyId());
            if (survey == null) {
                throw exception(SHARE_CODE_INVALID);
            }
            SurveySchema schema = SurveySchemaUtils.stripForPublic(
                    optionSourceService.resolveSchemaOptions(survey.getContent()));
            return new SurveyFormRespVO().setCode(survey.getCode()).setVersion(survey.getVersion())
                    .setTitle(survey.getTitle()).setDescription(survey.getDescription()).setAnonymous(survey.getAnonymous())
                    .setSchema(schema).setQuotas(optionQuotaService.getPreviewQuotaList(survey.getId(), schema))
                    .setDrawnQuestionKeys(SurveyRandomDrawUtils.isEnabled(schema) ? SurveyRandomDrawUtils.draw(schema) : null)
                    .setMaxUploadMb(answerQueryService.getMaxUploadMb()).setOcrEnabled(ocrService.isEnabled())
                    .setServerTime(LocalDateTime.now());
        });
    }

    // ========== 公开查询 ==========

    @Override
    public SurveyShareQueryRespVO getQuery(String queryCode) {
        return executeByQueryCode(queryCode, (survey, shareQuery) -> {
            SurveySchema schema = versionService.getSchema(survey.getId(), survey.getVersion());
            // 条件题包含已停用的动态选项，仍可以查询到历史答卷
            optionSourceService.fillHistoryOptions(Collections.singletonList(schema));
            return new SurveyShareQueryRespVO().setName(shareQuery.getName())
                    .setSurveyTitle(versionService.getPublishedTitle(survey))
                    .setHasPassword(StrUtil.isNotEmpty(shareQuery.getPassword()))
                    .setAllowUpdate(Boolean.TRUE.equals(shareQuery.getAllowUpdate())).setStyle(schema.getStyle())
                    .setConditions(convertList(SurveyShareQueryUtils.getConditionQuestions(schema, shareQuery), question ->
                            new SurveyShareQueryRespVO.Condition().setQuestionKey(question.getKey())
                                    .setTitle(SurveyTextUtils.toPlainText(question.getTitle()))
                                    .setType(question.getType()).setOptions(question.getOptions())
                                    .setGranularity(SurveyQuestionTypeEnum.DATE.getType().equals(question.getType())
                                            ? SurveyValueUtils.getDateGranularity(question).getGranularity() : null)));
        });
    }

    @Override
    public SurveyShareVerifyRespVO verifyQuery(SurveyShareQueryVerifyReqVO reqVO, String ip) {
        return executeByQueryCode(reqVO.getQueryCode(), (survey, shareQuery) -> {
            // 1. 校验没有被锁定。密码不正确时不提示、也不在此计数，否则可以凭结果或锁定状态试探密码；
            // 由后续查询返回与没有匹配的答卷相同的结果，并一起计入失败次数
            beginAttempt(shareQuery, ip);
            releaseAttempt(shareQuery, ip);

            // 2. 签发访问凭证
            return createShareToken(new SurveyShareToken().setScene(SurveyShareTokenRedisDAO.SCENE_QUERY)
                    .setTenantId(survey.getTenantId()).setSurveyId(survey.getId()).setQueryCode(shareQuery.getQueryCode())
                    .setPasswordMatched(isPasswordMatched(shareQuery, reqVO.getPassword()))
                    .setAccessFingerprint(buildQueryFingerprint(shareQuery)));
        });
    }

    @Override
    public List<SurveyShareQueryAnswerRespVO> getQueryAnswerList(String shareToken, SurveyShareQueryReqVO reqVO,
                                                                 String ip) {
        SurveyShareToken session = validateShareToken(shareToken, SurveyShareTokenRedisDAO.SCENE_QUERY);
        return executeByQuerySession(session, (survey, shareQuery) -> {
            // 1. 校验条件已填全；未填全不计入失败次数
            SurveySchema schema = versionService.getSchema(survey.getId(), survey.getVersion());
            List<SurveyQuestion> questions = SurveyShareQueryUtils.getConditionQuestions(schema, shareQuery);
            Map<String, Object> conditionAnswers = SurveyShareQueryUtils.getConditionAnswers(questions,
                    reqVO.getConditions());

            // 2. 查询并校验密码；密码不正确时也执行查询，返回与没有匹配的答卷完全相同，避免试探密码
            beginAttempt(shareQuery, ip);
            List<SurveyAnswerDO> answers = getMatchedAnswerList(survey.getId(), questions, conditionAnswers);
            if (!session.getPasswordMatched() || answers.isEmpty()) {
                return Collections.emptyList();
            }
            releaseAttempt(shareQuery, ip);

            // 3. 每份答卷按所属版本返回可见题目，同一版本只裁剪一次
            Map<Integer, SurveySchema> schemaMap = new HashMap<>();
            return convertList(answers, answer -> {
                SurveySchema visibleSchema = schemaMap.computeIfAbsent(answer.getVersion(), version -> {
                    SurveySchema answerSchema = versionService.getSchema(survey.getId(), version);
                    optionSourceService.fillHistoryOptions(Collections.singletonList(answerSchema));
                    return SurveyShareQueryUtils.buildVisibleSchema(answerSchema,
                            SurveyShareQueryUtils.getFields(shareQuery, answerSchema).keySet());
                });
                SurveyShareQueryAnswerRespVO respVO = new SurveyShareQueryAnswerRespVO()
                        .setAnswers(SurveyShareQueryUtils.filterAnswers(answer.getAnswers(),
                                convertSet(visibleSchema.getQuestions(), SurveyQuestion::getKey)))
                        .setSchema(SurveyRandomDrawUtils.buildAnswerSchema(visibleSchema, answer.getDrawnQuestionKeys(),
                                Collections.singletonList(answer.getAnswers())));
                fillQueryAnswer(respVO, answer);
                return respVO;
            });
        });
    }

    /**
     * 填充答卷的提交时间、审核结果与核销凭证；备注也用于恢复等内部处理，没有审核结论时不返回；没有通过审核时不返回核销码
     */
    private static void fillQueryAnswer(SurveyShareQueryAnswerRespVO respVO, SurveyAnswerDO answer) {
        respVO.setAnswerId(answer.getId()).setEndTime(answer.getEndTime()).setAuditStatus(answer.getAuditStatus())
                .setReviewRemark(SurveyAnswerAuditStatusEnum.isAudited(answer.getAuditStatus()) ? answer.getReviewRemark() : null)
                .setCheckInCode(SurveyAnswerAuditStatusEnum.isCheckInAllowed(answer.getAuditStatus()) ? answer.getCheckInCode() : null)
                .setCheckInTime(answer.getCheckInTime());
    }

    /**
     * 查询同时满足全部条件的答卷；分批读取后在内存中精确比较，取到满额为止
     */
    private List<SurveyAnswerDO> getMatchedAnswerList(Long surveyId, List<SurveyQuestion> questions,
                                                      Map<String, Object> conditionAnswers) {
        SurveyAnswerQueryReqBO query = new SurveyAnswerQueryReqBO().setSurveyId(surveyId).setAnonymous(false)
                .setStatus(SurveyAnswerStatusEnum.VALID.getStatus());
        return answerQueryService.getMatchedAnswerList(query, (answer, schema) ->
                SurveyShareQueryUtils.isAnswersMatched(answer, schema, questions, conditionAnswers),
                QUERY_ANSWER_MAX_COUNT);
    }

    @Override
    public SurveyShareQueryAnswerDetailRespVO getQueryAnswer(String shareToken, SurveyShareQueryAnswerReqVO reqVO,
                                                             String ip) {
        SurveyShareToken session = validateShareToken(shareToken, SurveyShareTokenRedisDAO.SCENE_QUERY);
        return executeByQuerySession(session, (survey, shareQuery) -> {
            // 1. 校验允许修改，且密码、条件与答卷匹配
            Predicate<SurveyAnswerDO> matcher = buildUpdatableMatcher(survey, shareQuery, reqVO.getConditions());
            SurveyAnswerDO answer = validateAnswerMatched(session, shareQuery, reqVO.getAnswerId(), matcher, ip);

            // 2. 按答卷所属版本返回可见题目、字段权限，以及可修改题目的名额余量
            SurveySchema schema = optionSourceService.resolveSchemaOptions(
                    versionService.getSchema(survey.getId(), answer.getVersion()), answer.getAnswers());
            Map<String, Integer> fields = SurveyShareQueryUtils.getFields(shareQuery, schema);
            Set<String> writableKeys = SurveyShareQueryUtils.getWritableKeys(fields);
            SurveyShareQueryAnswerDetailRespVO respVO = new SurveyShareQueryAnswerDetailRespVO().setFields(fields)
                    .setQuotas(writableKeys.isEmpty() ? Collections.emptyList()
                            : filterList(optionQuotaService.getPublicQuotaList(survey.getId(), schema),
                                    quota -> isQuotaVisible(quota.getQuestionKey(), fields.keySet(), writableKeys)));
            fillQueryAnswer(respVO, answer);
            respVO.setAnswers(SurveyShareQueryUtils.filterAnswers(answer.getAnswers(), fields.keySet()))
                    .setSchema(SurveyShareQueryUtils.buildVisibleSchema(SurveyRandomDrawUtils.buildAnswerSchema(schema,
                            answer.getDrawnQuestionKeys(), Collections.singletonList(answer.getAnswers())), fields.keySet()));
            return respVO;
        });
    }

    /**
     * 判断名额余量能否返回：交叉配额涉及的题目都可见，且至少有一道可以修改
     */
    private static boolean isQuotaVisible(String questionKey, Set<String> visibleKeys, Set<String> writableKeys) {
        List<String> questionKeys = SurveySlotKeyUtils.getQuestionKeys(questionKey);
        return visibleKeys.containsAll(questionKeys) && CollUtil.containsAny(writableKeys, questionKeys);
    }

    @Override
    public void updateQueryAnswer(String shareToken, SurveyShareQueryUpdateReqVO reqVO, String ip) {
        SurveyShareToken session = validateShareToken(shareToken, SurveyShareTokenRedisDAO.SCENE_QUERY);
        executeByQuerySession(session, (survey, shareQuery) -> {
            // 1. 校验允许修改，且密码、条件与答卷匹配
            Predicate<SurveyAnswerDO> matcher = buildUpdatableMatcher(survey, shareQuery, reqVO.getConditions());
            SurveyAnswerDO answer = validateAnswerMatched(session, shareQuery, reqVO.getAnswerId(), matcher, ip);

            // 2. 填充动态选项，已选的历史选项仍然有效；可能请求外部接口，因此在事务外执行
            SurveySchema schema = optionSourceService.resolveSchemaOptions(
                    versionService.getSchema(survey.getId(), answer.getVersion()), answer.getAnswers());

            // 3. 更新；期间答卷可能已被修改或作废，需要重新校验
            try {
                answerUpdateService.updateAnswer(survey.getId(), answer.getId(), latestAnswer -> {
                    if (!matcher.test(latestAnswer)) {
                        throw exception(ANSWER_NOT_EXISTS);
                    }
                    SurveyAnswerDO updateObj = buildUpdateAnswer(shareQuery, latestAnswer,
                            SurveyRandomDrawUtils.buildAnswerSchema(schema, latestAnswer.getDrawnQuestionKeys(),
                                    Arrays.asList(latestAnswer.getAnswers(), reqVO.getAnswers())), reqVO.getAnswers());
                    // 审核结论只针对修改前的答案，修改后需要重新审核
                    if (SurveySettingUtils.isAuditEnabled(survey)
                            && SurveyAnswerAuditStatusEnum.isAudited(latestAnswer.getAuditStatus())) {
                        updateObj.setAuditStatus(SurveyAnswerAuditStatusEnum.PENDING.getStatus());
                    }
                    return updateObj;
                });
            } catch (ServiceException e) {
                // 交叉配额可能涉及不可见的题目，不能提示题号与选项
                if (QUOTA_CROSS_FULL.getCode().equals(e.getCode())) {
                    throw exception(SHARE_QUERY_QUOTA_CROSS_FULL);
                }
                throw e;
            }
            return null;
        });
    }

    /**
     * 校验查询页允许修改且条件已填全，并构建答卷的匹配规则；不通过时不计入失败次数
     */
    private Predicate<SurveyAnswerDO> buildUpdatableMatcher(SurveyDO survey, SurveyDO.ShareQuery shareQuery,
                                                            Map<String, Object> conditions) {
        if (!Boolean.TRUE.equals(shareQuery.getAllowUpdate())) {
            throw exception(SHARE_QUERY_UPDATE_FORBIDDEN);
        }
        List<SurveyQuestion> questions = SurveyShareQueryUtils.getConditionQuestions(
                versionService.getSchema(survey.getId(), survey.getVersion()), shareQuery);
        Map<String, Object> conditionAnswers = SurveyShareQueryUtils.getConditionAnswers(questions, conditions);
        return answer -> isAnswerUpdatable(survey.getId(), answer, questions, conditionAnswers);
    }

    /**
     * 校验密码、条件与答卷；任一不符时提示相同并计入失败次数，避免试探
     */
    @VisibleForTesting
    SurveyAnswerDO validateAnswerMatched(SurveyShareToken session, SurveyDO.ShareQuery shareQuery, Long answerId,
                                         Predicate<SurveyAnswerDO> matcher, String ip) {
        beginAttempt(shareQuery, ip);
        SurveyAnswerDO answer = answerQueryService.validateAnswerExists(answerId);
        boolean answerMatched = matcher.test(answer);
        if (!session.getPasswordMatched() || !answerMatched) {
            throw exception(ANSWER_NOT_EXISTS);
        }
        releaseAttempt(shareQuery, ip);
        return answer;
    }

    /**
     * 判断答卷属于当前问卷、状态有效，且满足全部查询条件
     */
    private boolean isAnswerUpdatable(Long surveyId, SurveyAnswerDO answer, List<SurveyQuestion> questions,
                                      Map<String, Object> conditionAnswers) {
        return surveyId.equals(answer.getSurveyId())
                && SurveyAnswerStatusEnum.VALID.getStatus().equals(answer.getStatus())
                && SurveyShareQueryUtils.isAnswersMatched(answer,
                versionService.getSchema(surveyId, answer.getVersion()), questions, conditionAnswers);
    }

    /**
     * 合并修改的答案，并按答卷所属版本重新校验、清洗与计分
     *
     * @param schema 答卷所属版本的内容，已填充动态选项
     */
    @VisibleForTesting
    SurveyAnswerDO buildUpdateAnswer(SurveyDO.ShareQuery shareQuery, SurveyAnswerDO answer, SurveySchema schema,
                                     Map<String, Object> updateAnswers) {
        // 1. 校验字段权限
        Map<String, Integer> fields = SurveyShareQueryUtils.getFields(shareQuery, schema);
        if (!SurveyShareQueryUtils.getWritableKeys(fields).containsAll(updateAnswers.keySet())) {
            throw exception(SHARE_QUERY_FIELD_FORBIDDEN);
        }

        // 2. 合并后校验
        Map<String, Object> rawAnswers = new LinkedHashMap<>(answer.getAnswers());
        rawAnswers.putAll(updateAnswers);
        SurveyEvaluateResult result = SurveyLogicEngine.evaluate(schema, rawAnswers);
        SurveyShareQueryUtils.validateAnswers(schema, result, answer.getAnswers(), rawAnswers,
                updateAnswers.keySet(), fields.keySet());
        Map<String, Object> answers = SurveyAnswerEngine.clean(schema, result, rawAnswers);
        SurveyShareQueryUtils.validateAnswersKept(schema, answer.getAnswers(), answers, updateAnswers);
        SurveyAnswerEngine.fillOptionLabels(schema, answers, answer.getAnswers());
        // 只有新选择的预约时段需要校验是否截止
        optionQuotaService.validateBookingNotExpired(schema, answers, CollUtil.subtractToList(
                SurveySlotKeyUtils.build(schema, answers), SurveySlotKeyUtils.build(schema, answer.getAnswers())));
        // 修改后才显示的随机编号题，补充生成编号
        answerUpdateService.fillRandomNumbers(answer.getSurveyId(), schema, result, answers);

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
    private <T> T executeByQueryCode(String queryCode, BiFunction<SurveyDO, SurveyDO.ShareQuery, T> function) {
        // 查询码由问卷短码与随机串组成
        return executeByQuery(() -> executeByCode(StrUtil.subBefore(queryCode, "_", true),
                survey -> function.apply(survey, validateShareQuery(survey, queryCode))));
    }

    /**
     * 在公开查询会话所属的租户内执行；每次都重新校验查询页没有关闭，且查询密码没有变更
     */
    private <T> T executeByQuerySession(SurveyShareToken session,
                                        BiFunction<SurveyDO, SurveyDO.ShareQuery, T> function) {
        return executeByQuery(() -> executeBySession(session, survey -> {
            // 1. 校验查询页与查询密码
            SurveyDO.ShareQuery shareQuery = validateShareQuery(survey, session.getQueryCode());
            validateAccessFingerprint(session, buildQueryFingerprint(shareQuery),
                    StrUtil.isNotEmpty(shareQuery.getPassword()));
            // 2. 续期后执行
            shareTokenRedisDAO.renew(session.getToken());
            return function.apply(survey, shareQuery);
        }));
    }

    /**
     * 执行公开查询，将问卷链接无效的提示转为查询链接无效
     */
    private static <T> T executeByQuery(Supplier<T> supplier) {
        try {
            return supplier.get();
        } catch (ServiceException e) {
            if (SHARE_CODE_INVALID.getCode().equals(e.getCode())) {
                throw exception(SHARE_QUERY_INVALID);
            }
            throw e;
        }
    }

    /**
     * 校验查询页存在且已开启，匿名问卷不支持公开查询
     */
    @VisibleForTesting
    static SurveyDO.ShareQuery validateShareQuery(SurveyDO survey, String queryCode) {
        SurveyDO.ShareQuery shareQuery = findFirst(survey.getShareQueries(),
                item -> item.getQueryCode().equals(queryCode));
        if (shareQuery == null || Boolean.TRUE.equals(survey.getAnonymous()) || !isShareQueryEnabled(shareQuery)) {
            throw exception(SHARE_QUERY_INVALID);
        }
        return shareQuery;
    }

    /**
     * 构建公开查询的访问设置指纹；查询条件、字段权限每次按最新配置执行，不参与
     */
    private static String buildQueryFingerprint(SurveyDO.ShareQuery shareQuery) {
        return buildAccessFingerprint(shareQuery.getQueryCode(), shareQuery.getPassword());
    }

    /**
     * 判断公开查询已开启，且在有效时间内
     */
    private static boolean isShareQueryEnabled(SurveyDO.ShareQuery shareQuery) {
        LocalDateTime now = LocalDateTime.now();
        return Boolean.TRUE.equals(shareQuery.getEnabled())
                && (shareQuery.getStartTime() == null || !shareQuery.getStartTime().isAfter(now))
                && (shareQuery.getEndTime() == null || shareQuery.getEndTime().isAfter(now));
    }

    /**
     * 校验凭证前登记 1 次尝试，成功后撤销；并发试错时也不会超过上限
     */
    private void beginAttempt(SurveyDO.ShareQuery shareQuery, String ip) {
        if (!shareFailRedisDAO.tryAttempt(SurveyShareFailRedisDAO.SCENE_QUERY, shareQuery.getQueryCode() + ":" + ip,
                QUERY_IP_MAX_FAIL_COUNT, QUERY_IP_LOCK_DURATION)) {
            throw exception(SHARE_RATE_LIMITED);
        }
    }

    /**
     * 凭证校验通过后，归还占用的尝试次数
     */
    private void releaseAttempt(SurveyDO.ShareQuery shareQuery, String ip) {
        shareFailRedisDAO.releaseAttempt(SurveyShareFailRedisDAO.SCENE_QUERY, shareQuery.getQueryCode() + ":" + ip);
    }

    /**
     * 判断查询密码是否正确，未设置密码时直接通过
     */
    private static boolean isPasswordMatched(SurveyDO.ShareQuery shareQuery, String password) {
        return StrUtil.isEmpty(shareQuery.getPassword())
                || SurveyPrivacyUtils.equalsConstantTime(shareQuery.getPassword(), password);
    }

    // ========== 公开统计报表 ==========

    @Override
    public SurveyShareReportRespVO getReport(String code) {
        return executeByReportShare(code, survey -> {
            SurveyVersionDO version = versionService.getVersion(survey.getId(), survey.getVersion());
            SurveyDO.Collect collect = SurveySettingUtils.getCollect(survey);
            return new SurveyShareReportRespVO().setCode(survey.getCode()).setTitle(version.getTitle())
                    .setDescription(version.getDescription())
                    .setAnonymous(answerQueryService.isAnonymousSurvey(survey.getId()))
                    .setHasPassword(StrUtil.isNotEmpty(collect.getReportSharePassword()));
        });
    }

    @Override
    public SurveyShareVerifyRespVO verifyReport(SurveyShareReportVerifyReqVO reqVO, String ip) {
        return executeByReportShare(reqVO.getCode(), survey -> {
            // 1. 校验密码
            validateReportPassword(survey, reqVO.getPassword(), ip);

            // 2. 签发访问凭证
            return createShareToken(new SurveyShareToken().setScene(SurveyShareTokenRedisDAO.SCENE_REPORT)
                    .setTenantId(survey.getTenantId()).setSurveyId(survey.getId()).setCode(survey.getCode())
                    .setAccessFingerprint(buildReportFingerprint(survey)));
        });
    }

    @Override
    public SurveyShareReportDataRespVO getReportData(String shareToken) {
        SurveyShareToken session = validateShareToken(shareToken, SurveyShareTokenRedisDAO.SCENE_REPORT);
        return executeByReportSession(session, survey -> {
            // 1. 统计；隐藏文本题的作答内容，不公开渠道、设备、地域等分布
            SurveyStatisticsReportRespBO report = statisticsService.getPublicReport(survey);
            SurveyPrivacyUtils.hideTexts(report.getQuestions());
            SurveyStatisticsOverviewRespVO overview = report.getOverview();
            overview.setChannels(Collections.emptyList()).setDevices(Collections.emptyList())
                    .setRegions(Collections.emptyList()).setOses(Collections.emptyList())
                    .setBrowsers(Collections.emptyList());

            // 2. 拼接结果
            SurveyVersionDO version = versionService.getVersion(survey.getId(), survey.getVersion());
            return new SurveyShareReportDataRespVO().setTitle(version.getTitle())
                    .setDescription(version.getDescription()).setAnonymous(overview.getAnonymous())
                    .setAnswerCount(overview.getAnswerCount()).setOverview(overview).setTrend(report.getTrends())
                    .setQuestions(report.getQuestions()).setEvaluation(report.getEvaluation());
        });
    }

    /**
     * 校验已开启公开统计报表后，在问卷所属租户内执行；不限制访问模式，内部问卷也可以公开统计
     */
    private <T> T executeByReportShare(String code, Function<SurveyDO, T> function) {
        return executeByCode(code, survey -> {
            validateReportShareEnabled(survey);
            return function.apply(survey);
        });
    }

    /**
     * 在公开统计报表会话所属的租户内执行；每次都重新校验报表没有关闭，且访问密码没有变更
     */
    private <T> T executeByReportSession(SurveyShareToken session, Function<SurveyDO, T> function) {
        return executeBySession(session, survey -> {
            // 1. 校验报表与访问密码
            validateReportShareEnabled(survey);
            validateAccessFingerprint(session, buildReportFingerprint(survey),
                    StrUtil.isNotEmpty(SurveySettingUtils.getCollect(survey).getReportSharePassword()));
            // 2. 续期后执行
            shareTokenRedisDAO.renew(session.getToken());
            return function.apply(survey);
        });
    }

    @VisibleForTesting
    static void validateReportShareEnabled(SurveyDO survey) {
        if (!Boolean.TRUE.equals(SurveySettingUtils.getCollect(survey).getReportShareEnabled())) {
            throw exception(SHARE_REPORT_CLOSED);
        }
    }

    /**
     * 构建公开统计报表的访问设置指纹
     */
    private static String buildReportFingerprint(SurveyDO survey) {
        return buildAccessFingerprint(String.valueOf(survey.getId()),
                SurveySettingUtils.getCollect(survey).getReportSharePassword());
    }

    /**
     * 校验公开统计报表的访问密码，没有设置密码时直接通过
     */
    @VisibleForTesting
    void validateReportPassword(SurveyDO survey, String password, String ip) {
        String reportPassword = SurveySettingUtils.getCollect(survey).getReportSharePassword();
        if (StrUtil.isEmpty(reportPassword)) {
            return;
        }
        // 1. 先登记 1 次尝试，并发试错时也不会超过上限
        String object = survey.getId() + ":" + ip;
        if (!shareFailRedisDAO.tryAttempt(SurveyShareFailRedisDAO.SCENE_REPORT, object, REPORT_IP_MAX_FAIL_COUNT,
                REPORT_IP_LOCK_DURATION)) {
            throw exception(SHARE_RATE_LIMITED);
        }
        // 2. 校验密码
        if (!SurveyPrivacyUtils.equalsConstantTime(reportPassword, password)) {
            throw exception(SHARE_PASSWORD_ERROR);
        }
        // 3. 校验通过，清除失败次数
        shareFailRedisDAO.clearAttempt(SurveyShareFailRedisDAO.SCENE_REPORT, object);
    }

    // ========== 开放数据同步 ==========

    @Override
    public SurveyOpenSyncFieldsRespVO getSyncFields(String code, String apiKey, String ip) {
        return executeBySyncApi(code, apiKey, ip, survey -> {
            // 1. 尚未发布时没有版本，返回空列表
            List<SurveyOpenSyncFieldsRespVO.Field> fields = survey.getVersion() == null ? Collections.emptyList()
                    : convertList(versionService.getMergedQuestionMap(survey.getId()).values(),
                            SurveyShareServiceImpl::buildSyncField);
            // 2. 尚未发布时取草稿的匿名设置，否则与答卷的处理方式一致
            boolean anonymous = survey.getVersion() == null ? Boolean.TRUE.equals(survey.getAnonymous())
                    : answerQueryService.isAnonymousSurvey(survey.getId());
            return new SurveyOpenSyncFieldsRespVO().setSurveyId(survey.getId()).setCode(survey.getCode())
                    .setTitle(versionService.getPublishedTitle(survey)).setVersion(survey.getVersion())
                    .setAnonymous(anonymous).setFields(fields);
        });
    }

    /**
     * 构建题目字段；已删除的选项、行、列在文案中标注
     */
    private static SurveyOpenSyncFieldsRespVO.Field buildSyncField(SurveyMergedQuestionRespBO merged) {
        SurveyQuestionUtils.markRemoved(merged);
        SurveyQuestion question = merged.getQuestion();
        List<SurveyOpenSyncFieldsRespVO.Option> cols = new ArrayList<>();
        SurveyAnswerUtils.getColLabels(question).forEach((key, label) ->
                cols.add(new SurveyOpenSyncFieldsRespVO.Option(key, label)));
        return new SurveyOpenSyncFieldsRespVO.Field().setKey(question.getKey())
                .setTitle(SurveyAnswerUtils.toSingleLineText(question.getTitle()))
                .setType(question.getType()).setRemoved(merged.getRemoved())
                .setOptions(convertList(SurveyAnswerUtils.getOptions(question), option ->
                        new SurveyOpenSyncFieldsRespVO.Option(option.getKey(),
                                SurveyAnswerUtils.toSingleLineText(option.getLabel()))))
                .setRows(convertList(question.getRows(), row -> new SurveyOpenSyncFieldsRespVO.Option(row.getKey(),
                        SurveyAnswerUtils.toSingleLineText(row.getLabel()))))
                .setCols(cols);
    }

    @Override
    public PageResult<SurveyOpenSyncAnswerRespVO> getSyncAnswerPage(SurveyOpenSyncAnswerPageReqVO reqVO,
                                                                    String apiKey, String ip) {
        return executeBySyncApi(reqVO.getCode(), apiKey, ip,
                survey -> answerQueryService.getSyncAnswerPage(survey.getId(), reqVO));
    }

    /**
     * 校验密钥后，在问卷所属租户内执行；密钥由问卷管理员生成，因此草稿、已暂停与内部问卷都可以拉取，回收站中的不可以
     */
    private <T> T executeBySyncApi(String code, String apiKey, String ip, Function<SurveyDO, T> function) {
        return executeByCode(code, survey -> SurveyStatusEnum.ACTIVE_STATUSES.contains(survey.getStatus()), survey -> {
            validateSyncApiKey(survey, apiKey, ip);
            return function.apply(survey);
        });
    }

    /**
     * 校验数据同步 API 已开启且密钥正确；两种情况提示相同，避免试探
     */
    @VisibleForTesting
    void validateSyncApiKey(SurveyDO survey, String apiKey, String ip) {
        // 1. 先登记 1 次尝试，并发试错时也不会超过上限
        String object = survey.getId() + ":" + ip;
        if (!shareFailRedisDAO.tryAttempt(SurveyShareFailRedisDAO.SCENE_SYNC, object, SYNC_IP_MAX_FAIL_COUNT,
                SYNC_IP_LOCK_DURATION)) {
            throw exception(SHARE_RATE_LIMITED);
        }
        // 2. 校验开关与密钥
        SurveyDO.Collect collect = SurveySettingUtils.getCollect(survey);
        if (!Boolean.TRUE.equals(collect.getSyncApiEnabled())
                || !SurveyPrivacyUtils.equalsConstantTime(collect.getSyncApiKey(), apiKey)) {
            throw exception(OPEN_SYNC_API_UNAUTHORIZED);
        }
        // 3. 校验通过，清除失败次数
        shareFailRedisDAO.clearAttempt(SurveyShareFailRedisDAO.SCENE_SYNC, object);
    }

}
