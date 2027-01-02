package cn.iocoder.yudao.module.survey.service.share;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.biz.system.tenant.TenantCommonApi;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.framework.web.config.WebProperties;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyFormRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyOcrRecognizeRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyOpenSyncAnswerPageReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyOpenSyncAnswerRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyOpenSyncFieldsRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareDraftSaveReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareGateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareOcrRecognizeReqVO;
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
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyQuestionStatRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyStatisticsOverviewRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyStatisticsTrendRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyTextStatRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyOptionQuotaDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyRespondentDO;
import cn.iocoder.yudao.module.survey.dal.mysql.answer.SurveyAnswerMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyOptionQuotaMapper;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyAnswerDraftRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyAnswerOpenTimeRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyDrawPoolRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyIpLimitRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyUploadSizeRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.ocr.SurveyOcrRateLimitRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.share.SurveyPreviewCodeRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.share.SurveyShareFailRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.share.SurveyShareTokenRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.share.SurveyShareTokenRedisDAO.SurveyShareToken;
import cn.iocoder.yudao.module.survey.dal.redis.survey.SurveyHttpOptionRedisDAO;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerAuditStatusEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyDraftSourceEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyCollectStateEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyIpLimitPeriodEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentSourceEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.framework.ai.core.SurveyAiClient;
import cn.iocoder.yudao.module.survey.framework.config.SurveyProperties;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyAxis;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyHttpOptionConfig;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlotKeyUtils;
import cn.iocoder.yudao.module.survey.framework.ocr.config.SurveyOcrAutoConfiguration;
import cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerQueryServiceImpl;
import cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerUpdateServiceImpl;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyMergedQuestionRespBO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveySubmitReqBO;
import cn.iocoder.yudao.module.survey.service.group.SurveyGroupService;
import cn.iocoder.yudao.module.survey.service.ocr.SurveyOcrServiceImpl;
import cn.iocoder.yudao.module.survey.service.sensitiveword.SurveySensitiveWordService;
import cn.iocoder.yudao.module.survey.service.statistics.SurveyStatisticsService;
import cn.iocoder.yudao.module.survey.service.statistics.bo.SurveyStatisticsReportRespBO;
import cn.iocoder.yudao.module.survey.service.survey.SurveyOptionQuotaServiceImpl;
import cn.iocoder.yudao.module.survey.service.survey.SurveyOptionSourceServiceImpl;
import cn.iocoder.yudao.module.survey.service.survey.SurveyPermissionService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyRespondentService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyServiceImpl;
import cn.iocoder.yudao.module.survey.service.survey.SurveyTestData;
import cn.iocoder.yudao.module.survey.service.survey.SurveyVersionService;
import cn.iocoder.yudao.module.survey.service.template.SurveyTemplateService;
import cn.iocoder.yudao.module.survey.service.webhook.SurveyWebhookLogService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dict.DictDataApi;
import cn.iocoder.yudao.module.system.api.mail.MailSendApi;
import cn.iocoder.yudao.module.system.api.sms.SmsCodeApi;
import cn.iocoder.yudao.module.system.api.social.SocialClientApi;
import cn.iocoder.yudao.module.system.api.social.SocialUserApi;
import cn.iocoder.yudao.module.system.api.social.dto.SocialUserRespDTO;
import cn.iocoder.yudao.module.system.api.social.dto.SocialWxJsapiSignatureRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.enums.social.SocialTypeEnum;
import com.anji.captcha.model.common.CaptchaTypeEnum;
import com.anji.captcha.model.common.ResponseModel;
import com.anji.captcha.service.CaptchaService;
import com.github.yulichang.autoconfigure.MybatisPlusJoinAutoConfiguration;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.dal.redis.RedisKeyConstants.PREVIEW_CODE;
import static cn.iocoder.yudao.module.survey.dal.redis.RedisKeyConstants.SHARE_FAIL;
import static cn.iocoder.yudao.module.survey.dal.redis.RedisKeyConstants.SHARE_TOKEN;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.survey.service.answer.SurveySubmitTestData.*;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.OTHER_TENANT_ID;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.OWNER_ID;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.TENANT_ID;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.buildDictData;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link SurveyShareServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({SurveyShareServiceImpl.class, SurveyServiceImpl.class, SurveyAnswerQueryServiceImpl.class,
        SurveyAnswerUpdateServiceImpl.class, SurveyOptionQuotaServiceImpl.class, SurveyShareFailRedisDAO.class,
        SurveyIpLimitRedisDAO.class, SurveyAnswerDraftRedisDAO.class, SurveyAnswerOpenTimeRedisDAO.class, SurveyDrawPoolRedisDAO.class,
        SurveyUploadSizeRedisDAO.class, SurveyPreviewCodeRedisDAO.class,
        SurveyShareTokenRedisDAO.class, SurveyProperties.class, SurveyTestData.TenantConfiguration.class,
        SurveyOptionSourceServiceImpl.class, SurveyOcrServiceImpl.class, SurveyOcrRateLimitRedisDAO.class,
        SurveyOcrAutoConfiguration.class})
@ImportAutoConfiguration(MybatisPlusJoinAutoConfiguration.class) // 基类未引入，连表查询按返回类型映射时需要
@MockitoBean(types = {SurveyWebhookLogService.class, SurveyGroupService.class, SurveyTemplateService.class,
        SurveySensitiveWordService.class, SurveyAiClient.class, AdminUserApi.class,
        DeptApi.class, FileApi.class, MailSendApi.class, SmsCodeApi.class, WebProperties.class,
        SurveyHttpOptionRedisDAO.class})
@TestPropertySource(properties = {"spring.servlet.multipart.max-file-size=16MB", "yudao.survey.ocr.client=mock"})
public class SurveyShareServiceImplTest extends BaseDbAndRedisUnitTest {

    /**
     * 历史版本号
     */
    private static final Integer OLD_VERSION = 999;
    /**
     * 数据同步 API 的密钥
     */
    private static final String SYNC_API_KEY = "0123456789abcdef0123456789abcdef";
    /**
     * 公开统计报表的访问密码
     */
    private static final String REPORT_PASSWORD = "report-pwd";
    /**
     * 普通浏览器的 UA
     */
    private static final String USER_AGENT = "Mozilla/5.0 Chrome/120.0.0.0 Safari/537.36";
    /**
     * 微信内置浏览器的 UA
     */
    private static final String WECHAT_USER_AGENT = "Mozilla/5.0 Mobile/15E148 MicroMessenger/8.0.49 NetType/WIFI";
    /**
     * 微信授权的回调地址
     */
    private static final String REDIRECT_URI = "https://www.iocoder.cn/survey/share/demo?c=wechat";

    @Resource
    private SurveyShareServiceImpl shareService;
    @MockitoSpyBean
    private SurveyAnswerUpdateServiceImpl answerUpdateService;

    @Resource
    private SurveyMapper surveyMapper;
    @Resource
    private SurveyAnswerMapper answerMapper;
    @Resource
    private SurveyIpLimitRedisDAO ipLimitRedisDAO;
    @Resource
    private SurveyAnswerOpenTimeRedisDAO answerOpenTimeRedisDAO;
    @Resource
    private SurveyOptionQuotaMapper optionQuotaMapper;
    @Resource
    private SurveyShareTokenRedisDAO shareTokenRedisDAO;
    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @MockitoBean
    private DictDataApi dictDataApi;
    @MockitoBean
    private SurveyPermissionService permissionService;
    @MockitoBean
    private SurveyVersionService versionService;
    @MockitoBean
    private SurveyRespondentService respondentService;
    @MockitoBean
    private SurveyStatisticsService statisticsService;
    @MockitoBean
    private TenantCommonApi tenantCommonApi;
    @MockitoBean
    private CaptchaService captchaService;
    @MockitoBean
    private SocialClientApi socialClientApi;
    @MockitoBean
    private SocialUserApi socialUserApi;

    /**
     * 查询线上版本时的租户编号
     */
    private final AtomicReference<Long> tenantId = new AtomicReference<>();
    private final String ip = randomIp();
    private final String deviceId = IdUtil.fastSimpleUUID();

    /**
     * 公开查询所在的问卷、名额与答卷；由 {@link #createShareQuery()} 准备
     */
    private SurveyDO querySurvey;
    private SurveyOptionQuotaDO quotaA;
    private SurveyOptionQuotaDO quotaB;
    private SurveyAnswerDO queryAnswer;
    private String queryCode;

    @BeforeEach
    public void setUp() {
        when(versionService.getSchema(any(), any())).thenAnswer(invocation -> {
            tenantId.set(TenantContextHolder.getTenantId());
            return buildSchema();
        });
        // 提交答卷、上传附件由 SurveyAnswerUpdateServiceImplTest 单独验证
        doReturn(null).when(answerUpdateService).submit(any());
        doReturn(null).when(answerUpdateService).uploadFile(any(), any(), any(), any());
    }

    @AfterEach
    public void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    public void testGetSurvey_success() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));

        // 调用：请求没有租户上下文
        SurveyShareRespVO respVO = shareService.getSurvey(survey.getCode(), null, ip, deviceId);
        // 断言
        assertEquals(SurveyCollectStateEnum.OPEN.getState(), respVO.getState());
        assertEquals(SurveyAccessModeEnum.PUBLIC.getMode(), respVO.getAccessMode());
        assertNull(respVO.getSurveyId());
        assertFalse(respVO.getDeviceLimited());
        assertEquals(OTHER_TENANT_ID, tenantId.get());
        assertNull(TenantContextHolder.getTenantId());
    }

    @Test
    public void testGetSurvey_captcha() {
        // mock 数据
        SurveyDO enabled = createSurvey(buildSurvey(new SurveyDO.Collect().setCaptchaEnabled(true)));
        SurveyDO disabled = createSurvey(buildSurvey(new SurveyDO.Collect()));

        // 调用，并断言：只取决于问卷自身的开关
        assertTrue(shareService.getSurvey(enabled.getCode(), null, ip, deviceId).getCaptcha());
        assertFalse(shareService.getSurvey(disabled.getCode(), null, ip, deviceId).getCaptcha());
    }

    @Test
    public void testGetSurvey_captchaAfterCount() {
        // mock 数据：同一 IP 提交 1 次后才需要滑块验证
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setCaptchaEnabled(true).setCaptchaAfterCount(1)));

        // 调用，并断言：没有提交过
        assertFalse(shareService.getSurvey(survey.getCode(), null, ip, deviceId).getCaptcha());

        // mock 数据
        TenantUtils.execute(OTHER_TENANT_ID, () -> {
            answerMapper.insert(buildAnswer(survey.getId(), "q_radio", choice("a")).setUserIp(ip));
        });

        // 调用，并断言：已达到触发次数，其它 IP 不受影响
        assertTrue(shareService.getSurvey(survey.getCode(), null, ip, deviceId).getCaptcha());
        assertFalse(shareService.getSurvey(survey.getCode(), null, randomIp(), deviceId).getCaptcha());
    }

    @Test
    public void testGetSurvey_deviceLimited() {
        // mock 数据：单设备限 1 次，且已提交 1 次
        Integer period = SurveyIpLimitPeriodEnum.TOTAL.getPeriod();
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setDeviceLimitPeriod(period).setDeviceLimitCount(1)));
        ipLimitRedisDAO.tryAcquire(SurveyIpLimitRedisDAO.formatDeviceKey(survey.getId(), period, null, deviceId),
                1, Duration.ofMinutes(1), () -> 0L);

        // 调用，并断言
        assertTrue(shareService.getSurvey(survey.getCode(), null, ip, deviceId).getDeviceLimited());
        assertFalse(shareService.getSurvey(survey.getCode(), null, ip, IdUtil.fastSimpleUUID()).getDeviceLimited());
    }

    @Test
    public void testGetSurvey_codeInvalid() {
        // mock 数据
        SurveyDO draft = createSurvey(buildSurvey(new SurveyDO.Collect())
                .setStatus(SurveyStatusEnum.DRAFT.getStatus()).setVersion(null));
        SurveyDO deleted = createSurvey(buildSurvey(new SurveyDO.Collect()));
        TenantUtils.execute(OTHER_TENANT_ID, () -> {
            surveyMapper.deleteById(deleted.getId());
        });

        SurveyDO recycled = createSurvey(buildSurvey(new SurveyDO.Collect())
                .setStatus(SurveyStatusEnum.RECYCLED.getStatus()));

        // 调用，并断言异常：不存在、草稿、已删除、在回收站中
        assertServiceException(() -> shareService.getSurvey("notExists", null, ip, deviceId), SHARE_CODE_INVALID);
        assertServiceException(() -> shareService.getSurvey(draft.getCode(), null, ip, deviceId), SHARE_CODE_INVALID);
        assertServiceException(() -> shareService.getSurvey(deleted.getCode(), null, ip, deviceId), SHARE_CODE_INVALID);
        assertServiceException(() -> shareService.getSurvey(recycled.getCode(), null, ip, deviceId), SHARE_CODE_INVALID);

        // mock 数据：租户停用
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        doThrow(new ServiceException(1, "租户已停用")).when(tenantCommonApi).validateTenant(eq(OTHER_TENANT_ID));

        // 调用，并断言异常
        assertServiceException(() -> shareService.getSurvey(survey.getCode(), null, ip, deviceId), SHARE_CODE_INVALID);
    }

    @Test
    public void testGetSurvey_internal() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect())
                .setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode()));

        // 调用
        SurveyShareRespVO respVO = shareService.getSurvey(survey.getCode(), null, ip, deviceId);
        // 断言
        assertEquals(SurveyCollectStateEnum.NEED_LOGIN.getState(), respVO.getState());
        assertEquals(survey.getId(), respVO.getSurveyId());
        assertFalse(respVO.getDeviceLimited());

        // 调用，并断言异常：不能绕过登录
        assertServiceException(() -> shareService.verifySurvey(buildGateReqVO(survey), null, ip, USER_AGENT), SHARE_CODE_INVALID);
    }

    @Test
    public void testWechatOnly() {
        // mock 数据：仅微信内可填，不需要授权
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setWechatOnly(true).setWechatShareTitle("邀请填写")));

        // 调用，并断言：非微信也能获得状态，用于引导扫码
        SurveyShareRespVO respVO = shareService.getSurvey(survey.getCode(), null, ip, deviceId);
        assertEquals(SurveyCollectStateEnum.OPEN.getState(), respVO.getState());
        assertTrue(respVO.getWechatOnly());
        assertFalse(respVO.getWechatAuthEnabled());
        assertEquals("邀请填写", respVO.getWechatShareTitle());

        // 调用，并断言异常：非微信不能换取凭证
        assertServiceException(() -> shareService.verifySurvey(buildGateReqVO(survey), null, ip, USER_AGENT), SURVEY_WECHAT_ONLY);
        assertServiceException(() -> shareService.verifySurvey(buildGateReqVO(survey), null, ip, null), SURVEY_WECHAT_ONLY);

        // 调用，并断言：微信内可以填写
        String shareToken = shareService.verifySurvey(buildGateReqVO(survey), null, ip, WECHAT_USER_AGENT).getShareToken();
        assertEquals(VERSION, shareService.getForm(shareToken, WECHAT_USER_AGENT, deviceId).getVersion());
        shareService.submit(shareToken, new SurveyShareSubmitReqVO(), ip, WECHAT_USER_AGENT, deviceId);

        // 调用，并断言异常：已有凭证时，非微信同样不能打开与提交
        assertServiceException(() -> shareService.getForm(shareToken, USER_AGENT, deviceId), SURVEY_WECHAT_ONLY);
        assertServiceException(() -> shareService.submit(shareToken, new SurveyShareSubmitReqVO(), ip, USER_AGENT, deviceId),
                SURVEY_WECHAT_ONLY);
        // 断言：只提交了微信内的一次
        verify(answerUpdateService, times(1)).submit(any());
    }

    @Test
    public void testGetWechatAuthUrl() {
        // mock 数据
        SurveyDO survey = createSurvey(buildWechatSurvey());
        SurveyDO wechatOnly = createSurvey(buildSurvey(new SurveyDO.Collect().setWechatOnly(true)));
        SurveyDO internal = createSurvey(buildWechatSurvey().setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode()));

        // 调用，并断言异常：公众号未配置
        assertServiceException(() -> shareService.getWechatAuthUrl(survey.getCode(), REDIRECT_URI), SURVEY_WECHAT_NOT_CONFIGURED);

        // mock 方法
        mockWechatMp();
        AtomicReference<Long> authTenantId = new AtomicReference<>();
        when(socialClientApi.getAuthorizeUrl(eq(SocialTypeEnum.WECHAT_MP.getType()), eq(UserTypeEnum.MEMBER.getValue()),
                eq(REDIRECT_URI))).thenAnswer(invocation -> {
            authTenantId.set(TenantContextHolder.getTenantId());
            return "https://open.weixin.qq.com/connect/oauth2/authorize";
        });

        // 调用，并断言：使用问卷所属租户的公众号
        assertEquals("https://open.weixin.qq.com/connect/oauth2/authorize",
                shareService.getWechatAuthUrl(survey.getCode(), REDIRECT_URI));
        assertEquals(OTHER_TENANT_ID, authTenantId.get());

        // 调用，并断言异常：回调地址不合法
        for (String redirectUri : Arrays.asList("javascript:alert(1)", "//www.iocoder.cn", "/survey", "ftp://www.iocoder.cn", "")) {
            assertServiceException(() -> shareService.getWechatAuthUrl(survey.getCode(), redirectUri), SURVEY_WECHAT_URL_INVALID);
        }

        // 调用，并断言异常：问卷不存在、没有开启微信授权、内部问卷
        for (String code : Arrays.asList("notExists", wechatOnly.getCode(), internal.getCode())) {
            assertServiceException(() -> shareService.getWechatAuthUrl(code, REDIRECT_URI), SHARE_CODE_INVALID);
        }
    }

    @Test
    public void testVerifyWechat() {
        // mock 数据：同时开启密码与微信授权
        SurveyDO survey = createSurvey(buildWechatSurvey().setAccessMode(SurveyAccessModeEnum.PASSWORD.getMode()));
        // mock 方法
        mockWechatMp();
        mockSocialUser("openid", "芋艿");

        // 调用，并断言异常：非微信
        assertServiceException(() -> shareService.verifyWechat(buildWechatVerifyReqVO(survey), USER_AGENT), SURVEY_WECHAT_ONLY);

        // 调用：微信授权
        String wechatToken = verifyWechat(survey);
        // 断言：凭证绑定微信身份，但不能绕过密码直接填写
        assertEquals("openid", getSession(wechatToken).getWechatOpenid());
        assertEquals("芋艿", getSession(wechatToken).getWechatNickname());
        assertServiceException(() -> shareService.getForm(wechatToken, WECHAT_USER_AGENT, deviceId), SHARE_TOKEN_INVALID);

        // 调用，并断言异常：没有微信授权；密码错误后，微信授权仍然有效
        SurveyShareGateReqVO reqVO = buildGateReqVO(survey).setPassword("123456");
        assertServiceException(() -> shareService.verifySurvey(reqVO, null, ip, WECHAT_USER_AGENT), SURVEY_WECHAT_AUTH_REQUIRED);
        assertServiceException(() -> shareService.verifySurvey(buildGateReqVO(survey).setPassword("654321"), wechatToken, ip,
                WECHAT_USER_AGENT), SHARE_PASSWORD_ERROR);

        // 调用：校验密码，再提交
        String shareToken = shareService.verifySurvey(reqVO, wechatToken, ip, WECHAT_USER_AGENT).getShareToken();
        assertEquals(VERSION, shareService.getForm(shareToken, WECHAT_USER_AGENT, deviceId).getVersion());
        shareService.submit(shareToken, new SurveyShareSubmitReqVO(), ip, WECHAT_USER_AGENT, deviceId);
        // 断言
        ArgumentCaptor<SurveySubmitReqBO> captor = ArgumentCaptor.forClass(SurveySubmitReqBO.class);
        verify(answerUpdateService).submit(captor.capture());
        assertEquals("openid", captor.getValue().getWechatOpenid());
        assertEquals("芋艿", captor.getValue().getWechatNickname());
    }

    @Test
    public void testVerifyWechat_viewCount() {
        // mock 数据
        SurveyDO survey = createSurvey(buildWechatSurvey());
        // mock 方法
        mockWechatMp();
        mockSocialUser("openid", "芋艿");

        // 调用：授权前后各打开一次
        shareService.getSurvey(survey.getCode(), null, ip, deviceId);
        verifyWechat(survey);
        shareService.getSurvey(survey.getCode(), null, ip, deviceId);
        // 断言：只累计 1 次
        TenantUtils.execute(OTHER_TENANT_ID, () -> {
            assertEquals(survey.getViewCount() + 1, surveyMapper.selectById(survey.getId()).getViewCount());
        });
    }

    @Test
    public void testVerifyWechat_openidEmpty() {
        // mock 数据
        SurveyDO survey = createSurvey(buildWechatSurvey());
        // mock 方法
        mockWechatMp();

        // 调用，并断言异常：没有返回用户、没有 openid
        assertServiceException(() -> verifyWechat(survey), SURVEY_WECHAT_AUTH_REQUIRED);
        mockSocialUser("", "芋艿");
        assertServiceException(() -> verifyWechat(survey), SURVEY_WECHAT_AUTH_REQUIRED);
    }

    @Test
    public void testVerifyWechat_anonymous() {
        // mock 数据：匿名问卷
        SurveyDO survey = createSurvey(buildWechatSurvey().setAnonymous(true));
        // mock 方法
        mockWechatMp();
        mockSocialUser("openid", "芋艿");

        // 调用
        SurveyShareToken session = getSession(verifyWechat(survey));
        // 断言：只保留用于限次的 openid，不保存昵称
        assertEquals("openid", session.getWechatOpenid());
        assertNull(session.getWechatNickname());

        // mock 数据：草稿改为实名，但还没有发布
        updateSurvey(new SurveyDO().setId(survey.getId()).setAnonymous(false));

        // 调用，并断言：仍以已发布的匿名版本为准
        assertNull(getSession(verifyWechat(survey)).getWechatNickname());
    }

    @Test
    public void testWechatAuth_unbound() {
        // mock 数据：签发凭证之后，才开启微信授权
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        String shareToken = verifySurvey(survey, null);
        updateSurvey(new SurveyDO().setId(survey.getId()).setCollect(new SurveyDO.Collect().setWechatAuthEnabled(true)));

        // 调用，并断言异常：没有绑定微信身份，不能打开、提交与上传
        assertServiceException(() -> shareService.getForm(shareToken, WECHAT_USER_AGENT, deviceId), SURVEY_WECHAT_AUTH_REQUIRED);
        assertServiceException(() -> shareService.submit(shareToken, new SurveyShareSubmitReqVO(), ip, WECHAT_USER_AGENT, deviceId),
                SURVEY_WECHAT_AUTH_REQUIRED);
        assertServiceException(() -> shareService.uploadFile(shareToken, new SurveyShareUploadReqVO(), ip), SURVEY_WECHAT_AUTH_REQUIRED);
        verify(answerUpdateService, never()).submit(any());
    }

    @Test
    public void testWechatAuth_otherSurvey() {
        // mock 数据
        SurveyDO survey = createSurvey(buildWechatSurvey());
        SurveyDO otherSurvey = createSurvey(buildWechatSurvey());
        // mock 方法
        mockWechatMp();
        mockSocialUser("openid", "芋艿");
        // 准备参数
        String otherToken = verifyWechat(otherSurvey);

        // 调用，并断言异常：其它问卷的微信授权不能使用
        assertServiceException(() -> shareService.verifySurvey(buildGateReqVO(survey), otherToken, ip, WECHAT_USER_AGENT),
                SURVEY_WECHAT_AUTH_REQUIRED);
    }

    @Test
    public void testGetForm_wechatLimited() {
        // mock 数据：单微信号限 1 次
        Integer period = SurveyIpLimitPeriodEnum.TOTAL.getPeriod();
        SurveyDO survey = buildWechatSurvey();
        survey.getCollect().setWechatLimitPeriod(period).setWechatLimitCount(1);
        createSurvey(survey);
        // mock 方法
        mockWechatMp();
        mockSocialUser("openid", "芋艿");
        // 准备参数
        String shareToken = shareService.verifySurvey(buildGateReqVO(survey), verifyWechat(survey), ip, WECHAT_USER_AGENT)
                .getShareToken();

        // 调用，并断言：没有提交过
        assertEquals(VERSION, shareService.getForm(shareToken, WECHAT_USER_AGENT, deviceId).getVersion());

        // mock 数据：已提交 1 次
        ipLimitRedisDAO.tryAcquire(SurveyIpLimitRedisDAO.formatWechatKey(survey.getId(), period, null, "openid"),
                1, Duration.ofMinutes(1), () -> 0L);

        // 调用，并断言异常
        assertServiceException(() -> shareService.getForm(shareToken, WECHAT_USER_AGENT, deviceId), SURVEY_WECHAT_LIMIT_EXCEEDED);
    }

    @Test
    public void testGetWechatJsapiSignature() {
        // mock 数据：分享卡片不要求开启微信授权
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        SurveyDO internal = createSurvey(buildSurvey(new SurveyDO.Collect())
                .setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode()));
        // mock 方法
        when(socialClientApi.createWxMpJsapiSignature(eq(UserTypeEnum.MEMBER.getValue()), eq(REDIRECT_URI)))
                .thenReturn(new SocialWxJsapiSignatureRespDTO().setAppId("wx123").setTimestamp(1798761600L)
                        .setNonceStr("nonce").setSignature("signature"));

        // 调用：去掉 # 及其后面部分
        SurveyShareWechatJsapiRespVO respVO = shareService.getWechatJsapiSignature(survey.getCode(), REDIRECT_URI + "#top");
        // 断言
        assertEquals("wx123", respVO.getAppId());
        assertEquals(1798761600L, respVO.getTimestamp());
        assertEquals("nonce", respVO.getNonceStr());
        assertEquals("signature", respVO.getSignature());

        // 调用，并断言异常：内部问卷、页面地址不合法
        assertServiceException(() -> shareService.getWechatJsapiSignature(internal.getCode(), REDIRECT_URI), SHARE_CODE_INVALID);
        assertServiceException(() -> shareService.getWechatJsapiSignature(survey.getCode(), "javascript:alert(1)"),
                SURVEY_WECHAT_URL_INVALID);

        // mock 方法：公众号未配置
        when(socialClientApi.createWxMpJsapiSignature(any(), any())).thenThrow(new IllegalStateException("invalid appid"));

        // 调用，并断言异常：统一提示，由前端降级
        assertServiceException(() -> shareService.getWechatJsapiSignature(survey.getCode(), REDIRECT_URI),
                SURVEY_WECHAT_NOT_CONFIGURED);
    }

    @Test
    public void testChannel_disabled() {
        // mock 数据：使用密码访问，用于验证渠道先于门禁校验
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setPassword("123456"))
                .setAccessMode(SurveyAccessModeEnum.PASSWORD.getMode())
                .setChannels(Collections.singletonList(buildChannel("wechat", true))));
        // 准备参数：渠道停用前签发的凭证
        String shareToken = shareService.verifySurvey(buildGateReqVO(survey).setPassword("123456")
                .setChannelCode("wechat"), null, ip, USER_AGENT).getShareToken();
        String otherToken = verifySurvey(survey, "123456");

        // mock 数据：渠道 wechat 已停用
        updateSurvey(new SurveyDO().setId(survey.getId())
                .setChannels(Collections.singletonList(buildChannel("wechat", false))));

        // 调用，并断言异常
        assertServiceException(() -> shareService.getSurvey(survey.getCode(), "wechat", ip, deviceId), SHARE_CHANNEL_DISABLED);
        assertServiceException(() -> shareService.verifySurvey(buildGateReqVO(survey).setChannelCode("wechat"), null, ip, USER_AGENT),
                SHARE_CHANNEL_DISABLED);
        assertServiceException(() -> shareService.getForm(shareToken, USER_AGENT, deviceId), SHARE_CHANNEL_DISABLED);
        assertServiceException(() -> shareService.getQuota(shareToken), SHARE_CHANNEL_DISABLED);
        assertServiceException(() -> shareService.uploadFile(shareToken, new SurveyShareUploadReqVO(), ip), SHARE_CHANNEL_DISABLED);
        assertServiceException(() -> shareService.sendSmsCode(shareToken, buildSmsCodeSendReqVO(), ip), SHARE_CHANNEL_DISABLED);
        assertServiceException(() -> shareService.saveDraft(shareToken, buildDraftReqVO()), SHARE_CHANNEL_DISABLED);
        assertServiceException(() -> shareService.deleteDraft(shareToken), SHARE_CHANNEL_DISABLED);
        // 断言：没有累计浏览数
        assertEquals(0, TenantUtils.execute(OTHER_TENANT_ID, () -> surveyMapper.selectById(survey.getId())).getViewCount());

        // 调用，并断言：没有携带渠道码的凭证不受影响
        assertEquals(VERSION, shareService.getForm(otherToken, USER_AGENT, deviceId).getVersion());
    }

    @Test
    public void testChannel_enabled() {
        // mock 数据：wechat 已停用，weibo 已启用，email 没有设置过启用状态
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()).setChannels(Arrays.asList(
                buildChannel("wechat", false), buildChannel("weibo", true), buildChannel("email", null))));

        // 调用，并断言：没有渠道码、已启用、没有设置过、没有配置过的渠道码都可以填写
        for (String channelCode : Arrays.asList(null, "", "weibo", "email", "unknown")) {
            assertEquals(SurveyCollectStateEnum.OPEN.getState(),
                    shareService.getSurvey(survey.getCode(), channelCode, ip, deviceId).getState());
            String shareToken = shareService.verifySurvey(
                    buildGateReqVO(survey).setChannelCode(channelCode), null, ip, USER_AGENT).getShareToken();
            assertEquals(VERSION, shareService.getForm(shareToken, USER_AGENT, deviceId).getVersion());
        }
    }

    @Test
    public void testVerifySurvey_public() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));

        // 调用：请求没有租户上下文
        SurveyShareVerifyRespVO respVO = shareService.verifySurvey(buildGateReqVO(survey), null, ip, USER_AGENT);
        // 断言：没有门禁同样签发凭证，24 小时内有效
        String key = String.format(SHARE_TOKEN, respVO.getShareToken());
        assertEquals(24 * 60 * 60, respVO.getExpiresIn());
        Long expire = stringRedisTemplate.getExpire(key);
        assertTrue(expire > respVO.getExpiresIn() - 60 && expire <= respVO.getExpiresIn(), String.valueOf(expire));
        assertNull(TenantContextHolder.getTenantId());

        // 调用
        SurveyFormRespVO formRespVO = shareService.getForm(respVO.getShareToken(), USER_AGENT, deviceId);
        // 断言：在问卷所属租户内执行，不含计分规则
        assertNull(formRespVO.getSchema().getEvaluation());
        assertEquals(VERSION, formRespVO.getVersion());
        assertEquals(10, formRespVO.getMaxUploadMb());
        assertEquals(OTHER_TENANT_ID, tenantId.get());
    }

    @Test
    public void testVerifySurvey_password() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()
                .setPassword("123456"))
                .setAccessMode(SurveyAccessModeEnum.PASSWORD.getMode()));
        SurveyShareGateReqVO reqVO = buildGateReqVO(survey);

        // 调用，并断言异常
        reqVO.setPassword("000000");
        assertServiceException(() -> shareService.verifySurvey(reqVO, null, ip, USER_AGENT), SHARE_PASSWORD_ERROR);

        // 调用：密码正确
        reqVO.setPassword("123456");
        String shareToken = shareService.verifySurvey(reqVO, null, ip, USER_AGENT).getShareToken();
        // 断言：会话中没有明文密码
        assertFalse(stringRedisTemplate.opsForValue().get(String.format(SHARE_TOKEN, shareToken)).contains("123456"));

        // 调用，并断言异常：连续错误后锁定，此时正确的密码也不放行
        reqVO.setPassword("000000");
        for (int i = 0; i < 9; i++) {
            assertServiceException(() -> shareService.verifySurvey(reqVO, null, ip, USER_AGENT), SHARE_PASSWORD_ERROR);
        }
        reqVO.setPassword("123456");
        assertServiceException(() -> shareService.verifySurvey(reqVO, null, ip, USER_AGENT), SHARE_RATE_LIMITED);
        // 断言：已签发的凭证不受影响
        assertEquals(VERSION, shareService.getForm(shareToken, USER_AGENT, deviceId).getVersion());
    }

    @Test
    public void testVerifySurvey_whitelist() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect())
                .setAccessMode(SurveyAccessModeEnum.WHITELIST.getMode()).setPerRespondentLimit(1));
        // mock 方法
        SurveyRespondentDO respondent = mockRespondent(survey, 1L, "1001");
        mockRespondent(survey, 2L, "1002").setSource(SurveyRespondentSourceEnum.AUTO.getSource());

        // 调用，并断言异常：未携带凭证、不在名单、已移出名单，提示相同
        for (String extKey : Arrays.asList(null, "1003", "1002")) {
            assertServiceException(() -> shareService.verifySurvey(buildGateReqVO(survey).setExtKey(extKey), null, ip, USER_AGENT),
                    SHARE_IDENTITY_INVALID);
        }

        // 调用，并断言：手工填写凭证时去除首尾空格
        assertEquals(VERSION, shareService.getForm(verifyRespondent(survey, " 1001 "), USER_AGENT, deviceId).getVersion());

        // 调用，并断言：专属链接中的凭证优先
        String shareToken = shareService.verifySurvey(buildGateReqVO(survey).setExtKey("1003").setK("1001"), null, ip, USER_AGENT)
                .getShareToken();
        assertEquals(VERSION, shareService.getForm(shareToken, USER_AGENT, deviceId).getVersion());

        // 调用，并断言异常：已达限填次数
        respondent.setSubmitCount(1);
        assertServiceException(() -> shareService.getForm(shareToken, USER_AGENT, deviceId), SHARE_LIMIT_EXCEEDED);
    }

    @Test
    public void testShareToken_invalid() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        String expiredToken = verifySurvey(survey, null);
        stringRedisTemplate.delete(String.format(SHARE_TOKEN, expiredToken));

        // 调用，并断言异常：未携带、不存在、已过期
        for (String shareToken : Arrays.asList(null, "", "notExists", expiredToken)) {
            assertServiceException(() -> shareService.getForm(shareToken, USER_AGENT, deviceId), SHARE_TOKEN_INVALID);
            assertServiceException(() -> shareService.getQuota(shareToken), SHARE_TOKEN_INVALID);
            assertServiceException(() -> shareService.uploadFile(shareToken, new SurveyShareUploadReqVO(), ip), SHARE_TOKEN_INVALID);
            assertServiceException(() -> shareService.sendSmsCode(shareToken, buildSmsCodeSendReqVO(), ip), SHARE_TOKEN_INVALID);
            assertServiceException(() -> shareService.submit(shareToken, new SurveyShareSubmitReqVO(), ip, "agent", deviceId),
                    SHARE_TOKEN_INVALID);
            assertServiceException(() -> shareService.saveDraft(shareToken, buildDraftReqVO()), SHARE_TOKEN_INVALID);
            assertServiceException(() -> shareService.deleteDraft(shareToken), SHARE_TOKEN_INVALID);
            assertServiceException(() -> shareService.getQueryAnswerList(shareToken, buildQueryReqVO("芋艿"), ip),
                    SHARE_TOKEN_INVALID);
            assertServiceException(() -> shareService.getReportData(shareToken), SHARE_TOKEN_INVALID);
        }
    }

    @Test
    public void testShareToken_sceneIsolated() {
        // mock 数据：同一问卷同时开启了公开填报、公开查询与公开统计报表
        createShareQuery();
        TenantUtils.execute(TENANT_ID, () -> {
            surveyMapper.updateById(new SurveyDO().setId(querySurvey.getId())
                    .setCollect(new SurveyDO.Collect().setReportShareEnabled(true)));
        });
        String fillToken = verifySurvey(querySurvey, null);
        String queryToken = verifyQuery();
        String reportToken = verifyReport(querySurvey, null);

        // 调用，并断言异常：其它场景的凭证不能填报
        for (String shareToken : Arrays.asList(queryToken, reportToken)) {
            assertServiceException(() -> shareService.getForm(shareToken, USER_AGENT, deviceId), SHARE_TOKEN_INVALID);
            assertServiceException(() -> shareService.submit(shareToken, new SurveyShareSubmitReqVO(), ip, "agent", deviceId),
                    SHARE_TOKEN_INVALID);
        }

        // 调用，并断言异常：其它场景的凭证不能查询、修改答卷
        for (String shareToken : Arrays.asList(fillToken, reportToken)) {
            assertServiceException(() -> shareService.getQueryAnswerList(shareToken, buildQueryReqVO("芋艿"), ip),
                    SHARE_TOKEN_INVALID);
            assertServiceException(() -> shareService.getQueryAnswer(shareToken, buildAnswerReqVO(queryAnswer.getId()), ip),
                    SHARE_TOKEN_INVALID);
            assertServiceException(() -> shareService.updateQueryAnswer(shareToken, buildUpdateReqVO("q_radio", choice("a")), ip),
                    SHARE_TOKEN_INVALID);
        }

        // 调用，并断言异常：其它场景的凭证不能查看报表
        for (String shareToken : Arrays.asList(fillToken, queryToken)) {
            assertServiceException(() -> shareService.getReportData(shareToken), SHARE_TOKEN_INVALID);
        }
        // 断言：没有查询统计数据
        verify(statisticsService, never()).getPublicReport(any());

        // 调用，并断言：各自场景可以正常使用
        assertEquals(VERSION, shareService.getForm(fillToken, USER_AGENT, deviceId).getVersion());
        assertEquals(1, shareService.getQueryAnswerList(queryToken, buildQueryReqVO("芋艿"), ip).size());
        when(statisticsService.getPublicReport(any())).thenAnswer(invocation -> buildReport());
        assertEquals(5L, shareService.getReportData(reportToken).getAnswerCount());
    }

    @Test
    public void testShareToken_renew() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setReportShareEnabled(true)));
        createShareQuery();
        String fillToken = verifySurvey(survey, null);
        String queryToken = verifyQuery();
        String reportToken = verifyReport(survey, null);
        // mock 方法
        doNothing().when(answerUpdateService).sendSmsCode(any(), any(), any(), any());
        when(statisticsService.getPublicReport(any())).thenAnswer(invocation -> buildReport());

        // 调用，并断言：每次使用都重新计算过期时间
        assertRenewed(fillToken, () -> shareService.getForm(fillToken, USER_AGENT, deviceId));
        assertRenewed(fillToken, () -> shareService.getQuota(fillToken));
        assertRenewed(fillToken, () -> shareService.uploadFile(fillToken, new SurveyShareUploadReqVO(), ip));
        assertRenewed(fillToken, () -> shareService.sendSmsCode(fillToken, buildSmsCodeSendReqVO(), ip));
        assertRenewed(fillToken, () -> assertServiceException(
                () -> shareService.saveDraft(fillToken, buildDraftReqVO()), SHARE_DRAFT_DISABLED));
        assertRenewed(queryToken, () -> shareService.getQueryAnswerList(queryToken, buildQueryReqVO("芋艿"), ip));
        assertRenewed(reportToken, () -> shareService.getReportData(reportToken));
    }

    @Test
    public void testFillToken_accessChanged() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setPassword("123456")));
        String publicToken = verifySurvey(survey, null);

        // mock 数据：公开改为密码访问
        updateSurvey(new SurveyDO().setId(survey.getId()).setAccessMode(SurveyAccessModeEnum.PASSWORD.getMode()));

        // 调用，并断言异常：提示输入密码
        assertServiceException(() -> shareService.getForm(publicToken, USER_AGENT, deviceId), SHARE_PASSWORD_CHANGED);

        // mock 数据：修改了密码
        String passwordToken = verifySurvey(survey, "123456");
        updateSurvey(new SurveyDO().setId(survey.getId()).setCollect(new SurveyDO.Collect().setPassword("654321")));

        // 调用，并断言异常：旧凭证不能继续填写与提交
        assertServiceException(() -> shareService.getQuota(passwordToken), SHARE_PASSWORD_CHANGED);
        assertServiceException(() -> shareService.submit(passwordToken, new SurveyShareSubmitReqVO(), ip, "agent", deviceId),
                SHARE_PASSWORD_CHANGED);
        // 断言：没有提交
        verify(answerUpdateService, never()).submit(any());

        // mock 数据：改为白名单访问
        String newPasswordToken = verifySurvey(survey, "654321");
        updateSurvey(new SurveyDO().setId(survey.getId()).setAccessMode(SurveyAccessModeEnum.WHITELIST.getMode()));

        // 调用，并断言异常
        assertServiceException(() -> shareService.getForm(newPasswordToken, USER_AGENT, deviceId), SHARE_TOKEN_INVALID);

        // mock 数据：改为内部问卷
        updateSurvey(new SurveyDO().setId(survey.getId()).setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode()));

        // 调用，并断言异常：不能绕过登录
        assertServiceException(() -> shareService.getForm(newPasswordToken, USER_AGENT, deviceId), SHARE_CODE_INVALID);
    }

    @Test
    public void testFillToken_respondentRemoved() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect())
                .setAccessMode(SurveyAccessModeEnum.WHITELIST.getMode()));
        // mock 方法
        SurveyRespondentDO respondent = mockRespondent(survey, 1L, "1001");
        String shareToken = verifyRespondent(survey, "1001");
        assertEquals(VERSION, shareService.getForm(shareToken, USER_AGENT, deviceId).getVersion());

        // mock 方法：已提交过的对象移出名单后，转为自动登记
        respondent.setSource(SurveyRespondentSourceEnum.AUTO.getSource());

        // 调用，并断言异常
        assertServiceException(() -> shareService.getForm(shareToken, USER_AGENT, deviceId), SHARE_IDENTITY_INVALID);

        // mock 方法：移出名单后，使用相同凭证重新加入
        mockRespondent(survey, 2L, "1001");

        // 调用，并断言异常：属于新的对象，需要重新验证
        assertServiceException(() -> shareService.getForm(shareToken, USER_AGENT, deviceId), SHARE_IDENTITY_INVALID);

        // mock 方法：已删除
        when(respondentService.getRespondentByExtKey(eq(survey.getId()), eq("1001"))).thenReturn(null);

        // 调用，并断言异常
        assertServiceException(() -> shareService.submit(shareToken, new SurveyShareSubmitReqVO(), ip, "agent", deviceId),
                SHARE_IDENTITY_INVALID);
        // 断言：没有提交
        verify(answerUpdateService, never()).submit(any());
    }

    @Test
    public void testFillToken_surveyClosed() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        String shareToken = verifySurvey(survey, null);

        // mock 数据：已暂停
        updateSurvey(new SurveyDO().setId(survey.getId()).setStatus(SurveyStatusEnum.PAUSED.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> shareService.getForm(shareToken, USER_AGENT, deviceId), SHARE_NOT_OPEN, "问卷已暂停收集");

        // mock 方法：租户停用
        doThrow(new ServiceException(1, "租户已停用")).when(tenantCommonApi).validateTenant(eq(OTHER_TENANT_ID));

        // 调用，并断言异常
        assertServiceException(() -> shareService.getForm(shareToken, USER_AGENT, deviceId), SHARE_CODE_INVALID);
        doNothing().when(tenantCommonApi).validateTenant(eq(OTHER_TENANT_ID));

        // mock 数据：移入回收站
        updateSurvey(new SurveyDO().setId(survey.getId()).setStatus(SurveyStatusEnum.RECYCLED.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> shareService.getForm(shareToken, USER_AGENT, deviceId), SHARE_CODE_INVALID);
    }

    @Test
    public void testGetForm_organizationSelect() {
        // mock 数据：发布后改为公开填写，线上版本仍包含成员选择题
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        SurveySchema schema = buildSchema();
        schema.getQuestions().add(question("q_user", "user_select", "负责人"));
        when(versionService.getSchema(any(), any())).thenReturn(schema);

        // 调用，并断言异常
        assertServiceException(() -> shareService.getForm(verifySurvey(survey, null), USER_AGENT, deviceId), SHARE_QUESTION_NOT_SUPPORTED);
    }

    @Test
    public void testSendSmsCode_success() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setPassword("123456"))
                .setAccessMode(SurveyAccessModeEnum.PASSWORD.getMode()));
        // mock 方法：记录执行时的租户
        AtomicReference<Long> sendTenantId = new AtomicReference<>();
        doAnswer(invocation -> {
            sendTenantId.set(TenantContextHolder.getTenantId());
            return null;
        }).when(answerUpdateService).sendSmsCode(any(), any(), any(), any());

        // 调用
        shareService.sendSmsCode(verifySurvey(survey, "123456"), buildSmsCodeSendReqVO(), ip);
        // 断言：在问卷所属租户内发送
        verify(answerUpdateService).sendSmsCode(argThat(item -> survey.getId().equals(item.getId())),
                eq("q_mobile"), eq("13800138000"), eq(ip));
        assertEquals(OTHER_TENANT_ID, sendTenantId.get());
    }

    @Test
    public void testSendSmsCode_notAllowed() {
        // mock 数据：内部问卷、已暂停的问卷
        SurveyDO internal = createSurvey(buildSurvey(new SurveyDO.Collect())
                .setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode()));
        SurveyDO paused = createSurvey(buildSurvey(new SurveyDO.Collect())
                .setStatus(SurveyStatusEnum.PAUSED.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> verifySurvey(internal, null), SHARE_CODE_INVALID);
        assertServiceException(() -> shareService.sendSmsCode(verifySurvey(paused, null), buildSmsCodeSendReqVO(), ip),
                SHARE_NOT_OPEN, "问卷已暂停收集");
        verify(answerUpdateService, never()).sendSmsCode(any(), any(), any(), any());
    }

    @Test
    public void testSendSmsCode_rateLimited() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        SurveyDO otherSurvey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        // mock 方法：发送由 SurveyAnswerUpdateServiceImplTest 单独验证
        doNothing().when(answerUpdateService).sendSmsCode(any(), any(), any(), any());

        // 准备参数
        String shareToken = verifySurvey(survey, null);

        // 调用：更换手机号同样计数
        for (int i = 0; i < 10; i++) {
            shareService.sendSmsCode(shareToken, buildSmsCodeSendReqVO().setMobile("1380013800" + i), ip);
        }
        // 调用，并断言异常：达到上限，重新换取凭证也不能绕过
        assertServiceException(() -> shareService.sendSmsCode(shareToken, buildSmsCodeSendReqVO(), ip), SHARE_RATE_LIMITED);
        assertServiceException(() -> shareService.sendSmsCode(verifySurvey(survey, null), buildSmsCodeSendReqVO(), ip),
                SHARE_RATE_LIMITED);
        verify(answerUpdateService, times(10)).sendSmsCode(any(), any(), any(), any());

        // 调用：其它 IP、其它问卷不受影响
        shareService.sendSmsCode(shareToken, buildSmsCodeSendReqVO(), randomIp());
        shareService.sendSmsCode(verifySurvey(otherSurvey, null), buildSmsCodeSendReqVO(), ip);
        // 断言
        verify(answerUpdateService, times(12)).sendSmsCode(any(), any(), any(), any());
    }

    @Test
    public void testUploadFile_version() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        // 准备参数
        SurveyShareUploadReqVO reqVO = new SurveyShareUploadReqVO();
        reqVO.setVersion(VERSION);
        reqVO.setQuestionKey("q_upload");

        // 调用
        shareService.uploadFile(verifySurvey(survey, null), reqVO, ip);
        // 断言：按打开表单时的版本校验附件
        verify(answerUpdateService).uploadFile(any(), eq(VERSION), eq("q_upload"), any());
    }

    @Test
    public void testRecognizeOcr_success() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        mockOcrSchema();

        // 调用
        SurveyOcrRecognizeRespVO respVO = shareService.recognizeOcr(verifySurvey(survey, null),
                buildOcrReqVO(survey, "q_upload"), ip, USER_AGENT);
        // 断言：场景取自题目配置，按问卷所属租户查询
        assertEquals("id_card", respVO.getScene());
        assertEquals("mock", respVO.getClient());
        assertEquals("张三", respVO.getFields().get("name"));
        assertEquals(OTHER_TENANT_ID, tenantId.get());
    }

    @Test
    public void testRecognizeOcr_questionInvalid() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        mockOcrSchema();
        // 准备参数
        String shareToken = verifySurvey(survey, null);

        // 调用，并断言异常：没有开启识图填表的题目、不存在的题目
        for (String questionKey : Arrays.asList("q_name", "q_unknown")) {
            assertServiceException(() -> shareService.recognizeOcr(shareToken, buildOcrReqVO(survey, questionKey), ip, USER_AGENT),
                    OCR_QUESTION_INVALID);
        }
    }

    @Test
    public void testRecognizeOcr_tokenInvalid() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        SurveyDO otherSurvey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        mockOcrSchema();
        // 准备参数
        SurveyShareOcrRecognizeReqVO reqVO = buildOcrReqVO(survey, "q_upload");
        String otherToken = verifySurvey(otherSurvey, null);

        // 调用，并断言异常：没有凭证、凭证无效、其它问卷的凭证
        for (String shareToken : Arrays.asList(null, IdUtil.fastSimpleUUID(), otherToken)) {
            assertServiceException(() -> shareService.recognizeOcr(shareToken, reqVO, ip, USER_AGENT), SHARE_TOKEN_INVALID);
        }
    }

    @Test
    public void testRecognizeOcr_gate() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        SurveyDO wechatSurvey = createSurvey(buildSurvey(new SurveyDO.Collect().setWechatOnly(true)));
        mockOcrSchema();
        // 准备参数
        String shareToken = verifySurvey(survey, null);
        String wechatToken = shareService.verifySurvey(buildGateReqVO(wechatSurvey), null, ip, WECHAT_USER_AGENT).getShareToken();

        // 调用，并断言异常：仅限微信内填写
        assertServiceException(() -> shareService.recognizeOcr(wechatToken, buildOcrReqVO(wechatSurvey, "q_upload"), ip, USER_AGENT),
                SURVEY_WECHAT_ONLY);

        // mock 数据：暂停收集
        updateSurvey(new SurveyDO().setId(survey.getId()).setStatus(SurveyStatusEnum.PAUSED.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> shareService.recognizeOcr(shareToken, buildOcrReqVO(survey, "q_upload"), ip, USER_AGENT),
                SHARE_NOT_OPEN, "问卷已暂停收集");
    }

    @Test
    public void testRecognizeOcr_rateLimited() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        mockOcrSchema();
        // 准备参数
        SurveyShareOcrRecognizeReqVO reqVO = buildOcrReqVO(survey, "q_upload");

        // 调用：单 IP 每分钟 20 次
        for (int i = 0; i < 20; i++) {
            shareService.recognizeOcr(verifySurvey(survey, null), reqVO, ip, USER_AGENT);
        }
        // 调用，并断言异常：重新换取凭证也不能绕过
        assertServiceException(() -> shareService.recognizeOcr(verifySurvey(survey, null), reqVO, ip, USER_AGENT), OCR_RATE_LIMITED);

        // 调用，并断言：其它 IP 不受影响
        assertNotNull(shareService.recognizeOcr(verifySurvey(survey, null), reqVO, randomIp(), USER_AGENT));
    }

    @Test
    public void testRecognizeOcr_surveyRateLimited() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        mockOcrSchema();
        // 准备参数
        SurveyShareOcrRecognizeReqVO reqVO = buildOcrReqVO(survey, "q_upload");
        String shareToken = verifySurvey(survey, null);

        // 调用：单个问卷每分钟 60 次
        for (int i = 0; i < 60; i++) {
            shareService.recognizeOcr(shareToken, reqVO, randomIp(), USER_AGENT);
        }
        // 调用，并断言异常：更换 IP 也不能绕过
        assertServiceException(() -> shareService.recognizeOcr(shareToken, reqVO, randomIp(), USER_AGENT), OCR_RATE_LIMITED);
    }

    @Test
    public void testRecognizeOcr_version() {
        // mock 数据：打开表单后发布了新版本，新版本关闭了识图填表
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        mockOcrSchema();
        updateSurvey(new SurveyDO().setId(survey.getId()).setVersion(VERSION + 1));
        // 准备参数
        SurveyShareOcrRecognizeReqVO reqVO = buildOcrReqVO(survey, "q_upload");
        String shareToken = verifySurvey(survey, null);

        // 调用，并断言异常：没有传版本时，按线上版本校验
        assertServiceException(() -> shareService.recognizeOcr(shareToken, reqVO, ip, USER_AGENT), OCR_QUESTION_INVALID);

        // 调用，并断言：按打开表单时的版本校验
        reqVO.setVersion(VERSION);
        assertEquals("id_card", shareService.recognizeOcr(shareToken, reqVO, ip, USER_AGENT).getScene());
    }

    @Test
    public void testUploadFile_ipRateLimited() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        SurveyDO otherSurvey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        // 准备参数
        String shareToken = verifySurvey(survey, null);

        // 调用：单 IP 每分钟 10 次
        for (int i = 0; i < 10; i++) {
            shareService.uploadFile(shareToken, new SurveyShareUploadReqVO(), ip);
        }
        // 调用，并断言异常：达到上限，重新换取凭证也不能绕过
        assertServiceException(() -> shareService.uploadFile(shareToken, new SurveyShareUploadReqVO(), ip), SHARE_RATE_LIMITED);
        assertServiceException(() -> shareService.uploadFile(verifySurvey(survey, null), new SurveyShareUploadReqVO(), ip),
                SHARE_RATE_LIMITED);
        verify(answerUpdateService, times(10)).uploadFile(any(), any(), any(), any());

        // 调用：其它 IP、其它问卷不受影响
        shareService.uploadFile(shareToken, new SurveyShareUploadReqVO(), randomIp());
        shareService.uploadFile(verifySurvey(otherSurvey, null), new SurveyShareUploadReqVO(), ip);
        // 断言
        verify(answerUpdateService, times(12)).uploadFile(any(), any(), any(), any());
    }

    @Test
    public void testUploadFile_surveyRateLimited() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        // 准备参数
        String shareToken = verifySurvey(survey, null);

        // 调用：单个问卷每分钟 60 次
        for (int i = 0; i < 60; i++) {
            shareService.uploadFile(shareToken, new SurveyShareUploadReqVO(), "192.168.1." + i);
        }
        // 调用，并断言异常：更换 IP 也不能绕过
        assertServiceException(() -> shareService.uploadFile(shareToken, new SurveyShareUploadReqVO(), "192.168.2.1"),
                SHARE_RATE_LIMITED);
        verify(answerUpdateService, times(60)).uploadFile(any(), any(), any(), any());
    }

    @Test
    public void testGetForm_elapsedDuration() {
        // mock 数据：没有计时要求、设置了答题限时
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        SurveyDO limitSurvey = createSurvey(buildSurvey(new SurveyDO.Collect().setAnswerTimeLimit(30)));

        // 调用，并断言：没有计时要求时不记录
        assertNull(shareService.getForm(verifySurvey(survey, null), USER_AGENT, deviceId).getElapsedDuration());

        // mock 数据：同一设备在 60 秒前打开过
        answerOpenTimeRedisDAO.setIfAbsent(limitSurvey.getId(), "d:" + deviceId,
                LocalDateTime.now().minusSeconds(60), Duration.ofMinutes(1));

        // 调用，并断言：重新验证、重复打开都不会重新计时
        for (int i = 0; i < 2; i++) {
            Integer elapsedDuration = shareService.getForm(verifySurvey(limitSurvey, null), USER_AGENT, deviceId)
                    .getElapsedDuration();
            assertTrue(elapsedDuration >= 60 && elapsedDuration < 120, elapsedDuration::toString);
        }

        // 调用，并断言：其它设备、无法识别设备
        assertTrue(shareService.getForm(verifySurvey(limitSurvey, null), USER_AGENT, IdUtil.fastSimpleUUID())
                .getElapsedDuration() < 60);
        assertNull(shareService.getForm(verifySurvey(limitSurvey, null), USER_AGENT, null).getElapsedDuration());
    }

    @Test
    public void testSubmit() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setPassword("123456"))
                .setAccessMode(SurveyAccessModeEnum.PASSWORD.getMode()));
        // 准备参数
        SurveyShareSubmitReqVO reqVO = new SurveyShareSubmitReqVO();
        reqVO.setVersion(VERSION);
        reqVO.setClientAnswerId("client-1");
        reqVO.setAutoSubmit(true);
        reqVO.setSwitchScreenCount(3);
        reqVO.setSmsCodes(Collections.singletonMap("q_mobile", "1024"));

        // 调用
        shareService.submit(verifySurvey(survey, "123456"), reqVO, ip, "agent", deviceId);
        // 断言
        ArgumentCaptor<SurveySubmitReqBO> captor = ArgumentCaptor.forClass(SurveySubmitReqBO.class);
        verify(answerUpdateService).submit(captor.capture());
        assertEquals(survey.getId(), captor.getValue().getSurvey().getId());
        assertEquals("client-1", captor.getValue().getClientAnswerId());
        assertEquals(VERSION, captor.getValue().getVersion());
        assertEquals(ip, captor.getValue().getUserIp());
        assertEquals(deviceId, captor.getValue().getDeviceId());
        assertTrue(captor.getValue().getAutoSubmit());
        assertEquals(3, captor.getValue().getSwitchScreenCount());
        assertEquals("1024", captor.getValue().getSmsCodes().get("q_mobile"));
        assertNull(captor.getValue().getUserId());
        // 断言：没有开启滑块验证时，不传入校验逻辑
        assertNull(captor.getValue().getCaptchaValidator());
    }

    @Test
    public void testSubmit_channel() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect())
                .setChannels(Arrays.asList(buildChannel("wechat", true), buildChannel("weibo", true))));
        // 准备参数
        SurveyShareSubmitReqVO reqVO = new SurveyShareSubmitReqVO().setChannelCode("weibo");
        String wechatToken = shareService.verifySurvey(buildGateReqVO(survey).setChannelCode("wechat"), null, ip, USER_AGENT).getShareToken();

        // mock 数据：渠道 wechat 已停用
        updateSurvey(new SurveyDO().setId(survey.getId())
                .setChannels(Arrays.asList(buildChannel("wechat", false), buildChannel("weibo", true))));

        // 调用
        shareService.submit(wechatToken, reqVO, ip, "agent", deviceId);
        shareService.submit(verifySurvey(survey, null), reqVO, ip, "agent", deviceId);
        // 断言：以凭证中的渠道码为准，不能在提交时更换；停用由答卷提交在幂等之后校验
        ArgumentCaptor<SurveySubmitReqBO> captor = ArgumentCaptor.forClass(SurveySubmitReqBO.class);
        verify(answerUpdateService, times(2)).submit(captor.capture());
        assertEquals(Arrays.asList("wechat", "weibo"), convertList(captor.getAllValues(), SurveySubmitReqBO::getChannelCode));
    }

    @Test
    public void testSubmit_captcha() {
        // mock 数据：开启了滑块验证
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setCaptchaEnabled(true)));
        // 准备参数
        SurveyShareSubmitReqVO reqVO = new SurveyShareSubmitReqVO();
        reqVO.setCaptchaVerification("token");
        // mock 方法
        when(captchaService.verification(any())).thenReturn(new ResponseModel());

        // 调用
        shareService.submit(verifySurvey(survey, null), reqVO, ip, "agent", deviceId);
        // 断言：只传入校验逻辑，由答卷提交在幂等、状态与限次校验之后执行
        ArgumentCaptor<SurveySubmitReqBO> captor = ArgumentCaptor.forClass(SurveySubmitReqBO.class);
        verify(answerUpdateService).submit(captor.capture());
        verifyNoInteractions(captchaService);
        // 断言：执行时核销请求中的凭证
        captor.getValue().getCaptchaValidator().run();
        verify(captchaService).verification(argThat(captchaVO -> "token".equals(captchaVO.getCaptchaVerification())));
    }

    @Test
    public void testSubmit_serviceException() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        // 准备参数
        SurveyShareSubmitReqVO reqVO = new SurveyShareSubmitReqVO();
        String shareToken = verifySurvey(survey, null);
        // mock 方法
        doThrow(exception(SHARE_LIMIT_EXCEEDED)).when(answerUpdateService).submit(any());

        // 调用，并断言异常：切换租户后保持原错误码
        assertServiceException(() -> shareService.submit(shareToken, reqVO, ip, "", deviceId), SHARE_LIMIT_EXCEEDED);
    }

    @Test
    public void testSaveDraft_whitelist() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setTempSaveEnabled(true))
                .setAccessMode(SurveyAccessModeEnum.WHITELIST.getMode()));
        // mock 方法
        mockRespondent(survey, 1L, "1001");
        // 准备参数
        String shareToken = verifyRespondent(survey, "1001");

        // 调用
        SurveyShareDraftSaveReqVO draftReqVO = buildDraftReqVO();
        draftReqVO.setSwitchScreenCount(2);
        shareService.saveDraft(shareToken, draftReqVO);
        // 断言：换设备后，用相同的身份恢复
        SurveyFormRespVO respVO = shareService.getForm(verifyRespondent(survey, "1001"), USER_AGENT, deviceId);
        assertEquals(2, respVO.getDraftSwitchScreenCount());
        // 断言：记录该填报对象的首次访问时间
        verify(respondentService).updateRespondentVisited(argThat(item -> survey.getId().equals(item.getId())),
                argThat(item -> item != null && "1001".equals(item.getExtKey())));
        assertTrue(respVO.getTempSaveEnabled());
        assertEquals(SurveyDraftSourceEnum.DRAFT.getSource(), respVO.getDraftSource());
        assertEquals(map("q_name", "张三"), respVO.getDraftAnswers());
        assertEquals(60, respVO.getDraftDuration());

        // 调用
        shareService.deleteDraft(shareToken);
        // 断言
        assertNull(shareService.getForm(shareToken, USER_AGENT, deviceId).getDraftSource());
    }

    @Test
    public void testSaveDraft_wechat() {
        // mock 数据：公开问卷，开启微信授权
        SurveyDO survey = buildWechatSurvey();
        survey.getCollect().setTempSaveEnabled(true);
        createSurvey(survey);
        // mock 方法
        mockWechatMp();
        mockSocialUser("openid", "芋艿");
        // 准备参数
        String shareToken = verifyWechatSurvey(survey);

        // 调用
        shareService.saveDraft(shareToken, buildDraftReqVO());
        // 断言：换设备重新授权后，用相同的微信号恢复
        String newToken = verifyWechatSurvey(survey);
        assertNotEquals(shareToken, newToken);
        SurveyFormRespVO respVO = shareService.getForm(newToken, WECHAT_USER_AGENT, IdUtil.fastSimpleUUID());
        assertTrue(respVO.getTempSaveEnabled());
        assertEquals(SurveyDraftSourceEnum.DRAFT.getSource(), respVO.getDraftSource());
        assertEquals(map("q_name", "张三"), respVO.getDraftAnswers());
        assertEquals(60, respVO.getDraftDuration());

        // mock 方法：其它微信号
        mockSocialUser("openid2", "芋道");

        // 调用，并断言：不能看到他人的草稿，删除时也不影响他人
        String otherToken = verifyWechatSurvey(survey);
        assertNull(shareService.getForm(otherToken, WECHAT_USER_AGENT, deviceId).getDraftSource());
        shareService.deleteDraft(otherToken);
        assertNotNull(shareService.getForm(newToken, WECHAT_USER_AGENT, deviceId).getDraftSource());

        // 调用
        shareService.deleteDraft(newToken);
        // 断言
        assertNull(shareService.getForm(newToken, WECHAT_USER_AGENT, deviceId).getDraftSource());
    }

    @Test
    public void testSaveDraft_public() {
        // mock 数据：公开问卷，残留了暂存开关
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setTempSaveEnabled(true)));

        // 准备参数
        String shareToken = verifySurvey(survey, null);

        // 调用，并断言异常：无法识别填写人
        assertServiceException(() -> shareService.saveDraft(shareToken, buildDraftReqVO()), SHARE_DRAFT_DISABLED);

        // 调用，并断言：表单不展示暂存
        assertFalse(shareService.getForm(shareToken, USER_AGENT, deviceId).getTempSaveEnabled());
    }

    @Test
    public void testValidateCaptcha() {
        // 准备参数
        ResponseModel fail = new ResponseModel();
        fail.setRepCode("6111");
        // mock 方法
        when(captchaService.verification(any())).thenReturn(fail, new ResponseModel());

        // 调用，并断言异常：没有完成验证
        assertServiceException(() -> shareService.validateCaptcha(""), SHARE_CAPTCHA_ERROR);
        verifyNoInteractions(captchaService);

        // 调用，并断言异常：验证不通过
        assertServiceException(() -> shareService.validateCaptcha("token"), SHARE_CAPTCHA_ERROR);

        // 调用：验证通过
        shareService.validateCaptcha("token");
        // 断言
        verify(captchaService, times(2)).verification(argThat(captchaVO ->
                CaptchaTypeEnum.BLOCKPUZZLE.getCodeValue().equals(captchaVO.getCaptchaType())));
    }

    @Test
    public void testCaptcha_disabled() {
        // mock 数据：问卷开启了滑块验证
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setCaptchaEnabled(true)));
        // mock 方法：yudao.captcha.enable 关闭时，没有 CaptchaService Bean
        ReflectionTestUtils.setField(shareService, "captchaService", null);

        try {
            // 调用，并断言：不要求滑块验证，没有凭证也能通过校验
            assertFalse(shareService.getSurvey(survey.getCode(), null, ip, deviceId).getCaptcha());
            assertDoesNotThrow(() -> shareService.validateCaptcha(null));
        } finally {
            ReflectionTestUtils.setField(shareService, "captchaService", captchaService);
        }
    }

    @Test
    public void testGetPreviewForm_draft() {
        // mock 数据：未发布的草稿，名额已占满
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect())
                .setStatus(SurveyStatusEnum.DRAFT.getStatus()).setVersion(null).setTitle("草稿标题"));
        TenantUtils.execute(OTHER_TENANT_ID, () -> {
            optionQuotaMapper.insertBatch(Arrays.asList(
                    buildQuota(survey.getId(), SurveySlotKeyUtils.option("q_radio", "a"), 3, 3),
                    buildQuota(survey.getId(), SurveySlotKeyUtils.option("q_radio", "removed"), 3, 0)));
        });
        // 准备参数
        String code = createPreviewCode(survey);

        // 调用：请求没有租户上下文
        SurveyFormRespVO respVO = shareService.getPreviewForm(code);
        // 断言：返回草稿内容，不含计分规则
        assertNull(respVO.getVersion());
        assertEquals("草稿标题", respVO.getTitle());
        assertFalse(respVO.getAnonymous());
        assertTrue(respVO.getOcrEnabled());
        assertEquals(buildSchema().getQuestions().size(), respVO.getSchema().getQuestions().size());
        assertNull(respVO.getSchema().getEvaluation());
        // 断言：名额按上限演示，不返回已删除的选项
        assertEquals(1, respVO.getQuotas().size());
        assertEquals("a", respVO.getQuotas().get(0).getItemKey());
        assertEquals(3, respVO.getQuotas().get(0).getRemain());
        assertFalse(respVO.getQuotas().get(0).getFull());
        // 断言：不累计浏览数，且恢复租户上下文
        assertEquals(0, TenantUtils.execute(OTHER_TENANT_ID, () -> surveyMapper.selectById(survey.getId())).getViewCount());
        assertNull(TenantContextHolder.getTenantId());
    }

    @Test
    public void testGetPreviewForm_published() {
        // mock 数据：已发布后又修改了草稿
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        TenantUtils.execute(OTHER_TENANT_ID, () -> {
            surveyMapper.updateById(new SurveyDO().setId(survey.getId()).setTitle("新标题")
                    .setContent(new SurveySchema().setQuestions(Collections.singletonList(
                            question("q_new", "input_text", "新题目")))));
        });

        // 调用
        SurveyFormRespVO respVO = shareService.getPreviewForm(createPreviewCode(survey));
        // 断言：取最新草稿，不取线上版本
        assertEquals("新标题", respVO.getTitle());
        assertEquals(Collections.singletonList("q_new"),
                convertList(respVO.getSchema().getQuestions(), SurveyQuestion::getKey));
    }

    @Test
    public void testGetPreviewForm_invalid() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        SurveyDO recycled = createSurvey(buildSurvey(new SurveyDO.Collect())
                .setStatus(SurveyStatusEnum.RECYCLED.getStatus()));
        // 准备参数
        String code = createPreviewCode(survey);
        String expiredCode = createPreviewCode(survey);
        String recycledCode = createPreviewCode(recycled);
        Long expire = stringRedisTemplate.getExpire(String.format(PREVIEW_CODE, code));
        stringRedisTemplate.delete(String.format(PREVIEW_CODE, expiredCode));

        // 调用，并断言异常：不存在、已过期、问卷在回收站中
        assertServiceException(() -> shareService.getPreviewForm("notExists"), SHARE_CODE_INVALID);
        assertServiceException(() -> shareService.getPreviewForm(expiredCode), SHARE_CODE_INVALID);
        assertServiceException(() -> shareService.getPreviewForm(recycledCode), SHARE_CODE_INVALID);
        // 断言：预览码 30 分钟后过期
        assertTrue(expire > 29 * 60 && expire <= 30 * 60);

        // mock 方法：租户停用
        doThrow(new ServiceException(1, "租户已停用")).when(tenantCommonApi).validateTenant(eq(OTHER_TENANT_ID));

        // 调用，并断言异常
        assertServiceException(() -> shareService.getPreviewForm(code), SHARE_CODE_INVALID);
    }

    @Test
    public void testCreatePreviewCode_noPermission() {
        // mock 方法
        when(permissionService.validateSurveyReadable(eq(1L), eq(OWNER_ID))).thenThrow(exception(SURVEY_NO_PERMISSION));

        // 调用，并断言异常
        assertServiceException(() -> shareService.createPreviewCode(1L, OWNER_ID), SURVEY_NO_PERMISSION);
    }

    @Test
    public void testGetQuery() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createShareQuery();
        // mock 方法
        when(versionService.getPublishedTitle(any())).thenReturn("发布版标题");

        // 调用
        SurveyShareQueryRespVO respVO = shareService.getQuery(queryCode);
        // 断言
        assertEquals("发布版标题", respVO.getSurveyTitle());
        assertTrue(respVO.getHasPassword());
        assertTrue(respVO.getAllowUpdate());
        assertEquals(Collections.singletonList("q_name"),
                convertList(respVO.getConditions(), SurveyShareQueryRespVO.Condition::getQuestionKey));
        assertNull(respVO.getConditions().get(0).getGranularity());
    }

    @Test
    public void testGetQuery_dateGranularity() {
        // mock 数据：已配置公开查询，条件题为精确到月的日期题
        createShareQuery();
        // mock 方法
        when(versionService.getSchema(any(), any())).thenAnswer(invocation -> {
            SurveySchema schema = buildSchema();
            getQuestion(schema, "q_name").setType(SurveyQuestionTypeEnum.DATE.getType())
                    .setProps(Collections.singletonMap("granularity", "month"));
            return schema;
        });

        // 调用
        SurveyShareQueryRespVO respVO = shareService.getQuery(queryCode);
        // 断言
        assertEquals("month", respVO.getConditions().get(0).getGranularity());
    }

    @Test
    public void testGetQueryAnswerList_success() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createShareQuery();

        // 调用
        List<SurveyShareQueryAnswerRespVO> answerList = shareService.getQueryAnswerList(verifyQuery(), buildQueryReqVO("芋艿"), ip);
        // 断言：只返回可见题目
        assertEquals(1, answerList.size());
        SurveyShareQueryAnswerRespVO result = answerList.get(0);
        assertEquals(queryAnswer.getId(), result.getAnswerId());
        assertEquals(new HashSet<>(Arrays.asList("q_radio", "q_name")), result.getAnswers().keySet());
        assertEquals(Arrays.asList("q_radio", "q_name"), convertList(result.getSchema().getQuestions(), SurveyQuestion::getKey));
        assertNull(result.getSchema().getEvaluation());
        assertTrue(result.getSchema().getLogicRules().isEmpty());
    }

    @Test
    public void testGetQueryAnswerList_auditAndCheckIn() {
        // mock 数据：没有审核结论，备注为内部处理的记录
        createShareQuery();
        LocalDateTime checkInTime = LocalDateTime.of(2026, 1, 10, 10, 30);
        TenantUtils.execute(TENANT_ID, () -> {
            answerMapper.updateById(new SurveyAnswerDO().setId(queryAnswer.getId()).setReviewRemark("误作废")
                    .setAuditStatus(SurveyAnswerAuditStatusEnum.PENDING.getStatus())
                    .setCheckInCode("CK22222222").setCheckInTime(checkInTime));
        });

        // 调用，并断言：审核通过之前，不返回核销码与备注
        SurveyShareQueryAnswerRespVO result = shareService.getQueryAnswerList(verifyQuery(), buildQueryReqVO("芋艿"), ip).get(0);
        assertEquals(SurveyAnswerAuditStatusEnum.PENDING.getStatus(), result.getAuditStatus());
        assertNull(result.getReviewRemark());
        assertNull(result.getCheckInCode());
        assertEquals(checkInTime, result.getCheckInTime());

        // mock 数据：审核通过
        TenantUtils.execute(TENANT_ID, () -> {
            answerMapper.updateById(new SurveyAnswerDO().setId(queryAnswer.getId()).setReviewRemark("材料齐全")
                    .setAuditStatus(SurveyAnswerAuditStatusEnum.APPROVED.getStatus()));
        });

        // 调用，并断言：返回审核意见与核销码
        result = shareService.getQueryAnswerList(verifyQuery(), buildQueryReqVO("芋艿"), ip).get(0);
        assertEquals(SurveyAnswerAuditStatusEnum.APPROVED.getStatus(), result.getAuditStatus());
        assertEquals("材料齐全", result.getReviewRemark());
        assertEquals("CK22222222", result.getCheckInCode());

        // mock 数据：审核不通过
        TenantUtils.execute(TENANT_ID, () -> {
            answerMapper.updateById(new SurveyAnswerDO().setId(queryAnswer.getId())
                    .setAuditStatus(SurveyAnswerAuditStatusEnum.REJECTED.getStatus()));
        });

        // 调用，并断言：不返回核销码
        assertNull(shareService.getQueryAnswerList(verifyQuery(), buildQueryReqVO("芋艿"), ip).get(0).getCheckInCode());
    }

    @Test
    public void testGetQueryAnswerList_updateForbidden() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createShareQuery();
        // mock 数据：不允许自助修改
        updateShareQuery(false, map2("q_name", 1, "q_radio", 2), "q_name");

        // 调用，并断言：不影响查看
        assertEquals(1, shareService.getQueryAnswerList(verifyQuery(), buildQueryReqVO("芋艿"), ip).size());
    }

    @Test
    public void testGetQueryAnswerList_anonymous() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createShareQuery();
        // mock 数据
        TenantUtils.execute(TENANT_ID, () -> {
            answerMapper.updateById(new SurveyAnswerDO().setId(queryAnswer.getId()).setAnonymous(true));
        });

        // 调用，并断言：匿名答卷查不到
        assertTrue(shareService.getQueryAnswerList(verifyQuery(), buildQueryReqVO("芋艿"), ip).isEmpty());
    }

    @Test
    public void testGetQueryAnswerList_invalid() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createShareQuery();

        // 调用，并断言异常：条件未填、查询码不存在
        assertServiceException(() -> shareService.getQueryAnswerList(verifyQuery(), buildQueryReqVO(""), ip),
                SHARE_QUERY_CONDITION_REQUIRED);
        for (String code : Arrays.asList(querySurvey.getCode() + "_x", "none_x")) {
            assertServiceException(() -> shareService.verifyQuery(new SurveyShareQueryVerifyReqVO().setQueryCode(code), ip),
                    SHARE_QUERY_INVALID);
        }

        // 调用，并断言：密码不正确与没有匹配的答卷一起计数
        assertTrue(shareService.getQueryAnswerList(verifyQuery("0"), buildQueryReqVO("芋艿"), ip).isEmpty());
        for (int i = 0; i < 4; i++) {
            assertTrue(shareService.getQueryAnswerList(verifyQuery(), buildQueryReqVO("芋"), ip).isEmpty());
        }

        // 调用，并断言异常：连续 5 次后锁定，也不能再换取凭证
        assertServiceException(() -> shareService.getQueryAnswerList(verifyQuery(), buildQueryReqVO("芋艿"), ip), SHARE_RATE_LIMITED);
        assertServiceException(() -> shareService.verifyQuery(buildQueryVerifyReqVO("123456"), ip), SHARE_RATE_LIMITED);

        // 调用，并断言：其它 IP 不受影响
        assertEquals(1, shareService.getQueryAnswerList(verifyQuery(), buildQueryReqVO("芋艿"), randomIp()).size());
    }

    @Test
    public void testGetQueryAnswerList_passwordErrorSameAsEmpty() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createShareQuery();

        // 调用
        List<SurveyShareQueryAnswerRespVO> passwordErrorList = shareService.getQueryAnswerList(
                verifyQuery("0"), buildQueryReqVO("芋艿"), ip);
        List<SurveyShareQueryAnswerRespVO> emptyList = shareService.getQueryAnswerList(verifyQuery(), buildQueryReqVO("芋"), ip);
        // 断言：都返回空列表
        assertEquals(Collections.emptyList(), passwordErrorList);
        assertEquals(Collections.emptyList(), emptyList);
    }

    @Test
    public void testVerifyQuery_passwordNotDisclosed() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createShareQuery();

        // 调用：密码不正确时同样签发凭证，且不计入失败次数，不能凭结果或锁定试探密码
        for (int i = 0; i < 10; i++) {
            SurveyShareVerifyRespVO respVO = shareService.verifyQuery(buildQueryVerifyReqVO("0"), ip);
            assertNotNull(respVO.getShareToken());
            assertEquals(24 * 60 * 60, respVO.getExpiresIn());
        }
        // 调用，并断言：凭证不能查到答卷
        assertTrue(shareService.getQueryAnswerList(verifyQuery("0"), buildQueryReqVO("芋艿"), ip).isEmpty());
        assertTrue(shareService.getQueryAnswerList(verifyQuery(null), buildQueryReqVO("芋艿"), ip).isEmpty());
    }

    @Test
    public void testQueryToken_changed() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createShareQuery();
        String shareToken = verifyQuery();
        String wrongToken = verifyQuery("0");
        SurveyDO.ShareQuery shareQuery = querySurvey.getShareQueries().get(0);

        // mock 数据：修改了查询密码
        shareQuery.setPassword("654321");
        updateShareQueries();

        // 调用，并断言异常：旧凭证失效，不区分原来的密码是否正确
        for (String token : Arrays.asList(shareToken, wrongToken)) {
            assertServiceException(() -> shareService.getQueryAnswerList(token, buildQueryReqVO("芋艿"), ip),
                    SHARE_PASSWORD_CHANGED);
            assertServiceException(() -> shareService.updateQueryAnswer(token, buildUpdateReqVO("q_radio", choice("a")), ip),
                    SHARE_PASSWORD_CHANGED);
        }

        // mock 数据：取消了查询密码
        shareQuery.setPassword(null);
        updateShareQueries();

        // 调用，并断言异常：需要重新换取凭证
        assertServiceException(() -> shareService.getQueryAnswerList(shareToken, buildQueryReqVO("芋艿"), ip), SHARE_TOKEN_INVALID);

        // 调用，并断言：重新换取后可以查询
        String publicToken = verifyQuery(null);
        assertEquals(1, shareService.getQueryAnswerList(publicToken, buildQueryReqVO("芋艿"), ip).size());

        // mock 数据：关闭了查询页
        shareQuery.setEnabled(false);
        updateShareQueries();

        // 调用，并断言异常
        assertServiceException(() -> shareService.getQueryAnswerList(publicToken, buildQueryReqVO("芋艿"), ip), SHARE_QUERY_INVALID);
        assertServiceException(() -> shareService.getQueryAnswer(publicToken, buildAnswerReqVO(queryAnswer.getId()), ip),
                SHARE_QUERY_INVALID);
        // 断言：答卷没有被修改
        assertAnswerNotUpdated();
    }

    @Test
    public void testGetQueryAnswerList_versionSchema() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createShareQuery();
        // mock 方法（历史版本）
        when(versionService.getSchema(any(), eq(OLD_VERSION))).thenAnswer(invocation -> {
            SurveySchema schema = buildSchema();
            getQuestion(schema, "q_name").setTitle("旧标题");
            return schema;
        });
        // mock 数据：两份历史版本的答卷
        createAnswer(OLD_VERSION, "q_radio", choice("a"), "q_name", "芋艿");
        createAnswer(OLD_VERSION, "q_radio", choice("b"), "q_name", "芋艿");
        clearInvocations(versionService);

        // 调用
        List<SurveyShareQueryAnswerRespVO> answerList = shareService.getQueryAnswerList(verifyQuery(), buildQueryReqVO("芋艿"), ip);
        // 断言：各答卷使用所属版本
        assertEquals(3, answerList.size());
        assertEquals(2, filterList(answerList, item ->
                "旧标题".equals(getQuestion(item.getSchema(), "q_name").getTitle())).size());
        answerList.forEach(item -> assertEquals(Arrays.asList("q_radio", "q_name"),
                convertList(item.getSchema().getQuestions(), SurveyQuestion::getKey)));
        // 断言：匹配与裁剪各加载一次，不随答卷份数增加
        verify(versionService, times(2)).getSchema(any(), eq(OLD_VERSION));
    }

    @Test
    public void testGetQueryAnswerList_longText() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createShareQuery();
        // mock 数据：目标答卷之后，还有超过一批的其它超长答案
        String name = StrUtil.repeat("A", 129);
        createAnswer(queryAnswer.getVersion(), "q_radio", choice("a"), "q_name", name);
        for (int i = 0; i < 101; i++) {
            createAnswer(queryAnswer.getVersion(), "q_radio", choice("a"), "q_name", name + i);
        }

        // 调用，并断言：完整原文命中
        List<SurveyShareQueryAnswerRespVO> answerList = shareService.getQueryAnswerList(
                verifyQuery(), buildQueryReqVO(name), randomIp());
        assertEquals(1, answerList.size());
        assertEquals(name, answerList.get(0).getAnswers().get("q_name"));

        // 调用，并断言：尾随空格、大小写不同、通配符均不命中
        for (String value : Arrays.asList(name + " ", name.toLowerCase(), name + "%")) {
            assertTrue(shareService.getQueryAnswerList(verifyQuery(), buildQueryReqVO(value), randomIp()).isEmpty());
        }
    }

    @Test
    public void testGetQueryAnswerList_multipleConditions() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createShareQuery();
        // mock 数据：同名但选项不同
        createAnswer(queryAnswer.getVersion(), "q_radio", choice("a"), "q_name", "芋艿");
        updateShareQuery(true, map2("q_name", 1, "q_radio", 2, "q_secret", 0), "q_name", "q_radio");

        // 调用
        List<SurveyShareQueryAnswerRespVO> answerList = shareService.getQueryAnswerList(
                verifyQuery(), buildQueryReqVO("芋艿").setConditions(map("q_name", "芋艿", "q_radio", "a")), ip);
        // 断言：同时满足全部条件
        assertEquals(1, answerList.size());
        assertTrue(JsonUtils.toJsonString(answerList.get(0).getAnswers().get("q_radio")).contains("\"a\""));
    }

    @Test
    public void testGetQueryAnswerList_typeChanged() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createShareQuery();
        // mock 方法（历史版本中为多选题）
        when(versionService.getSchema(any(), eq(OLD_VERSION))).thenAnswer(invocation -> {
            SurveySchema schema = buildSchema();
            getQuestion(schema, "q_radio").setType("checkbox");
            return schema;
        });
        // mock 数据：历史答卷同时选中甲、乙
        createAnswer(OLD_VERSION, "q_radio", Collections.singletonMap("keys", Arrays.asList("a", "b")),
                "q_name", "历史答卷");
        updateShareQuery(true, map2("q_name", 1, "q_radio", 2, "q_secret", 0), "q_radio");

        // 调用
        List<SurveyShareQueryAnswerRespVO> answerList = shareService.getQueryAnswerList(
                verifyQuery(), buildQueryReqVO("").setConditions(map("q_radio", "b")), ip);
        // 断言：只命中单选答卷
        assertEquals(1, answerList.size());
        assertEquals("芋艿", answerList.get(0).getAnswers().get("q_name"));
    }

    @Test
    public void testGetQueryAnswer_success() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createShareQuery();

        // 调用
        SurveyShareQueryAnswerDetailRespVO respVO = shareService.getQueryAnswer(
                verifyQuery(), buildAnswerReqVO(queryAnswer.getId()), ip);
        // 断言：只返回可见题目
        assertEquals(queryAnswer.getId(), respVO.getAnswerId());
        assertEquals(new HashSet<>(Arrays.asList("q_radio", "q_name")), respVO.getAnswers().keySet());
        assertEquals(Arrays.asList("q_radio", "q_name"), convertList(respVO.getSchema().getQuestions(), SurveyQuestion::getKey));
        // 断言：返回字段权限，以及可修改题目的名额
        assertEquals(map2("q_name", 1, "q_radio", 2), respVO.getFields());
        assertEquals(2, respVO.getQuotas().size());
    }

    @Test
    public void testGetQueryAnswer_versionSchema() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createShareQuery();
        // mock 方法（历史版本）
        when(versionService.getSchema(any(), eq(OLD_VERSION))).thenAnswer(invocation -> {
            SurveySchema schema = buildSchema();
            getQuestion(schema, "q_name").setTitle("旧标题");
            return schema;
        });
        // mock 数据：历史版本的答卷
        Long answerId = createAnswer(OLD_VERSION, "q_radio", choice("a"), "q_name", "芋艿");

        // 调用
        SurveyShareQueryAnswerDetailRespVO respVO = shareService.getQueryAnswer(verifyQuery(), buildAnswerReqVO(answerId), ip);
        // 断言：使用答卷所属版本
        assertEquals(answerId, respVO.getAnswerId());
        assertEquals("旧标题", getQuestion(respVO.getSchema(), "q_name").getTitle());
    }

    @Test
    public void testGetQueryAnswer_notAllowed() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createShareQuery();
        // mock 数据：不允许自助修改
        updateShareQuery(false, map2("q_name", 1, "q_radio", 2), "q_name");

        // 调用，并断言异常
        assertServiceException(() -> shareService.getQueryAnswer(verifyQuery(), buildAnswerReqVO(queryAnswer.getId()), ip),
                SHARE_QUERY_UPDATE_FORBIDDEN);
    }

    @Test
    public void testGetQueryAnswer_notMatched() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createShareQuery();
        // mock 数据：其它人的答卷
        Long otherId = createAnswer(queryAnswer.getVersion(), "q_radio", choice("b"), "q_name", "李四");

        // 调用，并断言异常：密码、条件、答卷编号任一不符，提示相同
        assertServiceException(() -> shareService.getQueryAnswer(verifyQuery("0"), buildAnswerReqVO(queryAnswer.getId()), ip),
                ANSWER_NOT_EXISTS);
        SurveyShareQueryAnswerReqVO conditionReqVO = buildAnswerReqVO(queryAnswer.getId());
        conditionReqVO.setConditions(map("q_name", "芋"));
        for (SurveyShareQueryAnswerReqVO reqVO : Arrays.asList(conditionReqVO, buildAnswerReqVO(otherId), buildAnswerReqVO(-1L), buildAnswerReqVO(-1L))) {
            assertServiceException(() -> shareService.getQueryAnswer(verifyQuery(), reqVO, ip), ANSWER_NOT_EXISTS);
        }

        // 调用，并断言异常：连续 5 次后锁定，与列表查询一起计数
        assertServiceException(() -> shareService.getQueryAnswer(verifyQuery(), buildAnswerReqVO(queryAnswer.getId()), ip),
                SHARE_RATE_LIMITED);
        assertServiceException(() -> shareService.getQueryAnswerList(verifyQuery(), buildQueryReqVO("芋艿"), ip), SHARE_RATE_LIMITED);
    }

    @Test
    public void testUpdateQueryAnswer_conditionReadonly() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createShareQuery();
        // mock 数据：旧配置将条件题设为可修改
        updateShareQuery(true, map2("q_name", 2, "q_radio", 2, "q_secret", 0), "q_name");

        // 调用，并断言：条件题按只读返回，其它题目的权限不变
        assertEquals(map2("q_name", 1, "q_radio", 2), shareService.getQueryAnswer(
                verifyQuery(), buildAnswerReqVO(queryAnswer.getId()), ip).getFields());

        // 调用，并断言异常：条件题不能修改
        assertServiceException(() -> shareService.updateQueryAnswer(verifyQuery(), buildUpdateReqVO("q_name", "李四"), ip),
                SHARE_QUERY_FIELD_FORBIDDEN);
        // 断言：答卷没有被修改
        assertAnswerNotUpdated();

        // 调用：修改其它题目
        shareService.updateQueryAnswer(verifyQuery(), buildUpdateReqVO("q_radio", choice("a")), ip);
        // 断言：条件题的答案保留
        assertEquals("芋艿", getAnswer().getAnswers().get("q_name"));
        assertEquals(1, getUsedCount(quotaA));
    }

    @Test
    public void testQueryAnswer_dictOption() {
        // mock 数据：字典题可修改，答卷选了已停用的 9
        createShareQuery();
        mockDictQuestion();
        updateShareQuery(true, map2("q_name", 1, "q_dict", 2), "q_name");
        TenantUtils.execute(TENANT_ID, () -> {
            answerMapper.updateById(new SurveyAnswerDO().setId(queryAnswer.getId())
                    .setAnswers(map("q_radio", choice("b"), "q_name", "芋艿", "q_dict", choice("9"))));
        });

        // 调用，并断言：列表包含全部字典项，用于展示
        SurveyShareQueryReqVO queryReqVO = new SurveyShareQueryReqVO();
        queryReqVO.setConditions(map("q_name", "芋艿"));
        SurveyQuestion question = findDictQuestion(
                shareService.getQueryAnswerList(verifyQuery(), queryReqVO, ip).get(0).getSchema());
        assertEquals(Arrays.asList("0", "1", "9"), convertList(question.getOptions(), SurveyOption::getKey));

        // 调用，并断言：修改时只能选择启用项与原来选中的
        question = findDictQuestion(shareService.getQueryAnswer(
                verifyQuery(), buildAnswerReqVO(queryAnswer.getId()), ip).getSchema());
        assertEquals(Arrays.asList("0", "1", "9"), convertList(question.getOptions(), SurveyOption::getKey));
        assertEquals("停用", question.getOptions().get(2).getLabel());

        // 调用，并断言：可以保留原来选中的，也可以改为启用项；答案附带选项文案的快照
        shareService.updateQueryAnswer(verifyQuery(), buildUpdateReqVO("q_dict", choice("9")), ip);
        assertEquals(map("keys", Collections.singletonList("9"), "labels", map("9", "停用")),
                getAnswer().getAnswers().get("q_dict"));
        shareService.updateQueryAnswer(verifyQuery(), buildUpdateReqVO("q_dict", choice("0")), ip);
        assertEquals(map("keys", Collections.singletonList("0"), "labels", map("0", "否")),
                getAnswer().getAnswers().get("q_dict"));

        // 调用，并断言异常：改掉之后不能再选停用项
        ServiceException exception = assertThrows(ServiceException.class, () -> shareService.updateQueryAnswer(
                verifyQuery(), buildUpdateReqVO("q_dict", choice("9")), ip));
        // 断言
        assertEquals(ANSWER_INVALID.getCode(), exception.getCode());
    }

    @Test
    public void testGetPreviewForm_dynamicOption() {
        // mock 数据：草稿包含字典题与外部接口题
        mockDictQuestion();
        SurveySchema content = buildDictSchema();
        content.getQuestions().add(question("q_http", "radio", "接口").setOptionSource("http")
                .setOptionHttp(new SurveyHttpOptionConfig().setUrl("https://www.iocoder.cn/options?token=http-token")
                        .setHeaders(Collections.singletonMap("X-Token", "http-token"))));
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()).setContent(content));

        // 调用
        SurveySchema schema = shareService.getPreviewForm(createPreviewCode(survey)).getSchema();
        // 断言：只返回启用项，且不泄露接口地址与请求头
        assertEquals(Arrays.asList("0", "1"), convertList(findDictQuestion(schema).getOptions(), SurveyOption::getKey));
        assertFalse(SurveySchemaUtils.toJson(schema).contains("http-token"));
    }

    /**
     * 在默认题目之后追加字典题 q_dict；0、1 已启用，9 已停用
     */
    private void mockDictQuestion() {
        when(dictDataApi.getDictDataList(eq("survey_level"))).thenReturn(Arrays.asList(buildDictData("0", "否", true),
                buildDictData("1", "是", true), buildDictData("9", "停用", false)));
        when(versionService.getSchema(any(), any())).thenAnswer(invocation -> buildDictSchema());
    }

    private static SurveySchema buildDictSchema() {
        SurveySchema schema = buildSchema();
        schema.getQuestions().add(question("q_dict", "radio", "字典").setOptionSource("dict").setOptionDictType("survey_level"));
        return schema;
    }

    private static SurveyQuestion findDictQuestion(SurveySchema schema) {
        return SurveySchemaUtils.getQuestionMap(schema).get("q_dict");
    }

    @Test
    public void testUpdateQueryAnswer_success() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createShareQuery();

        // 调用
        shareService.updateQueryAnswer(verifyQuery(), buildUpdateReqVO("q_radio", choice("a")), ip);
        // 断言：答案、得分与名额一并更新
        SurveyAnswerDO dbAnswer = getAnswer();
        Map<String, Object> answers = dbAnswer.getAnswers();
        assertEquals(Collections.singletonList("a"), ((Map<?, ?>) answers.get("q_radio")).get("keys"));
        assertEquals("机密", answers.get("q_secret"));
        assertEquals(10, dbAnswer.getTotalScore().intValue());
        assertEquals(1, getUsedCount(quotaA));
        assertEquals(0, getUsedCount(quotaB));
    }

    @Test
    public void testUpdateQueryAnswer_audit() {
        // mock 数据：已审核通过，但没有开启审核
        createShareQuery();
        updateAudit(false, SurveyAnswerAuditStatusEnum.APPROVED);

        // 调用
        shareService.updateQueryAnswer(verifyQuery(), buildUpdateReqVO("q_radio", choice("a")), ip);
        // 断言：保留审核结论
        assertEquals(SurveyAnswerAuditStatusEnum.APPROVED.getStatus(), getAnswer().getAuditStatus());
        assertEquals("审核意见", getAnswer().getReviewRemark());

        for (SurveyAnswerAuditStatusEnum status : Arrays.asList(SurveyAnswerAuditStatusEnum.APPROVED, SurveyAnswerAuditStatusEnum.REJECTED)) {
            // mock 数据：开启审核
            updateAudit(true, status);

            // 调用
            shareService.updateQueryAnswer(verifyQuery(), buildUpdateReqVO("q_radio", choice("b")), ip);
            // 断言：重新等待审核，并清空审核意见
            assertEquals(SurveyAnswerAuditStatusEnum.PENDING.getStatus(), getAnswer().getAuditStatus());
            assertNull(getAnswer().getReviewRemark());
        }
    }

    private void updateAudit(boolean auditEnabled, SurveyAnswerAuditStatusEnum auditStatus) {
        TenantUtils.execute(TENANT_ID, () -> {
            surveyMapper.updateById(new SurveyDO().setId(querySurvey.getId())
                    .setCollect(new SurveyDO.Collect().setAuditEnabled(auditEnabled)));
            answerMapper.updateById(new SurveyAnswerDO().setId(queryAnswer.getId())
                    .setAuditStatus(auditStatus.getStatus()).setReviewRemark("审核意见"));
        });
    }

    @Test
    public void testQueryAnswer_crossQuota() {
        // mock 数据：「选择 + 性别」的组合「甲 + 女」已满，答卷选了乙 + 女
        createShareQuery();
        when(versionService.getSchema(any(), any())).thenAnswer(invocation -> {
            SurveySchema schema = buildSchema();
            schema.getQuestions().add(question("q_sex", "radio", "性别").setOptions(Arrays.asList(option("m", "男"), option("f", "女"))));
            return schema;
        });
        TenantUtils.execute(TENANT_ID, () -> {
            optionQuotaMapper.insert(buildQuota(querySurvey.getId(), SurveySlotKeyUtils.cross("q_radio", "q_sex", "a", "f"), 1, 1));
            answerMapper.updateById(new SurveyAnswerDO().setId(queryAnswer.getId())
                    .setAnswers(map("q_radio", choice("b"), "q_name", "芋艿", "q_sex", choice("f"))));
        });

        // 调用，并断言：性别不可见时不返回；只读或可修改时返回
        for (int permission = 0; permission <= 2; permission++) {
            updateShareQuery(true, map2("q_name", 1, "q_radio", 2, "q_sex", permission), "q_name");
            assertEquals(permission == 0 ? 2 : 3, shareService.getQueryAnswer(verifyQuery(),
                    buildAnswerReqVO(queryAnswer.getId()), ip).getQuotas().size());
        }

        // 调用，并断言：两道题都只读时不返回
        updateShareQuery(true, map2("q_name", 1, "q_radio", 1, "q_sex", 1, "q_secret", 2), "q_name");
        assertTrue(shareService.getQueryAnswer(verifyQuery(), buildAnswerReqVO(queryAnswer.getId()), ip).getQuotas().isEmpty());

        // mock 数据：性别不可见
        updateShareQuery(true, map2("q_name", 1, "q_radio", 2), "q_name");

        // 调用，并断言异常：提示中不包含不可见题目的选项
        assertServiceException(() -> shareService.updateQueryAnswer(verifyQuery(), buildUpdateReqVO("q_radio", choice("a")), ip),
                SHARE_QUERY_QUOTA_CROSS_FULL);
    }

    @Test
    public void testUpdateQueryAnswer_oldError() {
        // mock 数据：自动交卷时，不可见的内部备注、可修改的补充说明都是必填，但没有填写
        createShareQuery();
        when(versionService.getSchema(any(), any())).thenAnswer(invocation -> {
            SurveySchema schema = buildSchema();
            getQuestion(schema, "q_secret").setRequired(true);
            getQuestion(schema, "q_extra").setRequired(true);
            return schema;
        });
        TenantUtils.execute(TENANT_ID, () -> {
            answerMapper.updateById(new SurveyAnswerDO().setId(queryAnswer.getId())
                    .setAnswers(map("q_radio", choice("b"), "q_name", "芋艿")));
        });

        // 调用，并断言异常：修改后才显示的补充说明必填，属于新产生的错误
        assertServiceException(() -> shareService.updateQueryAnswer(verifyQuery(), buildUpdateReqVO("q_radio", choice("a")), ip),
                SHARE_QUERY_VERSION_CHANGED);

        // mock 数据：补充说明可修改
        updateShareQuery(true, map2("q_name", 1, "q_radio", 2, "q_extra", 2), "q_name");

        // 调用，并断言异常：本次修改的题目仍然校验
        ServiceException exception = assertThrows(ServiceException.class, () -> shareService.updateQueryAnswer(
                verifyQuery(), buildUpdateReqVO("q_radio", choice("a"), "q_extra", ""), ip));
        // 断言
        assertEquals(ANSWER_INVALID.getCode(), exception.getCode());

        // 调用：内部备注在修改前就没有填写，不影响保存
        shareService.updateQueryAnswer(verifyQuery(), buildUpdateReqVO("q_radio", choice("a"), "q_extra", "补充"), ip);
        // 断言
        assertEquals("补充", getAnswer().getAnswers().get("q_extra"));
    }

    @Test
    public void testQueryAnswer_randomDraw() {
        // mock 数据：抽中了补充说明，但自动交卷时没有填写；内部备注没有抽中
        createShareQuery();
        when(versionService.getSchema(any(), any())).thenAnswer(invocation -> {
            SurveySchema schema = buildSchema();
            schema.getLogicRules().clear();
            schema.getStyle().setRandomDrawEnabled(true).setRandomDrawCount(1).setFixedQuestionKeys(Arrays.asList("q_radio", "q_name"));
            return schema;
        });
        updateShareQuery(true, map2("q_name", 1, "q_radio", 2, "q_extra", 2, "q_secret", 2), "q_name");
        TenantUtils.execute(TENANT_ID, () -> {
            answerMapper.updateById(new SurveyAnswerDO().setId(queryAnswer.getId())
                    .setAnswers(map("q_radio", choice("b"), "q_name", "芋艿"))
                    .setDrawnQuestionKeys(Arrays.asList("q_radio", "q_extra", "q_name")));
        });

        // 调用，并断言：展示抽中但没有填写的题目
        List<String> questionKeys = Arrays.asList("q_radio", "q_extra", "q_name");
        assertEquals(questionKeys, convertList(shareService.getQueryAnswerList(verifyQuery(), buildQueryReqVO("芋艿"), ip)
                .get(0).getSchema().getQuestions(), SurveyQuestion::getKey));
        assertEquals(questionKeys, convertList(shareService.getQueryAnswer(verifyQuery(), buildAnswerReqVO(queryAnswer.getId()), ip)
                .getSchema().getQuestions(), SurveyQuestion::getKey));

        // 调用，并断言异常：不能填写没有抽中的题目
        assertServiceException(() -> shareService.updateQueryAnswer(verifyQuery(), buildUpdateReqVO("q_secret", "备注"), ip),
                SHARE_QUERY_FIELD_FORBIDDEN);

        // 调用：填写抽中的题目
        shareService.updateQueryAnswer(verifyQuery(), buildUpdateReqVO("q_extra", "补充"), ip);
        // 断言
        assertEquals("补充", getAnswer().getAnswers().get("q_extra"));
    }

    @Test
    public void testUpdateQueryAnswer_notMatched() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createShareQuery();
        // mock 数据：其它人的答卷
        Long otherId = createAnswer(queryAnswer.getVersion(), "q_radio", choice("b"), "q_name", "李四");

        // 调用，并断言异常：密码、条件、答卷编号任一不符，提示相同
        assertServiceException(() -> shareService.updateQueryAnswer(verifyQuery("0"),
                buildUpdateReqVO("q_radio", choice("a")), randomIp()), ANSWER_NOT_EXISTS);
        SurveyShareQueryUpdateReqVO conditionReqVO = buildUpdateReqVO("q_radio", choice("a"));
        conditionReqVO.setConditions(map("q_name", "芋"));
        assertUpdateNotExists(conditionReqVO);
        SurveyShareQueryUpdateReqVO otherReqVO = buildUpdateReqVO("q_radio", choice("a"));
        otherReqVO.setAnswerId(otherId);
        assertUpdateNotExists(otherReqVO);
        SurveyShareQueryUpdateReqVO notExistsReqVO = buildUpdateReqVO("q_radio", choice("a"));
        notExistsReqVO.setAnswerId(-1L);
        assertUpdateNotExists(notExistsReqVO);

        // mock 数据：答卷已作废
        TenantUtils.execute(TENANT_ID, () -> {
            answerMapper.updateById(new SurveyAnswerDO().setId(queryAnswer.getId())
                    .setStatus(SurveyAnswerStatusEnum.INVALID.getStatus()));
        });

        // 调用，并断言异常
        assertUpdateNotExists(buildUpdateReqVO("q_radio", choice("a")));
        // 断言：答卷没有被修改
        assertAnswerNotUpdated();
    }

    @Test
    public void testUpdateQueryAnswer_attemptLocked() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createShareQuery();
        // 准备参数：条件不匹配
        SurveyShareQueryUpdateReqVO reqVO = buildUpdateReqVO("q_radio", choice("a"));
        reqVO.setConditions(map("q_name", "芋"));

        // 调用，并断言：查询与修改的失败一起计数
        for (int i = 0; i < 3; i++) {
            assertServiceException(() -> shareService.updateQueryAnswer(verifyQuery(), reqVO, ip), ANSWER_NOT_EXISTS);
        }
        for (int i = 0; i < 2; i++) {
            assertTrue(shareService.getQueryAnswerList(verifyQuery(), buildQueryReqVO("芋"), ip).isEmpty());
        }

        // 调用，并断言异常：连续 5 次后锁定
        assertServiceException(() -> shareService.updateQueryAnswer(verifyQuery(), buildUpdateReqVO("q_radio", choice("a")), ip),
                SHARE_RATE_LIMITED);
    }

    @Test
    public void testUpdateQueryAnswer_notAllowed() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createShareQuery();
        // mock 数据：不允许自助修改
        updateShareQuery(false, map2("q_name", 1, "q_radio", 2), "q_name");

        // 调用，并断言异常
        assertServiceException(() -> shareService.updateQueryAnswer(verifyQuery(), buildUpdateReqVO("q_radio", choice("a")), ip),
                SHARE_QUERY_UPDATE_FORBIDDEN);
        // 断言：答卷没有被修改
        assertAnswerNotUpdated();
    }

    @Test
    public void testUpdateQueryAnswer_randomNumber() {
        // mock 数据：q_code 仅选「甲」时显示，已提交的答卷选了乙，没有编号
        createShareQuery();
        when(versionService.getSchema(any(), any())).thenAnswer(invocation -> {
            SurveySchema schema = buildSchema();
            schema.getQuestions().add(question("q_code", "random_number", "编号").setProps(map("prefix", "BM-")));
            schema.getLogicRules().get(0).setTargets(Arrays.asList("q_extra", "q_code"));
            return schema;
        });

        // 调用：修改其它答案，编号仍隐藏
        shareService.updateQueryAnswer(verifyQuery(), buildUpdateReqVO("q_radio", choice("b")), ip);
        // 断言
        assertNull(getAnswer().getAnswers().get("q_code"));

        // 调用：由乙改为甲
        shareService.updateQueryAnswer(verifyQuery(), buildUpdateReqVO("q_radio", choice("a")), ip);
        // 断言：编号变为可见，补充生成
        String code = (String) getAnswer().getAnswers().get("q_code");
        assertTrue(StrUtil.startWith(code, "BM-"), code);

        // 调用：再次修改
        shareService.updateQueryAnswer(verifyQuery(), buildUpdateReqVO("q_radio", choice("a")), ip);
        // 断言：保留已生成的编号
        assertEquals(code, getAnswer().getAnswers().get("q_code"));
    }

    @Test
    public void testUpdateQueryAnswer_forbidden() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createShareQuery();

        // 调用，并断言异常：只读、不可见的题目
        assertServiceException(() -> shareService.updateQueryAnswer(verifyQuery(), buildUpdateReqVO("q_name", "李四"), ip),
                SHARE_QUERY_FIELD_FORBIDDEN);
        assertServiceException(() -> shareService.updateQueryAnswer(verifyQuery(), buildUpdateReqVO("q_secret", "1"), ip),
                SHARE_QUERY_FIELD_FORBIDDEN);

        // 调用，并断言异常：触发甄别
        assertServiceException(() -> shareService.updateQueryAnswer(verifyQuery(), buildUpdateReqVO("q_radio", choice("c")), ip),
                SHARE_QUERY_VERSION_CHANGED);
        // 断言：答卷没有被修改
        assertAnswerNotUpdated();
    }

    @Test
    public void testUpdateQueryAnswer_hideOtherAnswer() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createShareQuery();
        // mock 数据：选甲后填写了补充说明，补充说明不可见
        TenantUtils.execute(TENANT_ID, () -> {
            answerMapper.updateById(new SurveyAnswerDO().setId(queryAnswer.getId())
                    .setAnswers(
                    map("q_radio", choice("a"), "q_name", "芋艿", "q_extra", "补充")));
        });

        // 调用，并断言异常：改选乙会隐藏并清空补充说明
        assertServiceException(() -> shareService.updateQueryAnswer(verifyQuery(), buildUpdateReqVO("q_radio", choice("b")), ip),
                SHARE_QUERY_VERSION_CHANGED);
        // 断言：原有的补充说明保留
        assertEquals("补充", getAnswer().getAnswers().get("q_extra"));
    }

    @Test
    public void testUpdateQueryAnswer_errorWithoutHiddenAnswer() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createShareQuery();
        // mock 方法（标题引用了不可见题目）
        when(versionService.getSchema(any(), any())).thenAnswer(invocation -> {
            SurveySchema schema = buildSchema();
            getQuestion(schema, "q_radio").setTitle("请选择{{q_secret}}");
            return schema;
        });

        // 调用，并断言异常：选项不存在
        ServiceException exception = assertThrows(ServiceException.class, () -> shareService.updateQueryAnswer(
                verifyQuery(), buildUpdateReqVO("q_radio", choice("not_exists")), ip));
        // 断言：提示中没有不可见题目的答案
        assertEquals(ANSWER_INVALID.getCode(), exception.getCode());
        assertFalse(exception.getMessage().contains("机密"));
        assertAnswerNotUpdated();
    }

    /**
     * 以负责人身份生成预览码
     */
    /**
     * 附件题开启身份证识别
     */
    private void mockOcrSchema() {
        when(versionService.getSchema(any(), eq(VERSION))).thenAnswer(invocation -> {
            tenantId.set(TenantContextHolder.getTenantId());
            SurveySchema schema = buildSchema();
            getQuestion(schema, "q_upload").setProps(map("ocr", map("enabled", true, "scene", "id_card")));
            return schema;
        });
    }

    private static SurveyShareOcrRecognizeReqVO buildOcrReqVO(SurveyDO survey, String questionKey) {
        byte[] content = Arrays.copyOf(new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A}, 100);
        SurveyShareOcrRecognizeReqVO reqVO = new SurveyShareOcrRecognizeReqVO();
        reqVO.setCode(survey.getCode());
        reqVO.setQuestionKey(questionKey);
        reqVO.setFile(new MockMultipartFile("file", "证件.png", "image/png", content));
        return reqVO;
    }

    private String createPreviewCode(SurveyDO survey) {
        when(permissionService.validateSurveyReadable(eq(survey.getId()), eq(OWNER_ID)))
                .thenReturn(TenantUtils.execute(OTHER_TENANT_ID, () -> surveyMapper.selectById(survey.getId())));
        return shareService.createPreviewCode(survey.getId(), OWNER_ID);
    }

    private SurveyDO createSurvey(SurveyDO survey) {
        TenantUtils.execute(OTHER_TENANT_ID, () -> {
            surveyMapper.insert(survey);
        });
        when(versionService.getVersion(survey.getId(), VERSION)).thenReturn(buildVersion(survey));
        return survey;
    }

    private void updateSurvey(SurveyDO updateObj) {
        TenantUtils.execute(OTHER_TENANT_ID, () -> {
            surveyMapper.updateById(updateObj);
        });
    }

    /**
     * 换取公开填报的凭证
     *
     * @param password 访问密码，没有门禁时为空
     */
    private String verifySurvey(SurveyDO survey, String password) {
        return shareService.verifySurvey(buildGateReqVO(survey).setPassword(password), null, ip, USER_AGENT).getShareToken();
    }

    private String verifyRespondent(SurveyDO survey, String extKey) {
        return shareService.verifySurvey(buildGateReqVO(survey).setExtKey(extKey), null, ip, USER_AGENT).getShareToken();
    }

    private static SurveyDO buildWechatSurvey() {
        return buildSurvey(new SurveyDO.Collect().setWechatAuthEnabled(true).setPassword("123456"));
    }

    private static SurveyShareWechatVerifyReqVO buildWechatVerifyReqVO(SurveyDO survey) {
        return new SurveyShareWechatVerifyReqVO().setCode(survey.getCode()).setWechatCode("code").setWechatState("state")
                .setRedirectUri(REDIRECT_URI);
    }

    /**
     * 换取微信授权的凭证
     */
    private String verifyWechat(SurveyDO survey) {
        return shareService.verifyWechat(buildWechatVerifyReqVO(survey), WECHAT_USER_AGENT).getShareToken();
    }

    /**
     * 微信授权后，再通过填写门禁
     */
    private String verifyWechatSurvey(SurveyDO survey) {
        return shareService.verifySurvey(buildGateReqVO(survey), verifyWechat(survey), ip, WECHAT_USER_AGENT).getShareToken();
    }

    private void mockWechatMp() {
        when(socialClientApi.getAvailableSocialTypeList(eq(UserTypeEnum.MEMBER.getValue())))
                .thenReturn(Collections.singletonList(SocialTypeEnum.WECHAT_MP.getType()));
    }

    private void mockSocialUser(String openid, String nickname) {
        when(socialUserApi.getSocialUserByCode(eq(UserTypeEnum.MEMBER.getValue()), eq(SocialTypeEnum.WECHAT_MP.getType()),
                eq("code"), eq("state"), eq(REDIRECT_URI))).thenReturn(new SocialUserRespDTO(openid, nickname, null, null));
    }

    private SurveyShareToken getSession(String shareToken) {
        return shareTokenRedisDAO.get(shareToken);
    }

    private SurveyRespondentDO mockRespondent(SurveyDO survey, Long id, String extKey) {
        SurveyRespondentDO respondent = new SurveyRespondentDO().setId(id).setExtKey(extKey).setExtName("张三")
                .setSubmitCount(0).setSource(SurveyRespondentSourceEnum.ASSIGNED.getSource());
        when(respondentService.getRespondentByExtKey(eq(survey.getId()), eq(extKey))).thenReturn(respondent);
        return respondent;
    }

    /**
     * 断言执行后，凭证的过期时间重新计算
     */
    private void assertRenewed(String shareToken, Runnable runnable) {
        String key = String.format(SHARE_TOKEN, shareToken);
        stringRedisTemplate.expire(key, Duration.ofMinutes(1));
        runnable.run();
        assertTrue(stringRedisTemplate.getExpire(key) > Duration.ofHours(23).getSeconds());
    }

    private static SurveyShareDraftSaveReqVO buildDraftReqVO() {
        return new SurveyShareDraftSaveReqVO().setVersion(VERSION).setAnswers(map("q_name", "张三")).setDuration(60);
    }

    private static SurveyShareSmsCodeSendReqVO buildSmsCodeSendReqVO() {
        return new SurveyShareSmsCodeSendReqVO().setQuestionKey("q_mobile").setMobile("13800138000");
    }

    private static SurveyDO.Channel buildChannel(String code, Boolean enabled) {
        return new SurveyDO.Channel().setCode(code).setName("渠道 " + code).setEnabled(enabled);
    }

    private static SurveyShareGateReqVO buildGateReqVO(SurveyDO survey) {
        return new SurveyShareGateReqVO().setCode(survey.getCode());
    }

    @Test
    public void testGetSyncFields_success() {
        // mock 数据：内部问卷同样可以拉取
        SurveyDO survey = createSurvey(buildSyncSurvey().setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode()));
        SurveyQuestion radio = question("q_radio", "radio", "<p>选择</p>").setOptions(new ArrayList<>(Arrays.asList(
                option("a", "甲"), option("b", "乙"))));
        SurveyMergedQuestionRespBO merged = new SurveyMergedQuestionRespBO().setQuestion(radio).setRemoved(false);
        merged.getRemovedOptionKeys().add("b");
        SurveyQuestion matrix = question("q_matrix", "matrix_radio", "评价")
                .setRows(Collections.singletonList(new SurveyAxis().setKey("r1").setLabel("服务")))
                .setCols(Collections.singletonList(new SurveyAxis().setKey("c1").setLabel("满意")));
        // mock 方法
        Map<String, SurveyMergedQuestionRespBO> questionMap = new LinkedHashMap<>();
        questionMap.put("q_radio", merged);
        questionMap.put("q_matrix", new SurveyMergedQuestionRespBO().setQuestion(matrix).setRemoved(true));
        when(versionService.getMergedQuestionMap(eq(survey.getId()))).thenReturn(questionMap);
        when(versionService.getPublishedTitle(any())).thenReturn("线上标题");

        // 调用：请求没有租户上下文
        SurveyOpenSyncFieldsRespVO respVO = shareService.getSyncFields(survey.getCode(), SYNC_API_KEY, ip);
        // 断言：问卷
        assertEquals(survey.getId(), respVO.getSurveyId());
        assertEquals(survey.getCode(), respVO.getCode());
        assertEquals("线上标题", respVO.getTitle());
        assertEquals(VERSION, respVO.getVersion());
        assertFalse(respVO.getAnonymous());
        assertNull(TenantContextHolder.getTenantId());
        // 断言：题目
        assertEquals(2, respVO.getFields().size());
        SurveyOpenSyncFieldsRespVO.Field radioField = respVO.getFields().get(0);
        assertEquals("q_radio", radioField.getKey());
        assertEquals("选择", radioField.getTitle());
        assertEquals("radio", radioField.getType());
        assertFalse(radioField.getRemoved());
        assertEquals(Arrays.asList(new SurveyOpenSyncFieldsRespVO.Option("a", "甲"),
                new SurveyOpenSyncFieldsRespVO.Option("b", "乙（已删除）")), radioField.getOptions());
        SurveyOpenSyncFieldsRespVO.Field matrixField = respVO.getFields().get(1);
        assertTrue(matrixField.getRemoved());
        assertEquals(Collections.singletonList(new SurveyOpenSyncFieldsRespVO.Option("r1", "服务")), matrixField.getRows());
        assertEquals(Collections.singletonList(new SurveyOpenSyncFieldsRespVO.Option("c1", "满意")), matrixField.getCols());
    }

    @Test
    public void testGetSyncFields_status() {
        // mock 数据
        SurveyDO draft = createSurvey(buildSyncSurvey().setStatus(SurveyStatusEnum.DRAFT.getStatus()).setVersion(null));
        SurveyDO paused = createSurvey(buildSyncSurvey().setStatus(SurveyStatusEnum.PAUSED.getStatus()));
        SurveyDO recycled = createSurvey(buildSyncSurvey().setStatus(SurveyStatusEnum.RECYCLED.getStatus()));
        SurveyDO deleted = createSurvey(buildSyncSurvey());
        TenantUtils.execute(OTHER_TENANT_ID, () -> {
            surveyMapper.deleteById(deleted.getId());
        });

        // 调用，并断言：草稿返回空的题目，已暂停可以拉取
        assertTrue(shareService.getSyncFields(draft.getCode(), SYNC_API_KEY, ip).getFields().isEmpty());
        assertEquals(paused.getId(), shareService.getSyncFields(paused.getCode(), SYNC_API_KEY, ip).getSurveyId());

        // 调用，并断言异常：不存在、在回收站中、已删除
        assertServiceException(() -> shareService.getSyncFields("notExists", SYNC_API_KEY, ip), SHARE_CODE_INVALID);
        assertServiceException(() -> shareService.getSyncFields(recycled.getCode(), SYNC_API_KEY, ip), SHARE_CODE_INVALID);
        assertServiceException(() -> shareService.getSyncFields(deleted.getCode(), SYNC_API_KEY, ip), SHARE_CODE_INVALID);

        // mock 方法：租户停用
        doThrow(new ServiceException(1, "租户已停用")).when(tenantCommonApi).validateTenant(eq(OTHER_TENANT_ID));

        // 调用，并断言异常
        assertServiceException(() -> shareService.getSyncFields(paused.getCode(), SYNC_API_KEY, ip), SHARE_CODE_INVALID);
    }

    @Test
    public void testGetSyncAnswerPage_success() {
        // mock 数据：两个问卷各有一份有效答卷，另有一份作废的
        SurveyDO survey = createSurvey(buildSyncSurvey());
        SurveyDO otherSurvey = createSurvey(buildSyncSurvey());
        SurveyAnswerDO answer = buildAnswer(survey.getId(), "q_radio", choice("a"), "q_name", "芋艿");
        TenantUtils.execute(OTHER_TENANT_ID, () -> {
            answerMapper.insert(answer);
            answerMapper.insert(buildAnswer(survey.getId()).setStatus(SurveyAnswerStatusEnum.INVALID.getStatus()));
            answerMapper.insert(buildAnswer(otherSurvey.getId()));
        });

        // 调用
        PageResult<SurveyOpenSyncAnswerRespVO> pageResult = shareService.getSyncAnswerPage(
                buildSyncPageReqVO(survey), SYNC_API_KEY, ip);
        // 断言：在问卷所属租户内查询，只返回该问卷的有效答卷
        assertEquals(1, pageResult.getTotal());
        SurveyOpenSyncAnswerRespVO respVO = pageResult.getList().get(0);
        assertEquals(answer.getId(), respVO.getId());
        assertEquals(map("q_radio", "甲", "q_name", "芋艿"), respVO.getAnswerTexts());
        assertEquals(OTHER_TENANT_ID, tenantId.get());
        assertNull(TenantContextHolder.getTenantId());
    }

    @Test
    public void testGetSyncAnswerPage_unauthorized() {
        // mock 数据：已开启、已关闭、从未开启
        SurveyDO survey = createSurvey(buildSyncSurvey());
        SurveyDO disabled = createSurvey(buildSurvey(new SurveyDO.Collect().setSyncApiEnabled(false).setSyncApiKey(SYNC_API_KEY)));
        SurveyDO unset = createSurvey(buildSurvey(new SurveyDO.Collect()));

        // 调用，并断言异常：密钥为空、不正确，或未开启
        assertServiceException(() -> shareService.getSyncAnswerPage(buildSyncPageReqVO(survey), null, ip),
                OPEN_SYNC_API_UNAUTHORIZED);
        assertServiceException(() -> shareService.getSyncAnswerPage(buildSyncPageReqVO(survey), "wrong", ip),
                OPEN_SYNC_API_UNAUTHORIZED);
        assertServiceException(() -> shareService.getSyncAnswerPage(buildSyncPageReqVO(disabled), SYNC_API_KEY, ip),
                OPEN_SYNC_API_UNAUTHORIZED);
        assertServiceException(() -> shareService.getSyncAnswerPage(buildSyncPageReqVO(unset), null, ip),
                OPEN_SYNC_API_UNAUTHORIZED);
    }

    @Test
    public void testGetSyncFields_rateLimited() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSyncSurvey());

        // 调用：失败 9 次后成功一次，清除失败次数
        for (int i = 0; i < 9; i++) {
            assertServiceException(() -> shareService.getSyncFields(survey.getCode(), "wrong", ip), OPEN_SYNC_API_UNAUTHORIZED);
        }
        shareService.getSyncFields(survey.getCode(), SYNC_API_KEY, ip);

        // 调用，并断言异常：重新计数，失败 10 次后锁定，密钥正确也不能拉取
        for (int i = 0; i < 10; i++) {
            assertServiceException(() -> shareService.getSyncFields(survey.getCode(), "wrong", ip), OPEN_SYNC_API_UNAUTHORIZED);
        }
        assertServiceException(() -> shareService.getSyncFields(survey.getCode(), SYNC_API_KEY, ip), SHARE_RATE_LIMITED);
        assertServiceException(() -> shareService.getSyncAnswerPage(buildSyncPageReqVO(survey), SYNC_API_KEY, ip),
                SHARE_RATE_LIMITED);

        // 调用，并断言：其它 IP 不受影响
        assertNotNull(shareService.getSyncFields(survey.getCode(), SYNC_API_KEY, randomIp()));
    }

    @Test
    public void testGetReport_success() {
        // mock 数据：内部问卷设置了密码，已暂停的问卷没有密码
        SurveyDO internal = createSurvey(buildReportSurvey(REPORT_PASSWORD).setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode()));
        SurveyDO paused = createSurvey(buildReportSurvey(null).setStatus(SurveyStatusEnum.PAUSED.getStatus()));

        // 调用：请求没有租户上下文
        SurveyShareReportRespVO respVO = shareService.getReport(internal.getCode());
        // 断言：不返回密码，不累计浏览数
        assertEquals(internal.getCode(), respVO.getCode());
        assertEquals(versionService.getVersion(internal.getId(), VERSION).getTitle(), respVO.getTitle());
        assertFalse(respVO.getAnonymous());
        assertTrue(respVO.getHasPassword());
        assertFalse(JsonUtils.toJsonString(respVO).contains(REPORT_PASSWORD));
        assertNull(TenantContextHolder.getTenantId());
        TenantUtils.execute(OTHER_TENANT_ID, () -> {
            assertEquals(internal.getViewCount(), surveyMapper.selectById(internal.getId()).getViewCount());
        });

        // 调用，并断言
        assertFalse(shareService.getReport(paused.getCode()).getHasPassword());
    }

    @Test
    public void testGetReport_closed() {
        // mock 数据：从未设置、已关闭
        SurveyDO unset = createSurvey(buildSurvey(new SurveyDO.Collect()));
        SurveyDO closed = createSurvey(buildSurvey(new SurveyDO.Collect().setReportShareEnabled(false)
                .setReportSharePassword(REPORT_PASSWORD)));

        // 调用，并断言异常：密码正确也不能查看
        for (SurveyDO survey : Arrays.asList(unset, closed)) {
            assertServiceException(() -> shareService.getReport(survey.getCode()), SHARE_REPORT_CLOSED);
            assertServiceException(() -> verifyReport(survey, REPORT_PASSWORD), SHARE_REPORT_CLOSED);
        }
        verify(statisticsService, never()).getPublicReport(any());
    }

    @Test
    public void testGetReport_status() {
        // mock 数据
        SurveyDO draft = createSurvey(buildReportSurvey(null).setStatus(SurveyStatusEnum.DRAFT.getStatus()).setVersion(null));
        SurveyDO recycled = createSurvey(buildReportSurvey(null).setStatus(SurveyStatusEnum.RECYCLED.getStatus()));
        SurveyDO survey = createSurvey(buildReportSurvey(null));

        // 调用，并断言异常：不存在、未发布、在回收站中
        assertServiceException(() -> shareService.getReport("notExists"), SHARE_CODE_INVALID);
        assertServiceException(() -> shareService.getReport(draft.getCode()), SHARE_CODE_INVALID);
        assertServiceException(() -> shareService.getReport(recycled.getCode()), SHARE_CODE_INVALID);

        // mock 方法：租户停用
        doThrow(new ServiceException(1, "租户已停用")).when(tenantCommonApi).validateTenant(eq(OTHER_TENANT_ID));

        // 调用，并断言异常
        assertServiceException(() -> verifyReport(survey, null), SHARE_CODE_INVALID);
    }

    @Test
    public void testGetReportData_withoutPassword() {
        // mock 数据
        SurveyDO survey = createSurvey(buildReportSurvey(null));
        // mock 方法：有渠道分布、文本题的作答内容与高频词
        SurveyStatisticsReportRespBO report = buildReport();
        when(statisticsService.getPublicReport(argThat(item -> survey.getId().equals(item.getId())))).thenReturn(report);

        // 调用
        SurveyShareReportDataRespVO respVO = shareService.getReportData(verifyReport(survey, null));
        // 断言：聚合数据
        assertEquals(versionService.getVersion(survey.getId(), VERSION).getTitle(), respVO.getTitle());
        assertFalse(respVO.getAnonymous());
        assertEquals(5L, respVO.getAnswerCount());
        assertEquals(5L, respVO.getOverview().getAnswerCount());
        assertEquals(1, respVO.getTrend().size());
        assertNull(respVO.getEvaluation());
        // 断言：文本题只保留作答人数与可公开的高频词
        SurveyQuestionStatRespVO stat = respVO.getQuestions().get(0);
        assertEquals(5L, stat.getAnswerCount());
        assertNull(stat.getTexts());
        assertEquals(Collections.singletonList(new SurveyQuestionStatRespVO.WordItem("增加座位", 5L)), stat.getWords());
        // 断言：不包含作答原文、姓名、电话与渠道
        String json = JsonUtils.toJsonString(respVO);
        for (String secret : Arrays.asList("请联系张三", "张三", "13800138000", "内部推广")) {
            assertFalse(json.contains(secret), secret);
        }
    }

    @Test
    public void testGetReportData_password() {
        // mock 数据
        SurveyDO survey = createSurvey(buildReportSurvey(REPORT_PASSWORD));
        // mock 方法
        when(statisticsService.getPublicReport(any())).thenAnswer(invocation -> buildReport());

        // 调用，并断言异常：没有密码、密码错误
        assertServiceException(() -> verifyReport(survey, null), SHARE_PASSWORD_ERROR);
        assertServiceException(() -> verifyReport(survey, "wrong"), SHARE_PASSWORD_ERROR);
        verify(statisticsService, never()).getPublicReport(any());

        // 调用
        SurveyShareReportDataRespVO respVO = shareService.getReportData(verifyReport(survey, REPORT_PASSWORD));
        // 断言：不返回密码
        assertEquals(5L, respVO.getAnswerCount());
        assertFalse(JsonUtils.toJsonString(respVO).contains(REPORT_PASSWORD));
    }

    @Test
    public void testVerifyReport_rateLimited() {
        // mock 数据
        SurveyDO survey = createSurvey(buildReportSurvey(REPORT_PASSWORD));
        // 准备参数
        SurveyShareReportVerifyReqVO wrongReqVO = buildReportVerifyReqVO(survey, "wrong");
        SurveyShareReportVerifyReqVO reqVO = buildReportVerifyReqVO(survey, REPORT_PASSWORD);

        // 调用：失败 9 次后成功一次，清除失败次数
        for (int i = 0; i < 9; i++) {
            assertServiceException(() -> shareService.verifyReport(wrongReqVO, ip), SHARE_PASSWORD_ERROR);
        }
        shareService.verifyReport(reqVO, ip);

        // 调用，并断言异常：重新计数，失败 10 次后锁定 15 分钟，密码正确也不能查看
        for (int i = 0; i < 10; i++) {
            assertServiceException(() -> shareService.verifyReport(wrongReqVO, ip), SHARE_PASSWORD_ERROR);
        }
        assertServiceException(() -> shareService.verifyReport(reqVO, ip), SHARE_RATE_LIMITED);
        // 断言：锁定时长
        Long expire = stringRedisTemplate.getExpire(String.format(SHARE_FAIL, "report", survey.getId() + ":" + ip));
        assertTrue(expire > 14 * 60 && expire <= 15 * 60, String.valueOf(expire));

        // 调用，并断言：其它 IP 不受影响
        assertNotNull(shareService.verifyReport(reqVO, randomIp()));
    }

    @Test
    public void testReportToken_changed() {
        // mock 数据
        SurveyDO survey = createSurvey(buildReportSurvey(null));
        String publicToken = verifyReport(survey, null);

        // mock 数据：设置了密码
        updateSurvey(new SurveyDO().setId(survey.getId()).setCollect(buildReportSurvey(REPORT_PASSWORD).getCollect()));

        // 调用，并断言异常
        assertServiceException(() -> shareService.getReportData(publicToken), SHARE_PASSWORD_CHANGED);

        // mock 数据：取消了密码
        String passwordToken = verifyReport(survey, REPORT_PASSWORD);
        updateSurvey(new SurveyDO().setId(survey.getId()).setCollect(buildReportSurvey(null).getCollect()));

        // 调用，并断言异常：需要重新换取凭证
        assertServiceException(() -> shareService.getReportData(passwordToken), SHARE_TOKEN_INVALID);

        // mock 数据：关闭了公开统计报表
        updateSurvey(new SurveyDO().setId(survey.getId()).setCollect(new SurveyDO.Collect().setReportShareEnabled(false)));

        // 调用，并断言异常
        assertServiceException(() -> shareService.getReportData(publicToken), SHARE_REPORT_CLOSED);
        // 断言：没有查询统计数据
        verify(statisticsService, never()).getPublicReport(any());
    }

    /**
     * 构建已开启公开统计报表的问卷
     */
    private static SurveyDO buildReportSurvey(String password) {
        return buildSurvey(new SurveyDO.Collect().setReportShareEnabled(true).setReportSharePassword(password));
    }

    private static SurveyShareReportVerifyReqVO buildReportVerifyReqVO(SurveyDO survey, String password) {
        return new SurveyShareReportVerifyReqVO().setCode(survey.getCode()).setPassword(password);
    }

    /**
     * 换取公开统计报表的凭证
     *
     * @param password 访问密码，没有设置时为空
     */
    private String verifyReport(SurveyDO survey, String password) {
        return shareService.verifyReport(buildReportVerifyReqVO(survey, password), ip).getShareToken();
    }

    /**
     * 构建统计报告：一道文本题，包含作答内容与高频词
     */
    private static SurveyStatisticsReportRespBO buildReport() {
        SurveyStatisticsOverviewRespVO overview = new SurveyStatisticsOverviewRespVO().setAnonymous(false).setAnswerCount(5L)
                .setChannels(Collections.singletonList(new SurveyStatisticsOverviewRespVO.Item("inner", "内部推广", 5L)));
        SurveyQuestionStatRespVO stat = new SurveyQuestionStatRespVO().setQuestionKey("q_name").setAnswerCount(5L)
                .setTexts(Collections.singletonList(new SurveyTextStatRespVO(1L, "请联系张三", LocalDateTime.now())))
                .setWords(Arrays.asList(new SurveyQuestionStatRespVO.WordItem("增加座位", 5L),
                        new SurveyQuestionStatRespVO.WordItem("13800138000", 3L),
                        new SurveyQuestionStatRespVO.WordItem("张三", 1L)));
        return new SurveyStatisticsReportRespBO().setOverview(overview).setQuestions(Collections.singletonList(stat))
                .setTrends(Collections.singletonList(new SurveyStatisticsTrendRespVO(LocalDateTime.now(), 5L)));
    }

    /**
     * 构建已开启数据同步 API 的问卷
     */
    private static SurveyDO buildSyncSurvey() {
        return buildSurvey(new SurveyDO.Collect().setSyncApiEnabled(true).setSyncApiKey(SYNC_API_KEY));
    }

    private static SurveyOpenSyncAnswerPageReqVO buildSyncPageReqVO(SurveyDO survey) {
        return new SurveyOpenSyncAnswerPageReqVO().setCode(survey.getCode());
    }

    /**
     * 准备公开查询：按姓名查询；q_name 可见，q_radio 可修改，q_extra 与 q_secret 不可见
     */
    private void createShareQuery() {
        querySurvey = buildSurvey(new SurveyDO.Collect()).setAnswerCount(1);
        queryCode = querySurvey.getCode() + "_a1b2c3d4e5";
        saveShareQuery(true, map2("q_name", 1, "q_radio", 2, "q_secret", 0), "q_name");
        TenantUtils.execute(TENANT_ID, () -> {
            surveyMapper.insert(querySurvey);
            quotaA = buildQuota(querySurvey.getId(), SurveySlotKeyUtils.option("q_radio", "a"), 1, 0);
            quotaB = buildQuota(querySurvey.getId(), SurveySlotKeyUtils.option("q_radio", "b"), 1, 1);
            optionQuotaMapper.insertBatch(Arrays.asList(quotaA, quotaB));
            queryAnswer = buildAnswer(querySurvey.getId(), "q_radio", choice("b"), "q_name", "芋艿", "q_secret", "机密");
            answerMapper.insert(queryAnswer);
        });
        when(versionService.getVersion(any(), any())).thenReturn(buildVersion(querySurvey));
    }

    private void assertUpdateNotExists(SurveyShareQueryUpdateReqVO reqVO) {
        // 每次更换 IP，避免触发锁定
        assertServiceException(() -> shareService.updateQueryAnswer(verifyQuery(), reqVO, randomIp()), ANSWER_NOT_EXISTS);
    }

    /**
     * 断言答案与名额都没有变化
     */
    private void assertAnswerNotUpdated() {
        assertEquals(JsonUtils.toJsonString(queryAnswer.getAnswers()), JsonUtils.toJsonString(getAnswer().getAnswers()));
        assertEquals(0, getUsedCount(quotaA));
        assertEquals(1, getUsedCount(quotaB));
    }

    private void saveShareQuery(boolean allowUpdate, Map<String, Integer> fields, String... conditionKeys) {
        querySurvey.setShareQueries(Collections.singletonList(new SurveyDO.ShareQuery().setQueryCode(queryCode).setName("查询")
                .setEnabled(true).setPassword("123456").setConditionKeys(Arrays.asList(conditionKeys))
                .setFields(fields).setAllowUpdate(allowUpdate)));
    }

    private void updateShareQuery(boolean allowUpdate, Map<String, Integer> fields, String... conditionKeys) {
        saveShareQuery(allowUpdate, fields, conditionKeys);
        updateShareQueries();
    }

    private void updateShareQueries() {
        TenantUtils.execute(TENANT_ID, () -> {
            surveyMapper.updateById(new SurveyDO().setId(querySurvey.getId()).setShareQueries(querySurvey.getShareQueries()));
        });
    }

    private Long createAnswer(Integer version, Object... answers) {
        SurveyAnswerDO newAnswer = buildAnswer(querySurvey.getId(), answers).setId(null)
                .setClientAnswerId(IdUtil.fastUUID()).setVersion(version);
        TenantUtils.execute(TENANT_ID, () -> {
            answerMapper.insert(newAnswer);
        });
        return newAnswer.getId();
    }

    private static SurveyQuestion getQuestion(SurveySchema schema, String key) {
        return filterList(schema.getQuestions(), question -> key.equals(question.getKey())).get(0);
    }

    private static Map<String, Integer> map2(Object... values) {
        Map<String, Integer> result = new LinkedHashMap<>();
        map(values).forEach((key, value) -> result.put(key, (Integer) value));
        return result;
    }

    private SurveyShareQueryReqVO buildQueryReqVO(String name) {
        return new SurveyShareQueryReqVO().setConditions(map("q_name", name));
    }

    private SurveyShareQueryVerifyReqVO buildQueryVerifyReqVO(String password) {
        return new SurveyShareQueryVerifyReqVO().setQueryCode(queryCode).setPassword(password);
    }

    /**
     * 使用正确的密码换取公开查询的凭证
     */
    private String verifyQuery() {
        return verifyQuery("123456");
    }

    private String verifyQuery(String password) {
        // 每次更换 IP，不受其它用例步骤的失败次数影响
        return shareService.verifyQuery(buildQueryVerifyReqVO(password), randomIp()).getShareToken();
    }

    private SurveyShareQueryAnswerReqVO buildAnswerReqVO(Long answerId) {
        SurveyShareQueryAnswerReqVO reqVO = new SurveyShareQueryAnswerReqVO().setAnswerId(answerId);
        reqVO.setConditions(map("q_name", "芋艿"));
        return reqVO;
    }

    private SurveyShareQueryUpdateReqVO buildUpdateReqVO(Object... answers) {
        SurveyShareQueryUpdateReqVO reqVO = new SurveyShareQueryUpdateReqVO().setAnswers(map(answers));
        reqVO.setAnswerId(queryAnswer.getId());
        reqVO.setConditions(map("q_name", "芋艿"));
        return reqVO;
    }

    private SurveyAnswerDO getAnswer() {
        return TenantUtils.execute(TENANT_ID, () -> answerMapper.selectById(queryAnswer.getId()));
    }

    private Integer getUsedCount(SurveyOptionQuotaDO quota) {
        return TenantUtils.execute(TENANT_ID, () -> optionQuotaMapper.selectById(quota.getId()).getUsedCount());
    }

}
