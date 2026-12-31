package cn.iocoder.yudao.module.survey.service.share;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.biz.system.tenant.TenantCommonApi;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.framework.web.config.WebProperties;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyFormRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyOpenSyncAnswerPageReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyOpenSyncAnswerRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyOpenSyncFieldsRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareDraftSaveReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareGateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryAnswerDetailRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryAnswerReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryAnswerRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareQueryUpdateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareReportDataReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareReportDataRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareReportRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareSmsCodeSendReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareSubmitReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.share.vo.SurveyShareUploadReqVO;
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
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyIpLimitRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.share.SurveyPreviewTokenRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.share.SurveyShareFailRedisDAO;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyDraftSourceEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyCollectStateEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyIpLimitPeriodEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentSourceEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.framework.ai.core.SurveyAiClient;
import cn.iocoder.yudao.module.survey.framework.config.SurveyProperties;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyAxis;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlotKeyUtils;
import cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerQueryServiceImpl;
import cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerUpdateServiceImpl;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyMergedQuestionRespBO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveySubmitReqBO;
import cn.iocoder.yudao.module.survey.service.group.SurveyGroupService;
import cn.iocoder.yudao.module.survey.service.statistics.SurveyStatisticsService;
import cn.iocoder.yudao.module.survey.service.statistics.bo.SurveyStatisticsReportRespBO;
import cn.iocoder.yudao.module.survey.service.survey.SurveyOptionQuotaServiceImpl;
import cn.iocoder.yudao.module.survey.service.survey.SurveyPermissionService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyRespondentService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyServiceImpl;
import cn.iocoder.yudao.module.survey.service.survey.SurveyTestData;
import cn.iocoder.yudao.module.survey.service.survey.SurveyVersionService;
import cn.iocoder.yudao.module.survey.service.template.SurveyTemplateService;
import cn.iocoder.yudao.module.survey.service.webhook.SurveyWebhookLogService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.mail.MailSendApi;
import cn.iocoder.yudao.module.system.api.sms.SmsCodeApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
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
import static cn.iocoder.yudao.module.survey.dal.redis.RedisKeyConstants.PREVIEW_TOKEN;
import static cn.iocoder.yudao.module.survey.dal.redis.RedisKeyConstants.SHARE_FAIL;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.survey.service.answer.SurveySubmitTestData.*;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.OTHER_TENANT_ID;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.OWNER_ID;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.TENANT_ID;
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
        SurveyIpLimitRedisDAO.class, SurveyAnswerDraftRedisDAO.class, SurveyPreviewTokenRedisDAO.class, SurveyProperties.class, SurveyTestData.TenantConfiguration.class})
@ImportAutoConfiguration(MybatisPlusJoinAutoConfiguration.class) // 基类未引入，连表查询按返回类型映射时需要
@MockitoBean(types = {SurveyWebhookLogService.class, SurveyGroupService.class, SurveyTemplateService.class, SurveyAiClient.class, AdminUserApi.class,
        DeptApi.class, FileApi.class, MailSendApi.class, SmsCodeApi.class, WebProperties.class})
@TestPropertySource(properties = "spring.servlet.multipart.max-file-size=16MB")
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
    private SurveyOptionQuotaMapper optionQuotaMapper;
    @Resource
    private StringRedisTemplate stringRedisTemplate;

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
        assertServiceException(() -> shareService.getForm(buildGateReqVO(survey), ip), SHARE_CODE_INVALID);
    }

    @Test
    public void testChannel_disabled() {
        // mock 数据：渠道 wechat 已停用；使用密码访问，用于验证渠道先于门禁校验
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setPassword("123456"))
                .setAccessMode(SurveyAccessModeEnum.PASSWORD.getMode())
                .setChannels(Collections.singletonList(buildChannel("wechat", false))));
        // 准备参数
        SurveyShareGateReqVO gateReqVO = buildGateReqVO(survey).setChannelCode("wechat");
        SurveyShareUploadReqVO uploadReqVO = new SurveyShareUploadReqVO();
        uploadReqVO.setCode(survey.getCode()).setChannelCode("wechat");
        SurveyShareSmsCodeSendReqVO smsReqVO = buildSmsCodeSendReqVO(survey);
        smsReqVO.setChannelCode("wechat");
        SurveyShareDraftSaveReqVO draftReqVO = buildDraftReqVO(survey);
        draftReqVO.setChannelCode("wechat");

        // 调用，并断言异常
        assertServiceException(() -> shareService.getSurvey(survey.getCode(), "wechat", ip, deviceId), SHARE_CHANNEL_DISABLED);
        assertServiceException(() -> shareService.getForm(gateReqVO, ip), SHARE_CHANNEL_DISABLED);
        assertServiceException(() -> shareService.getQuota(gateReqVO, ip), SHARE_CHANNEL_DISABLED);
        assertServiceException(() -> shareService.uploadFile(uploadReqVO, ip), SHARE_CHANNEL_DISABLED);
        assertServiceException(() -> shareService.sendSmsCode(smsReqVO, ip), SHARE_CHANNEL_DISABLED);
        assertServiceException(() -> shareService.saveDraft(draftReqVO, ip), SHARE_CHANNEL_DISABLED);
        assertServiceException(() -> shareService.deleteDraft(gateReqVO, ip), SHARE_CHANNEL_DISABLED);
        // 断言：没有累计浏览数
        assertEquals(0, TenantUtils.execute(OTHER_TENANT_ID, () -> surveyMapper.selectById(survey.getId())).getViewCount());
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
            assertEquals(VERSION, shareService.getForm(buildGateReqVO(survey).setChannelCode(channelCode), ip).getVersion());
        }
    }

    @Test
    public void testGetForm_password() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()
                .setPassword("123456"))
                .setAccessMode(SurveyAccessModeEnum.PASSWORD.getMode()));
        SurveyShareGateReqVO reqVO = buildGateReqVO(survey);

        // 调用，并断言异常
        reqVO.setPassword("000000");
        assertServiceException(() -> shareService.getForm(reqVO, ip), SHARE_PASSWORD_ERROR);

        // 调用：密码正确
        reqVO.setPassword("123456");
        SurveyFormRespVO respVO = shareService.getForm(reqVO, ip);
        // 断言：不含计分规则
        assertNull(respVO.getSchema().getEvaluation());
        assertEquals(VERSION, respVO.getVersion());
        assertEquals(10, respVO.getMaxUploadMb());

        // 调用，并断言异常：连续错误后锁定，此时正确的密码也不放行
        reqVO.setPassword("000000");
        for (int i = 0; i < 9; i++) {
            assertServiceException(() -> shareService.getForm(reqVO, ip), SHARE_PASSWORD_ERROR);
        }
        reqVO.setPassword("123456");
        assertServiceException(() -> shareService.getForm(reqVO, ip), SHARE_RATE_LIMITED);
    }

    @Test
    public void testGetForm_whitelist() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect())
                .setAccessMode(SurveyAccessModeEnum.WHITELIST.getMode()).setPerRespondentLimit(1));
        // mock 方法
        SurveyRespondentDO respondent = new SurveyRespondentDO().setId(1L).setExtName("张三").setSubmitCount(0)
                .setSource(SurveyRespondentSourceEnum.ASSIGNED.getSource());
        when(respondentService.getRespondentByExtKey(eq(survey.getId()), eq("1001"))).thenReturn(respondent);
        when(respondentService.getRespondentByExtKey(eq(survey.getId()), eq("1002"))).thenReturn(
                new SurveyRespondentDO().setId(2L).setSubmitCount(0)
                        .setSource(SurveyRespondentSourceEnum.AUTO.getSource()));

        // 调用，并断言异常：未携带凭证、不在名单、已移出名单，提示相同
        for (String extKey : Arrays.asList(null, "1003", "1002")) {
            assertServiceException(() -> shareService.getForm(buildGateReqVO(survey).setExtKey(extKey), ip),
                    SHARE_IDENTITY_INVALID);
        }

        // 调用，并断言：手工填写凭证时去除首尾空格
        assertEquals(VERSION, shareService.getForm(buildGateReqVO(survey).setExtKey(" 1001 "), ip).getVersion());

        // 调用，并断言：专属链接中的凭证优先
        SurveyShareGateReqVO linkReqVO = buildGateReqVO(survey).setExtKey("1003");
        linkReqVO.setK("1001");
        assertEquals(VERSION, shareService.getForm(linkReqVO, ip).getVersion());

        // 调用，并断言异常：已达限填次数
        respondent.setSubmitCount(1);
        assertServiceException(() -> shareService.getForm(linkReqVO, ip), SHARE_LIMIT_EXCEEDED);
    }

    @Test
    public void testGetForm_organizationSelect() {
        // mock 数据：发布后改为公开填写，线上版本仍包含成员选择题
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        SurveySchema schema = buildSchema();
        schema.getQuestions().add(question("q_user", "user_select", "负责人"));
        when(versionService.getSchema(any(), any())).thenReturn(schema);

        // 调用，并断言异常
        assertServiceException(() -> shareService.getForm(buildGateReqVO(survey), ip), SHARE_QUESTION_NOT_SUPPORTED);
    }

    @Test
    public void testSendSmsCode_success() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setPassword("123456"))
                .setAccessMode(SurveyAccessModeEnum.PASSWORD.getMode()));
        SurveyShareSmsCodeSendReqVO reqVO = buildSmsCodeSendReqVO(survey);
        // mock 方法：记录执行时的租户
        AtomicReference<Long> sendTenantId = new AtomicReference<>();
        doAnswer(invocation -> {
            sendTenantId.set(TenantContextHolder.getTenantId());
            return null;
        }).when(answerUpdateService).sendSmsCode(any(), any(), any(), any());

        // 调用，并断言异常：密码不正确
        reqVO.setPassword("000000");
        assertServiceException(() -> shareService.sendSmsCode(reqVO, ip), SHARE_PASSWORD_CHANGED);
        verify(answerUpdateService, never()).sendSmsCode(any(), any(), any(), any());

        // 调用
        reqVO.setPassword("123456");
        shareService.sendSmsCode(reqVO, ip);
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
        assertServiceException(() -> shareService.sendSmsCode(buildSmsCodeSendReqVO(internal), ip), SHARE_CODE_INVALID);
        assertServiceException(() -> shareService.sendSmsCode(buildSmsCodeSendReqVO(paused), ip),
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

        // 调用：更换手机号同样计数
        for (int i = 0; i < 10; i++) {
            shareService.sendSmsCode(buildSmsCodeSendReqVO(survey).setMobile("1380013800" + i), ip);
        }
        // 调用，并断言异常：达到上限
        assertServiceException(() -> shareService.sendSmsCode(buildSmsCodeSendReqVO(survey), ip), SHARE_RATE_LIMITED);
        verify(answerUpdateService, times(10)).sendSmsCode(any(), any(), any(), any());

        // 调用：其它 IP、其它问卷不受影响
        shareService.sendSmsCode(buildSmsCodeSendReqVO(survey), randomIp());
        shareService.sendSmsCode(buildSmsCodeSendReqVO(otherSurvey), ip);
        // 断言
        verify(answerUpdateService, times(12)).sendSmsCode(any(), any(), any(), any());
    }

    @Test
    public void testUploadFile_version() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        // 准备参数
        SurveyShareUploadReqVO reqVO = new SurveyShareUploadReqVO();
        reqVO.setCode(survey.getCode());
        reqVO.setVersion(VERSION);
        reqVO.setQuestionKey("q_upload");

        // 调用
        shareService.uploadFile(reqVO, ip);
        // 断言：按打开表单时的版本校验附件
        verify(answerUpdateService).uploadFile(any(), eq(VERSION), eq("q_upload"), any());
    }

    @Test
    public void testSubmit() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setPassword("123456"))
                .setAccessMode(SurveyAccessModeEnum.PASSWORD.getMode()));
        // 准备参数
        SurveyShareSubmitReqVO reqVO = new SurveyShareSubmitReqVO();
        reqVO.setCode(survey.getCode());
        reqVO.setVersion(VERSION);
        reqVO.setClientAnswerId("client-1");
        reqVO.setPassword("000000");

        // 调用，并断言异常：打开表单后密码被修改
        assertServiceException(() -> shareService.submit(reqVO, ip, "agent", deviceId), SHARE_PASSWORD_CHANGED);
        verify(answerUpdateService, never()).submit(any());

        // 调用
        reqVO.setPassword("123456");
        reqVO.setAutoSubmit(true);
        reqVO.setSmsCodes(Collections.singletonMap("q_mobile", "1024"));
        shareService.submit(reqVO, ip, "agent", deviceId);
        // 断言
        ArgumentCaptor<SurveySubmitReqBO> captor = ArgumentCaptor.forClass(SurveySubmitReqBO.class);
        verify(answerUpdateService).submit(captor.capture());
        assertEquals(survey.getId(), captor.getValue().getSurvey().getId());
        assertEquals("client-1", captor.getValue().getClientAnswerId());
        assertEquals(VERSION, captor.getValue().getVersion());
        assertEquals(ip, captor.getValue().getUserIp());
        assertEquals(deviceId, captor.getValue().getDeviceId());
        assertTrue(captor.getValue().getAutoSubmit());
        assertEquals("1024", captor.getValue().getSmsCodes().get("q_mobile"));
        assertNull(captor.getValue().getUserId());
        // 断言：没有开启滑块验证时，不传入校验逻辑
        assertNull(captor.getValue().getCaptchaValidator());
    }

    @Test
    public void testSubmit_captcha() {
        // mock 数据：开启了滑块验证
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setCaptchaEnabled(true)));
        // 准备参数
        SurveyShareSubmitReqVO reqVO = new SurveyShareSubmitReqVO();
        reqVO.setCode(survey.getCode());
        reqVO.setCaptchaVerification("token");
        // mock 方法
        when(captchaService.verification(any())).thenReturn(new ResponseModel());

        // 调用
        shareService.submit(reqVO, ip, "agent", deviceId);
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
        reqVO.setCode(survey.getCode());
        // mock 方法
        doThrow(exception(SHARE_LIMIT_EXCEEDED)).when(answerUpdateService).submit(any());

        // 调用，并断言异常：切换租户后保持原错误码
        assertServiceException(() -> shareService.submit(reqVO, ip, "", deviceId), SHARE_LIMIT_EXCEEDED);
    }

    @Test
    public void testSaveDraft_whitelist() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setTempSaveEnabled(true))
                .setAccessMode(SurveyAccessModeEnum.WHITELIST.getMode()));
        // mock 方法
        when(respondentService.getRespondentByExtKey(eq(survey.getId()), eq("1001"))).thenReturn(
                new SurveyRespondentDO().setId(1L).setSubmitCount(0)
                        .setSource(SurveyRespondentSourceEnum.ASSIGNED.getSource()));
        // 准备参数
        SurveyShareDraftSaveReqVO reqVO = buildDraftReqVO(survey);
        SurveyShareGateReqVO gateReqVO = buildGateReqVO(survey).setExtKey("1001");

        // 调用，并断言异常：不在名单
        reqVO.setExtKey("1002");
        assertServiceException(() -> shareService.saveDraft(reqVO, ip), SHARE_IDENTITY_INVALID);

        // 调用
        reqVO.setExtKey("1001");
        shareService.saveDraft(reqVO, ip);
        // 断言：换设备后，用相同的凭证恢复
        SurveyFormRespVO respVO = shareService.getForm(gateReqVO, randomIp());
        assertTrue(respVO.getTempSaveEnabled());
        assertEquals(SurveyDraftSourceEnum.DRAFT.getSource(), respVO.getDraftSource());
        assertEquals(map("q_name", "张三"), respVO.getDraftAnswers());
        assertEquals(60, respVO.getDraftDuration());

        // 调用
        shareService.deleteDraft(gateReqVO, ip);
        // 断言
        assertNull(shareService.getForm(gateReqVO, ip).getDraftSource());
    }

    @Test
    public void testSaveDraft_public() {
        // mock 数据：公开问卷，残留了暂存开关
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setTempSaveEnabled(true)));

        // 调用，并断言异常：无法识别填写人
        assertServiceException(() -> shareService.saveDraft(buildDraftReqVO(survey), ip), SHARE_DRAFT_DISABLED);

        // 调用，并断言：表单不展示暂存
        assertFalse(shareService.getForm(buildGateReqVO(survey), ip).getTempSaveEnabled());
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
        String token = createPreviewToken(survey);

        // 调用：请求没有租户上下文
        SurveyFormRespVO respVO = shareService.getPreviewForm(token);
        // 断言：返回草稿内容，不含计分规则
        assertNull(respVO.getVersion());
        assertEquals("草稿标题", respVO.getTitle());
        assertFalse(respVO.getAnonymous());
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
        SurveyFormRespVO respVO = shareService.getPreviewForm(createPreviewToken(survey));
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
        String token = createPreviewToken(survey);
        String expiredToken = createPreviewToken(survey);
        String recycledToken = createPreviewToken(recycled);
        Long expire = stringRedisTemplate.getExpire(String.format(PREVIEW_TOKEN, token));
        stringRedisTemplate.delete(String.format(PREVIEW_TOKEN, expiredToken));

        // 断言：令牌 30 分钟后过期
        assertTrue(expire > 29 * 60 && expire <= 30 * 60);
        // 调用，并断言异常：不存在、已过期、问卷在回收站中
        assertServiceException(() -> shareService.getPreviewForm("notExists"), SHARE_CODE_INVALID);
        assertServiceException(() -> shareService.getPreviewForm(expiredToken), SHARE_CODE_INVALID);
        assertServiceException(() -> shareService.getPreviewForm(recycledToken), SHARE_CODE_INVALID);

        // mock 方法：租户停用
        doThrow(new ServiceException(1, "租户已停用")).when(tenantCommonApi).validateTenant(eq(OTHER_TENANT_ID));

        // 调用，并断言异常
        assertServiceException(() -> shareService.getPreviewForm(token), SHARE_CODE_INVALID);
    }

    @Test
    public void testCreatePreviewToken_noPermission() {
        // mock 方法
        when(permissionService.validateSurveyReadable(eq(1L), eq(OWNER_ID))).thenThrow(exception(SURVEY_NO_PERMISSION));

        // 调用，并断言异常
        assertServiceException(() -> shareService.createPreviewToken(1L, OWNER_ID), SURVEY_NO_PERMISSION);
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
    }

    @Test
    public void testGetQueryAnswerList_success() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createShareQuery();

        // 调用
        List<SurveyShareQueryAnswerRespVO> answerList = shareService.getQueryAnswerList(buildQueryReqVO("芋艿"), ip);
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
    public void testGetQueryAnswerList_updateForbidden() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createShareQuery();
        // mock 数据：不允许自助修改
        updateShareQuery(false, map2("q_name", 1, "q_radio", 2), "q_name");

        // 调用，并断言：不影响查看
        assertEquals(1, shareService.getQueryAnswerList(buildQueryReqVO("芋艿"), ip).size());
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
        assertTrue(shareService.getQueryAnswerList(buildQueryReqVO("芋艿"), ip).isEmpty());
    }

    @Test
    public void testGetQueryAnswerList_invalid() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createShareQuery();

        // 调用，并断言异常：条件未填、查询码不存在
        assertServiceException(() -> shareService.getQueryAnswerList(buildQueryReqVO(""), ip),
                SHARE_QUERY_CONDITION_REQUIRED);
        assertServiceException(() -> shareService.getQueryAnswerList(
                buildQueryReqVO("芋艿").setQueryCode(querySurvey.getCode() + "_x"), ip), SHARE_QUERY_INVALID);
        assertServiceException(() -> shareService.getQueryAnswerList(
                buildQueryReqVO("芋艿").setQueryCode("none_x"), ip), SHARE_QUERY_INVALID);

        // 调用，并断言：密码不正确与没有匹配的答卷一起计数
        assertTrue(shareService.getQueryAnswerList(buildQueryReqVO("芋艿").setPassword("0"), ip)
                .isEmpty());
        for (int i = 0; i < 4; i++) {
            assertTrue(shareService.getQueryAnswerList(buildQueryReqVO("芋"), ip).isEmpty());
        }

        // 调用，并断言异常：连续 5 次后锁定
        assertServiceException(() -> shareService.getQueryAnswerList(buildQueryReqVO("芋艿"), ip), SHARE_RATE_LIMITED);

        // 调用，并断言：其它 IP 不受影响
        assertEquals(1, shareService.getQueryAnswerList(buildQueryReqVO("芋艿"), randomIp()).size());
    }

    @Test
    public void testGetQueryAnswerList_passwordErrorSameAsEmpty() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createShareQuery();

        // 调用
        List<SurveyShareQueryAnswerRespVO> passwordErrorList = shareService.getQueryAnswerList(
                buildQueryReqVO("芋艿").setPassword("0"), ip);
        List<SurveyShareQueryAnswerRespVO> emptyList = shareService.getQueryAnswerList(buildQueryReqVO("芋"), ip);
        // 断言：都返回空列表
        assertEquals(Collections.emptyList(), passwordErrorList);
        assertEquals(Collections.emptyList(), emptyList);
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
        List<SurveyShareQueryAnswerRespVO> answerList = shareService.getQueryAnswerList(buildQueryReqVO("芋艿"), ip);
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
                buildQueryReqVO(name), randomIp());
        assertEquals(1, answerList.size());
        assertEquals(name, answerList.get(0).getAnswers().get("q_name"));

        // 调用，并断言：尾随空格、大小写不同、通配符均不命中
        for (String value : Arrays.asList(name + " ", name.toLowerCase(), name + "%")) {
            assertTrue(shareService.getQueryAnswerList(buildQueryReqVO(value), randomIp()).isEmpty());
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
                buildQueryReqVO("芋艿").setConditions(map("q_name", "芋艿", "q_radio", "a")), ip);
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
                buildQueryReqVO("").setConditions(map("q_radio", "b")), ip);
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
                buildAnswerReqVO(queryAnswer.getId()), ip);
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
        SurveyShareQueryAnswerDetailRespVO respVO = shareService.getQueryAnswer(buildAnswerReqVO(answerId), ip);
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
        assertServiceException(() -> shareService.getQueryAnswer(buildAnswerReqVO(queryAnswer.getId()), ip),
                SHARE_QUERY_UPDATE_FORBIDDEN);
    }

    @Test
    public void testGetQueryAnswer_notMatched() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createShareQuery();
        // mock 数据：其它人的答卷
        Long otherId = createAnswer(queryAnswer.getVersion(), "q_radio", choice("b"), "q_name", "李四");

        // 调用，并断言异常：密码、条件、答卷编号任一不符，提示相同
        SurveyShareQueryAnswerReqVO passwordReqVO = buildAnswerReqVO(queryAnswer.getId());
        passwordReqVO.setPassword("0");
        SurveyShareQueryAnswerReqVO conditionReqVO = buildAnswerReqVO(queryAnswer.getId());
        conditionReqVO.setConditions(map("q_name", "芋"));
        for (SurveyShareQueryAnswerReqVO reqVO : Arrays.asList(passwordReqVO, conditionReqVO,
                buildAnswerReqVO(otherId), buildAnswerReqVO(-1L), buildAnswerReqVO(-1L))) {
            assertServiceException(() -> shareService.getQueryAnswer(reqVO, ip), ANSWER_NOT_EXISTS);
        }

        // 调用，并断言异常：连续 5 次后锁定，与列表查询一起计数
        assertServiceException(() -> shareService.getQueryAnswer(buildAnswerReqVO(queryAnswer.getId()), ip),
                SHARE_RATE_LIMITED);
        assertServiceException(() -> shareService.getQueryAnswerList(buildQueryReqVO("芋艿"), ip), SHARE_RATE_LIMITED);
    }

    @Test
    public void testUpdateQueryAnswer_conditionReadonly() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createShareQuery();
        // mock 数据：旧配置将条件题设为可修改
        updateShareQuery(true, map2("q_name", 2, "q_radio", 2, "q_secret", 0), "q_name");

        // 调用，并断言：条件题按只读返回，其它题目的权限不变
        assertEquals(map2("q_name", 1, "q_radio", 2), shareService.getQueryAnswer(
                buildAnswerReqVO(queryAnswer.getId()), ip).getFields());

        // 调用，并断言异常：条件题不能修改
        assertServiceException(() -> shareService.updateQueryAnswer(buildUpdateReqVO("q_name", "李四"), ip),
                SHARE_QUERY_FIELD_FORBIDDEN);
        // 断言：答卷没有被修改
        assertAnswerNotUpdated();

        // 调用：修改其它题目
        shareService.updateQueryAnswer(buildUpdateReqVO("q_radio", choice("a")), ip);
        // 断言：条件题的答案保留
        assertEquals("芋艿", getAnswer().getAnswers().get("q_name"));
        assertEquals(1, getUsedCount(quotaA));
    }

    @Test
    public void testUpdateQueryAnswer_success() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createShareQuery();

        // 调用
        shareService.updateQueryAnswer(buildUpdateReqVO("q_radio", choice("a")), ip);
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
    public void testUpdateQueryAnswer_notMatched() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createShareQuery();
        // mock 数据：其它人的答卷
        Long otherId = createAnswer(queryAnswer.getVersion(), "q_radio", choice("b"), "q_name", "李四");

        // 调用，并断言异常：密码、条件、答卷编号任一不符，提示相同
        SurveyShareQueryUpdateReqVO passwordReqVO = buildUpdateReqVO("q_radio", choice("a"));
        passwordReqVO.setPassword("0");
        assertUpdateNotExists(passwordReqVO);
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
            assertServiceException(() -> shareService.updateQueryAnswer(reqVO, ip), ANSWER_NOT_EXISTS);
        }
        for (int i = 0; i < 2; i++) {
            assertTrue(shareService.getQueryAnswerList(buildQueryReqVO("芋"), ip).isEmpty());
        }

        // 调用，并断言异常：连续 5 次后锁定
        assertServiceException(() -> shareService.updateQueryAnswer(buildUpdateReqVO("q_radio", choice("a")), ip),
                SHARE_RATE_LIMITED);
    }

    @Test
    public void testUpdateQueryAnswer_notAllowed() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createShareQuery();
        // mock 数据：不允许自助修改
        updateShareQuery(false, map2("q_name", 1, "q_radio", 2), "q_name");

        // 调用，并断言异常
        assertServiceException(() -> shareService.updateQueryAnswer(buildUpdateReqVO("q_radio", choice("a")), ip),
                SHARE_QUERY_UPDATE_FORBIDDEN);
        // 断言：答卷没有被修改
        assertAnswerNotUpdated();
    }

    @Test
    public void testUpdateQueryAnswer_forbidden() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createShareQuery();

        // 调用，并断言异常：只读、不可见的题目
        assertServiceException(() -> shareService.updateQueryAnswer(buildUpdateReqVO("q_name", "李四"), ip),
                SHARE_QUERY_FIELD_FORBIDDEN);
        assertServiceException(() -> shareService.updateQueryAnswer(buildUpdateReqVO("q_secret", "1"), ip),
                SHARE_QUERY_FIELD_FORBIDDEN);

        // 调用，并断言异常：触发甄别
        assertServiceException(() -> shareService.updateQueryAnswer(buildUpdateReqVO("q_radio", choice("c")), ip),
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
        assertServiceException(() -> shareService.updateQueryAnswer(buildUpdateReqVO("q_radio", choice("b")), ip),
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
                buildUpdateReqVO("q_radio", choice("not_exists")), ip));
        // 断言：提示中没有不可见题目的答案
        assertEquals(ANSWER_INVALID.getCode(), exception.getCode());
        assertFalse(exception.getMessage().contains("机密"));
        assertAnswerNotUpdated();
    }

    /**
     * 以负责人身份生成预览令牌
     */
    private String createPreviewToken(SurveyDO survey) {
        when(permissionService.validateSurveyReadable(eq(survey.getId()), eq(OWNER_ID)))
                .thenReturn(TenantUtils.execute(OTHER_TENANT_ID, () -> surveyMapper.selectById(survey.getId())));
        return shareService.createPreviewToken(survey.getId(), OWNER_ID);
    }

    private SurveyDO createSurvey(SurveyDO survey) {
        TenantUtils.execute(OTHER_TENANT_ID, () -> {
            surveyMapper.insert(survey);
        });
        when(versionService.getVersion(survey.getId(), VERSION)).thenReturn(buildVersion(survey));
        return survey;
    }

    private static SurveyShareDraftSaveReqVO buildDraftReqVO(SurveyDO survey) {
        SurveyShareDraftSaveReqVO reqVO = new SurveyShareDraftSaveReqVO().setVersion(VERSION)
                .setAnswers(map("q_name", "张三")).setDuration(60);
        reqVO.setCode(survey.getCode());
        return reqVO;
    }

    private static SurveyShareSmsCodeSendReqVO buildSmsCodeSendReqVO(SurveyDO survey) {
        SurveyShareSmsCodeSendReqVO reqVO = new SurveyShareSmsCodeSendReqVO().setQuestionKey("q_mobile")
                .setMobile("13800138000");
        reqVO.setCode(survey.getCode());
        return reqVO;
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
            assertServiceException(() -> shareService.getReportData(buildReportDataReqVO(survey, REPORT_PASSWORD), ip),
                    SHARE_REPORT_CLOSED);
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
        assertServiceException(() -> shareService.getReportData(buildReportDataReqVO(survey, null), ip), SHARE_CODE_INVALID);
    }

    @Test
    public void testGetReportData_withoutPassword() {
        // mock 数据
        SurveyDO survey = createSurvey(buildReportSurvey(null));
        // mock 方法：有渠道分布、文本题的作答内容与高频词
        SurveyStatisticsReportRespBO report = buildReport();
        when(statisticsService.getPublicReport(argThat(item -> survey.getId().equals(item.getId())))).thenReturn(report);

        // 调用
        SurveyShareReportDataRespVO respVO = shareService.getReportData(buildReportDataReqVO(survey, null), ip);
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
        assertServiceException(() -> shareService.getReportData(buildReportDataReqVO(survey, null), ip), SHARE_PASSWORD_ERROR);
        assertServiceException(() -> shareService.getReportData(buildReportDataReqVO(survey, "wrong"), ip), SHARE_PASSWORD_ERROR);
        verify(statisticsService, never()).getPublicReport(any());

        // 调用
        SurveyShareReportDataRespVO respVO = shareService.getReportData(buildReportDataReqVO(survey, REPORT_PASSWORD), ip);
        // 断言：不返回密码
        assertEquals(5L, respVO.getAnswerCount());
        assertFalse(JsonUtils.toJsonString(respVO).contains(REPORT_PASSWORD));
    }

    @Test
    public void testGetReportData_rateLimited() {
        // mock 数据
        SurveyDO survey = createSurvey(buildReportSurvey(REPORT_PASSWORD));
        // 准备参数
        SurveyShareReportDataReqVO wrongReqVO = buildReportDataReqVO(survey, "wrong");
        SurveyShareReportDataReqVO reqVO = buildReportDataReqVO(survey, REPORT_PASSWORD);
        // mock 方法
        when(statisticsService.getPublicReport(any())).thenAnswer(invocation -> buildReport());

        // 调用：失败 9 次后成功一次，清除失败次数
        for (int i = 0; i < 9; i++) {
            assertServiceException(() -> shareService.getReportData(wrongReqVO, ip), SHARE_PASSWORD_ERROR);
        }
        shareService.getReportData(reqVO, ip);

        // 调用，并断言异常：重新计数，失败 10 次后锁定 15 分钟，密码正确也不能查看
        for (int i = 0; i < 10; i++) {
            assertServiceException(() -> shareService.getReportData(wrongReqVO, ip), SHARE_PASSWORD_ERROR);
        }
        assertServiceException(() -> shareService.getReportData(reqVO, ip), SHARE_RATE_LIMITED);
        // 断言：锁定时长
        Long expire = stringRedisTemplate.getExpire(String.format(SHARE_FAIL, "report", survey.getId() + ":" + ip));
        assertTrue(expire > 14 * 60 && expire <= 15 * 60, String.valueOf(expire));

        // 调用，并断言：其它 IP 不受影响
        assertNotNull(shareService.getReportData(reqVO, randomIp()));
    }

    /**
     * 构建已开启公开统计报表的问卷
     */
    private static SurveyDO buildReportSurvey(String password) {
        return buildSurvey(new SurveyDO.Collect().setReportShareEnabled(true).setReportSharePassword(password));
    }

    private static SurveyShareReportDataReqVO buildReportDataReqVO(SurveyDO survey, String password) {
        return new SurveyShareReportDataReqVO().setCode(survey.getCode()).setPassword(password);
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
        assertServiceException(() -> shareService.updateQueryAnswer(reqVO, randomIp()), ANSWER_NOT_EXISTS);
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
        return new SurveyShareQueryReqVO().setQueryCode(queryCode).setPassword("123456").setConditions(map("q_name", name));
    }

    private SurveyShareQueryAnswerReqVO buildAnswerReqVO(Long answerId) {
        SurveyShareQueryAnswerReqVO reqVO = new SurveyShareQueryAnswerReqVO().setAnswerId(answerId);
        reqVO.setQueryCode(queryCode).setPassword("123456").setConditions(map("q_name", "芋艿"));
        return reqVO;
    }

    private SurveyShareQueryUpdateReqVO buildUpdateReqVO(Object... answers) {
        SurveyShareQueryUpdateReqVO reqVO = new SurveyShareQueryUpdateReqVO().setAnswers(map(answers));
        reqVO.setAnswerId(queryAnswer.getId());
        reqVO.setQueryCode(queryCode).setPassword("123456").setConditions(map("q_name", "芋艿"));
        return reqVO;
    }

    private SurveyAnswerDO getAnswer() {
        return TenantUtils.execute(TENANT_ID, () -> answerMapper.selectById(queryAnswer.getId()));
    }

    private Integer getUsedCount(SurveyOptionQuotaDO quota) {
        return TenantUtils.execute(TENANT_ID, () -> optionQuotaMapper.selectById(quota.getId()).getUsedCount());
    }

}
