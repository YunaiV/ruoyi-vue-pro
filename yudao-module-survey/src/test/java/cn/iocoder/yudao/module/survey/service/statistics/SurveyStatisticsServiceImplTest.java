package cn.iocoder.yudao.module.survey.service.statistics;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.RandomUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.redis.config.YudaoRedisAutoConfiguration;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.framework.web.config.WebProperties;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.survey.controller.admin.home.vo.SurveyHomeSummaryRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.home.vo.SurveyHomeTrendRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyCrossStatRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyEvaluationStatRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyQuestionStatRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyStatisticsCrossReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyStatisticsExportWordReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyStatisticsOverviewRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyStatisticsTrendReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyStatisticsTrendRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyTextStatRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyPermissionDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyRespondentDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyVersionDO;
import cn.iocoder.yudao.module.survey.dal.mysql.answer.SurveyAnswerMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyPermissionMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyRespondentMapper;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyAnswerDraftRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyIpLimitRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.survey.SurveyHttpOptionRedisDAO;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyPermissionLevelEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentScopeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentSourceEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.framework.ai.core.SurveyAiClient;
import cn.iocoder.yudao.module.survey.framework.config.SurveyProperties;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerQueryServiceImpl;
import cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerUpdateService;
import cn.iocoder.yudao.module.survey.service.group.SurveyGroupService;
import cn.iocoder.yudao.module.survey.service.ocr.SurveyOcrService;
import cn.iocoder.yudao.module.survey.service.sensitiveword.SurveySensitiveWordService;
import cn.iocoder.yudao.module.survey.service.statistics.bo.SurveyStatisticsReportRespBO;
import cn.iocoder.yudao.module.survey.service.survey.SurveyOptionQuotaService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyOptionSourceServiceImpl;
import cn.iocoder.yudao.module.survey.service.survey.SurveyPermissionService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyRespondentServiceImpl;
import cn.iocoder.yudao.module.survey.service.survey.SurveyServiceImpl;
import cn.iocoder.yudao.module.survey.service.survey.SurveyTestData;
import cn.iocoder.yudao.module.survey.service.survey.SurveyVersionService;
import cn.iocoder.yudao.module.survey.service.template.SurveyTemplateService;
import cn.iocoder.yudao.module.survey.service.webhook.SurveyWebhookLogService;
import cn.iocoder.yudao.module.survey.util.SurveyQuestionUtils;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.dict.DictDataApi;
import cn.iocoder.yudao.module.system.api.mail.MailSendApi;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.social.SocialClientApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import jakarta.annotation.Resource;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.expression.Expression;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerTestData.*;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

/**
 * {@link SurveyStatisticsServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({SurveyStatisticsServiceImpl.class, SurveyAnswerQueryServiceImpl.class, SurveyRespondentServiceImpl.class,
        SurveyServiceImpl.class, SurveyProperties.class, SurveyTestData.TenantConfiguration.class,
        SurveyOptionSourceServiceImpl.class})
@MockitoBean(types = {SurveyAnswerDraftRedisDAO.class, SurveyIpLimitRedisDAO.class, SurveyOptionQuotaService.class,
        SurveyAnswerUpdateService.class, SurveyWebhookLogService.class, SurveyGroupService.class, SurveyTemplateService.class,
        SurveySensitiveWordService.class, SurveyAiClient.class,
        AdminUserApi.class, FileApi.class, MailSendApi.class, NotifyMessageSendApi.class,
        PermissionApi.class, WebProperties.class, SocialClientApi.class,
        SurveyHttpOptionRedisDAO.class, SurveyOcrService.class})
public class SurveyStatisticsServiceImplTest extends BaseDbUnitTest {

    private static final Long USER_ID = 1L;

    @Resource
    private SurveyStatisticsServiceImpl statisticsService;
    @Resource
    private SurveyOptionSourceServiceImpl optionSourceService;

    @Resource
    private SurveyAnswerMapper answerMapper;
    @Resource
    private SurveyRespondentMapper respondentMapper;
    @Resource
    private SurveyMapper surveyMapper;
    @Resource
    private SurveyPermissionMapper permissionMapper;

    @MockitoBean
    private DictDataApi dictDataApi;
    @MockitoBean
    private SurveyPermissionService permissionService;
    @MockitoBean
    private SurveyVersionService versionService;
    @MockitoBean
    private DeptApi deptApi;

    @BeforeEach
    public void setUp() {
        TenantContextHolder.setTenantId(TENANT_ID);
        mockSurvey(SurveyAccessModeEnum.PUBLIC, null, 10);
        when(versionService.getSchema(any(), any())).thenAnswer(invocation -> buildSchema(invocation.getArgument(1)));
        when(versionService.getVersionListBySurveyId(eq(SURVEY_ID))).thenReturn(buildVersions(false));
        mockVersionContent(versionService);
    }

    @AfterEach
    public void tearDown() {
        clearContext();
    }

    @Test
    public void testGetOverview_success() {
        // mock 数据
        insertSamples();
        insertAnswer(buildAnswer(VERSION, "q_1", choice("m"))
                .setStatus(SurveyAnswerStatusEnum.INVALID.getStatus()));
        insertAnswer(buildAnswer(VERSION, "q_1", choice("m"))
                .setStatus(SurveyAnswerStatusEnum.SCREENED.getStatus()));
        insertAnswer(buildAnswer(VERSION).setChannelCode("wechat").setDuration(20)
                .setEndTime(LocalDateTime.now()));

        // 调用
        SurveyStatisticsOverviewRespVO overview = statisticsService.getOverview(SURVEY_ID, USER_ID);
        // 断言
        assertEquals(5L, overview.getAnswerCount());
        assertEquals(1L, overview.getTodayCount());
        assertEquals(1L, overview.getInvalidCount());
        assertEquals(1L, overview.getScreenedCount());
        assertEquals(10L, overview.getViewCount());
        assertDecimal("0.5", overview.getRecoveryRate());
        assertDecimal("100", overview.getAvgDuration());
        assertEquals(Arrays.asList("默认渠道", "公众号"),
                convertList(overview.getChannels(), SurveyStatisticsOverviewRespVO.Item::getName));
        assertEquals(Arrays.asList(4L, 1L),
                convertList(overview.getChannels(), SurveyStatisticsOverviewRespVO.Item::getCount));
        assertEquals(1, overview.getDevices().size());
        assertEquals("1", overview.getDevices().get(0).getCode());
        assertEquals("电脑", overview.getDevices().get(0).getName());
    }

    @Test
    public void testGetOverview_durationEmpty() {
        // mock 数据：后台补录的答卷没有用时
        insertAnswer(buildAnswer(VERSION).setDuration(20));
        insertAnswer(buildAnswer(VERSION).setStartTime(null).setDuration(null));

        // 调用
        SurveyStatisticsOverviewRespVO overview = statisticsService.getOverview(SURVEY_ID, USER_ID);
        // 断言：计入答卷数，不参与平均用时
        assertEquals(2L, overview.getAnswerCount());
        assertDecimal("20", overview.getAvgDuration());
    }

    @Test
    public void testGetOverview_clientInfo() {
        // mock 数据：同省不同城市、海外、内网、IPv6
        String windowsChrome = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                + "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";
        String iphoneWechat = "Mozilla/5.0 (iPhone; CPU iPhone OS 17_1 like Mac OS X) AppleWebKit/605.1.15 "
                + "(KHTML, like Gecko) Mobile/15E148 MicroMessenger/8.0.43";
        insertAnswer(buildAnswer(VERSION).setUserIp("202.96.134.133").setUserAgent(windowsChrome));
        insertAnswer(buildAnswer(VERSION).setUserIp("120.202.4.50").setUserAgent(iphoneWechat));
        insertAnswer(buildAnswer(VERSION).setUserIp("120.202.4.51").setUserAgent(windowsChrome));
        insertAnswer(buildAnswer(VERSION).setUserIp("120.202.4.52").setUserAgent(iphoneWechat));
        insertAnswer(buildAnswer(VERSION).setUserIp("8.8.8.8").setUserAgent(windowsChrome));
        insertAnswer(buildAnswer(VERSION).setUserIp("8.8.4.4").setUserAgent(null));
        insertAnswer(buildAnswer(VERSION).setUserIp("240e::1").setUserAgent("Mozilla"));
        // mock 数据：作废的答卷不统计
        insertAnswer(buildAnswer(VERSION).setUserIp("223.5.5.5").setUserAgent(windowsChrome)
                .setStatus(SurveyAnswerStatusEnum.INVALID.getStatus()));

        // 调用
        SurveyStatisticsOverviewRespVO overview = statisticsService.getOverview(SURVEY_ID, USER_ID);
        // 断言：按答卷数降序，无法解析的不计入地域
        assertItems(overview.getRegions(), "湖北省", 3L, "美国", 2L, "广东省", 1L);
        assertItems(overview.getOses(), "Windows", 3L, "iOS", 2L, "其他", 1L);
        assertItems(overview.getBrowsers(), "Chrome", 3L, "微信", 2L, "其他", 1L);
    }

    @Test
    public void testGetOverview_recoveryRate() {
        // mock 数据：答卷 8 份，浏览 6 次
        insertSamples();
        insertSamples();
        // mock 方法
        mockSurvey(SurveyAccessModeEnum.PUBLIC, null, 6);

        // 调用，并断言：超过 1 时取 1
        assertDecimal("1", statisticsService.getOverview(SURVEY_ID, USER_ID).getRecoveryRate());
    }

    @Test
    public void testGetOverview_anonymous() {
        // mock 数据
        insertAnswer(buildAnswer(VERSION, "q_1", choice("m")).setAnonymous(true).setDuration(20));

        // 调用
        SurveyStatisticsOverviewRespVO overview = statisticsService.getOverview(SURVEY_ID, USER_ID);
        // 断言：只有汇总数量，没有渠道、设备、地域、操作系统与浏览器分布
        assertEquals(1L, overview.getAnswerCount());
        assertDecimal("20", overview.getAvgDuration());
        assertTrue(overview.getChannels().isEmpty());
        assertTrue(overview.getDevices().isEmpty());
        assertTrue(overview.getRegions().isEmpty());
        assertTrue(overview.getOses().isEmpty());
        assertTrue(overview.getBrowsers().isEmpty());
    }

    @Test
    public void testGetOverview_anonymousFlag() {
        // mock 方法：v1 匿名，最新版本实名
        when(versionService.getVersionListBySurveyId(eq(SURVEY_ID))).thenReturn(Arrays.asList(
                new SurveyVersionDO().setSurveyId(SURVEY_ID).setVersion(2).setAnonymous(false),
                new SurveyVersionDO().setSurveyId(SURVEY_ID).setVersion(1).setAnonymous(true)));
        insertAnswer(buildAnswer(VERSION, "q_1", choice("m")));

        // 调用，并断言：没有收过匿名答卷，按实名处理
        assertFalse(statisticsService.getOverview(SURVEY_ID, USER_ID).getAnonymous());

        // mock 数据：收到按 v1 提交的匿名答卷
        insertAnswer(buildAnswer(VERSION, "q_1", choice("m")).setAnonymous(true));

        // 调用，并断言
        assertTrue(statisticsService.getOverview(SURVEY_ID, USER_ID).getAnonymous());
    }

    @Test
    public void testGetOverview_recoveryRateWhitelist() {
        // mock 数据：名单 4 人，1 人已提交 2 次
        insertRespondent(SURVEY_ID, SurveyRespondentTypeEnum.EXTERNAL, SurveyRespondentSourceEnum.ASSIGNED, 2);
        for (int i = 0; i < 3; i++) {
            insertRespondent(SURVEY_ID, SurveyRespondentTypeEnum.EXTERNAL, SurveyRespondentSourceEnum.ASSIGNED, 0);
        }
        // mock 数据：已移出名单、内部员工、其它问卷、其它租户的对象
        insertRespondent(SURVEY_ID, SurveyRespondentTypeEnum.EXTERNAL, SurveyRespondentSourceEnum.AUTO, 1);
        insertRespondent(SURVEY_ID, SurveyRespondentTypeEnum.INTERNAL, SurveyRespondentSourceEnum.ASSIGNED, 1);
        insertRespondent(SURVEY_ID + 1, SurveyRespondentTypeEnum.EXTERNAL, SurveyRespondentSourceEnum.ASSIGNED, 1);
        TenantContextHolder.setTenantId(OTHER_TENANT_ID);
        insertRespondent(SURVEY_ID, SurveyRespondentTypeEnum.EXTERNAL, SurveyRespondentSourceEnum.ASSIGNED, 1);
        TenantContextHolder.setTenantId(TENANT_ID);
        // mock 方法
        mockSurvey(SurveyAccessModeEnum.WHITELIST, null, 6);

        // 调用
        SurveyStatisticsOverviewRespVO overview = statisticsService.getOverview(SURVEY_ID, USER_ID);
        // 断言：按人数计算，不受提交次数、浏览数影响
        assertEquals(4L, overview.getRespondentCount());
        assertEquals(1L, overview.getFilledCount());
        assertDecimal("0.25", overview.getRecoveryRate());
    }

    @Test
    public void testGetOverview_recoveryRateSpecifiedAnonymous() {
        // mock 数据：名单 4 人，3 人已提交；另有自动登记的员工与外部对象
        for (int i = 0; i < 4; i++) {
            insertRespondent(SURVEY_ID, SurveyRespondentTypeEnum.INTERNAL, SurveyRespondentSourceEnum.ASSIGNED,
                    i < 3 ? 1 : 0);
        }
        insertRespondent(SURVEY_ID, SurveyRespondentTypeEnum.INTERNAL, SurveyRespondentSourceEnum.AUTO, 1);
        insertRespondent(SURVEY_ID, SurveyRespondentTypeEnum.EXTERNAL, SurveyRespondentSourceEnum.ASSIGNED, 0);
        // mock 方法
        mockSurvey(SurveyAccessModeEnum.PRIVATE, SurveyRespondentScopeEnum.SPECIFIED, 6);
        when(versionService.getVersionListBySurveyId(eq(SURVEY_ID))).thenReturn(buildVersions(true));

        // 调用
        SurveyStatisticsOverviewRespVO overview = statisticsService.getOverview(SURVEY_ID, USER_ID);
        // 断言：匿名问卷只提供汇总人数
        assertEquals(4L, overview.getRespondentCount());
        assertEquals(3L, overview.getFilledCount());
        assertDecimal("0.75", overview.getRecoveryRate());
    }

    @Test
    public void testGetOverview_recoveryRateInternalAll() {
        // mock 数据：答卷 4 份，浏览 8 次；切换范围前留下的名单不参与计算
        insertSamples();
        insertRespondent(SURVEY_ID, SurveyRespondentTypeEnum.INTERNAL, SurveyRespondentSourceEnum.ASSIGNED, 0);
        insertRespondent(SURVEY_ID, SurveyRespondentTypeEnum.INTERNAL, SurveyRespondentSourceEnum.AUTO, 1);
        // mock 方法
        mockSurvey(SurveyAccessModeEnum.PRIVATE, SurveyRespondentScopeEnum.ALL, 8);

        // 调用
        SurveyStatisticsOverviewRespVO overview = statisticsService.getOverview(SURVEY_ID, USER_ID);
        // 断言
        assertNull(overview.getRespondentCount());
        assertNull(overview.getFilledCount());
        assertDecimal("0.5", overview.getRecoveryRate());
    }

    @Test
    public void testGetOverview_recoveryRateZeroDenominator() {
        // mock 数据：有答卷，但名单中只剩已移除的对象
        insertSamples();
        insertRespondent(SURVEY_ID, SurveyRespondentTypeEnum.EXTERNAL, SurveyRespondentSourceEnum.AUTO, 1);
        // mock 方法
        mockSurvey(SurveyAccessModeEnum.WHITELIST, null, 6);

        // 调用：名单为空
        SurveyStatisticsOverviewRespVO overview = statisticsService.getOverview(SURVEY_ID, USER_ID);
        // 断言：不退回按浏览数计算
        assertEquals(0L, overview.getRespondentCount());
        assertEquals(0L, overview.getFilledCount());
        assertNull(overview.getRecoveryRate());

        // mock 方法：公开问卷没有浏览
        mockSurvey(SurveyAccessModeEnum.PUBLIC, null, 0);

        // 调用：浏览数为 0
        overview = statisticsService.getOverview(SURVEY_ID, USER_ID);
        // 断言
        assertNull(overview.getRespondentCount());
        assertNull(overview.getRecoveryRate());
    }

    @Test
    public void testGetOverview_noPermission() {
        // mock 方法
        when(permissionService.validateSurveyReadable(eq(SURVEY_ID), eq(USER_ID)))
                .thenThrow(exception(SURVEY_NO_PERMISSION));

        // 调用，并断言异常
        assertServiceException(() -> statisticsService.getOverview(SURVEY_ID, USER_ID), SURVEY_NO_PERMISSION);
        assertServiceException(() -> statisticsService.getQuestionStatList(SURVEY_ID,
                Collections.singletonList("q_1"), null, USER_ID), SURVEY_NO_PERMISSION);
        assertServiceException(() -> statisticsService.getEvaluationStat(SURVEY_ID, USER_ID),
                SURVEY_NO_PERMISSION);
    }

    @Test
    public void testGetCrossStat_noPermission() {
        // 准备参数
        SurveyStatisticsCrossReqVO reqVO = new SurveyStatisticsCrossReqVO();
        reqVO.setSurveyId(SURVEY_ID);
        // mock 方法
        when(permissionService.validateSurveyReadable(eq(SURVEY_ID), eq(USER_ID)))
                .thenThrow(exception(SURVEY_NO_PERMISSION));

        // 调用，并断言异常
        assertServiceException(() -> statisticsService.getCrossStat(reqVO, USER_ID), SURVEY_NO_PERMISSION);
    }

    @Test
    public void testGetTrendList_day() {
        // mock 数据
        insertSamples();
        insertAnswer(buildAnswer(VERSION).setEndTime(LocalDateTime.of(2026, 1, 12, 23, 59, 59)));
        // 准备参数
        SurveyStatisticsTrendReqVO reqVO = buildTrendReqVO("DAY", LocalDateTime.of(2026, 1, 9, 12, 0),
                LocalDateTime.of(2026, 1, 12, 8, 0));

        // 调用
        List<SurveyStatisticsTrendRespVO> trends = statisticsService.getTrendList(reqVO, USER_ID);
        // 断言：没有答卷的日期补零，最后一天按整天统计
        assertEquals(Arrays.asList(0L, 4L, 0L, 1L), convertList(trends, SurveyStatisticsTrendRespVO::getCount));
        assertEquals(LocalDateTime.of(2026, 1, 9, 0, 0), trends.get(0).getTime());
    }

    @Test
    public void testGetTrendList_hour() {
        // mock 数据
        insertSamples();
        // 准备参数：3 天整
        SurveyStatisticsTrendReqVO reqVO = buildTrendReqVO("HOUR", LocalDateTime.of(2026, 1, 10, 0, 0),
                LocalDateTime.of(2026, 1, 12, 23, 59, 59));

        // 调用
        List<SurveyStatisticsTrendRespVO> trends = statisticsService.getTrendList(reqVO, USER_ID);
        // 断言
        assertEquals(72, trends.size());
        assertEquals(4L, trends.get(10).getCount());
        assertEquals(4L, trends.stream().mapToLong(SurveyStatisticsTrendRespVO::getCount).sum());
    }

    @Test
    public void testGetTrendList_maxDays() {
        // 准备参数：90 天整
        LocalDateTime time = LocalDateTime.of(2026, 1, 10, 0, 0);
        SurveyStatisticsTrendReqVO reqVO = buildTrendReqVO("DAY", time, time.plusDays(90).minusSeconds(1));

        // 调用
        List<SurveyStatisticsTrendRespVO> trends = statisticsService.getTrendList(reqVO, USER_ID);
        // 断言
        assertEquals(90, trends.size());
    }

    @Test
    public void testGetTrendList_invalid() {
        // 准备参数
        LocalDateTime time = LocalDateTime.of(2026, 1, 10, 0, 0);

        // 调用，并断言异常
        assertServiceException(() -> statisticsService.getTrendList(
                buildTrendReqVO("DAY", time, time.minusDays(1)), USER_ID),
                STATISTICS_TREND_INVALID, "结束时间不能早于开始时间");
        assertServiceException(() -> statisticsService.getTrendList(
                buildTrendReqVO("HOUR", time, time.plusDays(3)), USER_ID),
                STATISTICS_TREND_INVALID, "按小时最多查询 3 天");
        assertServiceException(() -> statisticsService.getTrendList(
                buildTrendReqVO("DAY", time, time.plusDays(90)), USER_ID),
                STATISTICS_TREND_INVALID, "按天最多查询 90 天");

        // 调用，并断言异常：匿名问卷不提供小时趋势
        when(versionService.getVersionListBySurveyId(eq(SURVEY_ID))).thenReturn(buildVersions(true));
        assertServiceException(() -> statisticsService.getTrendList(
                buildTrendReqVO("HOUR", time, time), USER_ID),
                STATISTICS_TREND_INVALID, "匿名问卷只能按天查询");
    }

    @Test
    public void testGetQuestionStatList_choice() {
        // mock 数据
        insertSamples();

        // 调用
        List<SurveyQuestionStatRespVO> stats = statisticsService.getQuestionStatList(SURVEY_ID,
                Arrays.asList("q_2", "q_1", "q_old", "q_8"), null, USER_ID);
        // 断言：多选的分母是作答人数，各项之和可超过 1
        SurveyQuestionStatRespVO multiple = stats.get(0);
        assertEquals("q_2", multiple.getQuestionKey());
        assertEquals(3L, multiple.getAnswerCount());
        assertTrue(multiple.getMultiple());
        assertOption(multiple.getOptions().get(0), "p", 2L, "0.6667", false);
        assertOption(multiple.getOptions().get(1), "q", 2L, "0.6667", false);
        assertOption(multiple.getOptions().get(2), "o", 0L, "0", false);
        // 断言：合并历史版本，文案取最新，已删除的选项标记
        SurveyQuestionStatRespVO single = stats.get(1);
        assertFalse(single.getRemoved());
        assertFalse(single.getMultiple());
        assertEquals(4L, single.getAnswerCount());
        assertEquals("男", single.getOptions().get(0).getLabel());
        assertOption(single.getOptions().get(0), "m", 2L, "0.5", false);
        assertOption(single.getOptions().get(1), "f", 1L, "0.25", false);
        assertOption(single.getOptions().get(2), "x", 1L, "0.25", true);
        // 断言：已删除的题目
        assertTrue(stats.get(2).getRemoved());
        assertEquals(1L, stats.get(2).getAnswerCount());
        // 断言：级联逐层统计
        List<List<SurveyQuestionStatRespVO.Option>> levels = stats.get(3).getLevels();
        assertEquals(2, levels.size());
        assertOption(levels.get(0).get(0), "a", 2L, "0.6667", false);
        assertOption(levels.get(0).get(1), "b", 1L, "0.3333", false);
        assertEquals(3, levels.get(1).size());
        assertOption(levels.get(1).get(0), "a1", 1L, "0.3333", false);
    }

    @Test
    public void testGetQuestionStatList_choiceChangedFromMultiple() {
        // mock 数据：q_1 在旧版本是多选，旧答卷选了 2 项；最新版本改为单选
        SurveySchema oldSchema = buildSchema(OLD_VERSION);
        oldSchema.getQuestions().get(0).setType("checkbox");
        when(versionService.getSchema(any(), eq(OLD_VERSION))).thenReturn(oldSchema);
        insertAnswer(buildAnswer(OLD_VERSION, "q_1", choice("m", "f")));
        insertAnswer(buildAnswer(VERSION, "q_1", choice("m")));

        // 调用
        SurveyQuestionStatRespVO stat = statisticsService.getQuestionStatList(SURVEY_ID,
                Collections.singletonList("q_1"), null, USER_ID).get(0);
        // 断言：作答人数按答卷去重，不等于各选项人数之和
        assertEquals(2L, stat.getAnswerCount());
        assertTrue(stat.getMultiple());
        assertOption(stat.getOptions().get(0), "m", 2L, "1", false);
        assertOption(stat.getOptions().get(1), "f", 1L, "0.5", false);
    }

    @Test
    public void testGetQuestionStatList_choiceChangedToMultiple() {
        // mock 数据：q_1 在旧版本是单选且有选项 x；最新版本改为多选并删除了 x
        mockLatestQuestionType("checkbox");
        insertAnswer(buildAnswer(OLD_VERSION, "q_1", choice("x")));
        insertAnswer(buildAnswer(VERSION, "q_1", choice("m", "f")));

        // 调用
        SurveyQuestionStatRespVO stat = statisticsService.getQuestionStatList(SURVEY_ID,
                Collections.singletonList("q_1"), null, USER_ID).get(0);
        // 断言：历史选项的票数保留，并标记为已删除
        assertEquals("checkbox", stat.getType());
        assertTrue(stat.getMultiple());
        assertEquals(2L, stat.getAnswerCount());
        assertEquals(3, stat.getOptions().size());
        assertOption(stat.getOptions().get(0), "m", 1L, "0.5", false);
        assertOption(stat.getOptions().get(1), "f", 1L, "0.5", false);
        assertOption(stat.getOptions().get(2), "x", 1L, "0.5", true);
    }

    @Test
    public void testGetQuestionStatList_choiceChangedToSort() {
        // mock 数据：q_1 从单选改为排序，答案形态不同
        mockLatestQuestionType("sort");

        // 调用
        SurveyQuestionStatRespVO stat = statisticsService.getQuestionStatList(SURVEY_ID,
                Collections.singletonList("q_1"), null, USER_ID).get(0);
        // 断言：不并入历史版本的选项
        assertEquals(Arrays.asList("m", "f"), convertList(stat.getSorts(), SurveyQuestionStatRespVO.Sort::getKey));
    }

    @Test
    public void testGetQuestionStatList_dictOption() {
        // mock 方法：q_1 绑定字典；0、1 已启用，9 已停用
        when(dictDataApi.getDictDataList(eq("survey_level"))).thenReturn(Arrays.asList(buildDictData("0", "否", true),
                buildDictData("1", "是", true), buildDictData("9", "停用", false)));
        when(versionService.getSchema(any(), any())).thenAnswer(invocation -> {
            SurveySchema schema = buildSchema(VERSION).setEvaluation(null);
            schema.getQuestions().get(0).setOptionSource("dict").setOptionDictType("survey_level").setOptions(null);
            return schema;
        });
        doAnswer(invocation -> SurveyQuestionUtils.mergeQuestionMap(buildVersions(false), version -> {
            SurveySchema schema = versionService.getSchema(SURVEY_ID, version);
            optionSourceService.fillHistoryOptions(Collections.singletonList(schema));
            return schema;
        })).when(versionService).getMergedQuestionMap(any());
        // mock 数据：404 已从字典删除
        for (String key : Arrays.asList("0", "0", "1", "9", "404")) {
            insertAnswer(buildAnswer(VERSION, "q_1", choice(key)));
        }

        // 调用
        SurveyQuestionStatRespVO stat = statisticsService.getQuestionStatList(SURVEY_ID,
                Collections.singletonList("q_1"), null, USER_ID).get(0);
        // 断言：停用、删除的字典值仍然计数，删除的以原始值展示
        assertEquals(5L, stat.getAnswerCount());
        assertEquals(4, stat.getOptions().size());
        assertOption(stat.getOptions().get(0), "0", 2L, "0.4", false);
        assertOption(stat.getOptions().get(1), "1", 1L, "0.2", false);
        assertOption(stat.getOptions().get(2), "9", 1L, "0.2", true);
        assertEquals("停用", stat.getOptions().get(2).getLabel());
        assertOption(stat.getOptions().get(3), "404", 1L, "0.2", true);
        assertEquals("404", stat.getOptions().get(3).getLabel());
    }

    @Test
    public void testGetQuestionStatList_scoreAndNumber() {
        // mock 数据：NPS 为 10、9、6、8
        insertSamples();

        // 调用
        List<SurveyQuestionStatRespVO> stats = statisticsService.getQuestionStatList(SURVEY_ID,
                Arrays.asList("q_3", "q_12"), null, USER_ID);
        // 断言：NPS
        SurveyQuestionStatRespVO.Score score = stats.get(0).getScore();
        assertEquals(4L, stats.get(0).getAnswerCount());
        assertDecimal("8.25", score.getAvg());
        assertDecimal("8.5", score.getMedian());
        assertDecimal("1.48", score.getStdDev());
        assertDecimal("25", score.getNps());
        assertEquals(2L, score.getPromoters());
        assertEquals(1L, score.getPassives());
        assertEquals(1L, score.getDetractors());
        // 断言：数字
        SurveyQuestionStatRespVO.NumberStat number = stats.get(1).getNumber();
        assertDecimal("20", number.getMin());
        assertDecimal("31.5", number.getMax());
        assertDecimal("25.75", number.getAvg());
        assertDecimal("51.5", number.getSum());
    }

    @Test
    public void testGetQuestionStatList_matrixAndSort() {
        // mock 数据
        insertSamples();

        // 调用
        List<SurveyQuestionStatRespVO> stats = statisticsService.getQuestionStatList(SURVEY_ID,
                Arrays.asList("q_5", "q_6", "q_7", "q_11"), null, USER_ID);
        // 断言：矩阵量表按行计人数与均分
        List<SurveyQuestionStatRespVO.MatrixRow> scaleRows = stats.get(0).getMatrix().getRows();
        assertEquals(2L, stats.get(0).getAnswerCount());
        assertEquals(2L, scaleRows.get(0).getAnswerCount());
        assertDecimal("4.5", scaleRows.get(0).getAvg());
        assertEquals(1L, scaleRows.get(1).getAnswerCount());
        assertDecimal("3", scaleRows.get(1).getAvg());
        // 断言：排序的综合得分与平均名次
        List<SurveyQuestionStatRespVO.Sort> sorts = stats.get(1).getSorts();
        SurveyQuestionStatRespVO.Sort sort = CollUtil.findOne(sorts, item -> "a".equals(item.getKey()));
        assertDecimal("2.5", sort.getScore());
        assertDecimal("1.5", sort.getAvgRank());
        assertEquals(Arrays.asList(1L, 1L, 0L), sort.getRanks());
        assertDecimal("1", CollUtil.findOne(sorts, item -> "c".equals(item.getKey())).getScore());
        // 断言：比重取平均值
        assertDecimal("45", CollUtil.findOne(stats.get(2).getSorts(), item -> "a".equals(item.getKey())).getScore());
        // 断言：矩阵单选的分母是本行作答人数
        List<SurveyQuestionStatRespVO.MatrixRow> radioRows = stats.get(3).getMatrix().getRows();
        assertEquals(2L, radioRows.get(0).getAnswerCount());
        assertOption(radioRows.get(0).getCells().get(0), "c1", 1L, "0.5", false);
        assertEquals(1L, radioRows.get(1).getAnswerCount());
        assertOption(radioRows.get(1).getCells().get(1), "c2", 1L, "1", false);
    }

    @Test
    public void testGetQuestionStatList_text() {
        // mock 数据
        List<SurveyAnswerDO> answerList = insertSamples();

        // 调用
        List<SurveyQuestionStatRespVO> stats = statisticsService.getQuestionStatList(SURVEY_ID,
                Arrays.asList("q_4", "q_9"), null, USER_ID);
        // 断言：超长文本计入作答人数，内容从答卷原文读取
        assertEquals(2L, stats.get(0).getAnswerCount());
        assertEquals(Arrays.asList(LONG_TEXT, "很好"),
                convertList(stats.get(0).getTexts(), SurveyTextStatRespVO::getValue));
        assertEquals(answerList.get(1).getId(), stats.get(0).getTexts().get(0).getAnswerId());
        assertEquals(SUBMIT_TIME, stats.get(0).getTexts().get(0).getEndTime());
        // 断言：日期区间
        assertEquals(1L, stats.get(1).getAnswerCount());
        assertEquals("2026-01-01 ~ 2026-01-03", stats.get(1).getTexts().get(0).getValue());
    }

    @Test
    public void testGetQuestionStatList_words() {
        // mock 数据：25 份有效答卷，超过作答内容的条数上限；另有 1 份作废
        for (int i = 1; i <= 25; i++) {
            insertAnswer(buildAnswer(VERSION, "q_4", i <= 5 ? "延长开放，增加座位" : "增加座位",
                    "q_10", "13800138000", "q_1", choice("m")));
        }
        insertAnswer(buildAnswer(VERSION, "q_4", "增加座位").setStatus(SurveyAnswerStatusEnum.INVALID.getStatus()));

        // 调用
        List<SurveyQuestionStatRespVO> stats = statisticsService.getQuestionStatList(SURVEY_ID,
                Arrays.asList("q_4", "q_10", "q_1"), null, USER_ID);
        // 断言：最近作答只有 20 条，高频词统计全部有效答卷
        assertEquals(20, stats.get(0).getTexts().size());
        assertEquals(Arrays.asList(new SurveyQuestionStatRespVO.WordItem("增加座位", 25L),
                new SurveyQuestionStatRespVO.WordItem("延长开放", 5L)), stats.get(0).getWords());
        // 断言：手机号等非文本题没有高频词，选择题不返回
        assertEquals(20, stats.get(1).getTexts().size());
        assertTrue(stats.get(1).getWords().isEmpty());
        assertNull(stats.get(2).getWords());
    }

    @Test
    public void testGetQuestionStatList_locationWithoutAddress() {
        // mock 数据：一份有地址，一份只有坐标
        insertLocationAnswer("杭州市");
        insertLocationAnswer("");
        // mock 方法
        when(versionService.getSchema(any(), eq(VERSION))).thenAnswer(invocation -> buildLocationSchema());

        // 调用
        SurveyQuestionStatRespVO stat = statisticsService.getQuestionStatList(SURVEY_ID,
                Collections.singletonList("q_4"), null, USER_ID).get(0);
        // 断言：没有地址的定位也计入作答人数
        assertEquals("location", stat.getType());
        assertEquals(2L, stat.getAnswerCount());
        // 断言：只展示地址，统计结果不含经纬度
        assertEquals(Collections.singletonList("杭州市"),
                convertList(stat.getTexts(), SurveyTextStatRespVO::getValue));
        assertThat(JsonUtils.toJsonString(stat)).doesNotContain("120.15").doesNotContain("30.28");

        // 调用：单独查询作答内容
        List<SurveyTextStatRespVO> texts = statisticsService.getTextStatList(SURVEY_ID, "q_4", null, USER_ID);
        // 断言：同样只展示地址
        assertEquals(Collections.singletonList("杭州市"), convertList(texts, SurveyTextStatRespVO::getValue));
    }

    @Test
    public void testGetQuestionStatList_questionNotExists() {
        // 调用，并断言异常
        assertServiceException(() -> statisticsService.getQuestionStatList(SURVEY_ID,
                Collections.singletonList("q_99"), null, USER_ID), STATISTICS_QUESTION_INVALID, "q_99");
    }

    @Test
    public void testGetVoteStatList() {
        // mock 数据
        insertSamples();

        // 调用
        List<SurveyQuestionStatRespVO> stats = statisticsService.getVoteStatList(SURVEY_ID,
                Arrays.asList("q_10", "q_1", "q_99", "q_4"));
        // 断言：只返回可投票的题目，个人信息题、文本题与不存在的题目都被忽略
        assertEquals(Collections.singletonList("q_1"), convertList(stats, SurveyQuestionStatRespVO::getQuestionKey));
        assertEquals(4L, stats.get(0).getAnswerCount());
        assertNull(stats.get(0).getTexts());
    }

    @Test
    public void testGetVoteStatList_statDisabled() {
        // mock 方法：q_1 关闭公开统计
        mockStatDisabled();

        // 调用，并断言：不返回关闭公开统计的题目
        assertTrue(statisticsService.getVoteStatList(SURVEY_ID, Collections.singletonList("q_1")).isEmpty());
    }

    @Test
    public void testGetVoteStatList_empty() {
        // 调用：没有答卷
        List<SurveyQuestionStatRespVO> stats = statisticsService.getVoteStatList(SURVEY_ID, Collections.singletonList("q_1"));
        // 断言
        assertEquals(0L, stats.get(0).getAnswerCount());
        assertTrue(CollUtil.isNotEmpty(stats.get(0).getOptions()));
        stats.get(0).getOptions().forEach(option -> assertEquals(0L, option.getCount()));
    }

    @Test
    public void testGetVoteStatList_cacheKey() throws Exception {
        // 准备参数：哈希值相同的两组题目
        List<String> questionKeys = Collections.singletonList("q_Aa");
        List<String> collisionKeys = Collections.singletonList("q_BB");
        assertEquals(questionKeys.hashCode(), collisionKeys.hashCode());
        Expression expression = new SpelExpressionParser().parseExpression(SurveyStatisticsServiceImpl.class
                .getMethod("getVoteStatList", Long.class, List.class).getAnnotation(Cacheable.class).key());

        // 调用，并断言：缓存键不会碰撞
        StandardEvaluationContext context = new StandardEvaluationContext();
        context.setVariable("surveyId", SURVEY_ID);
        context.setVariable("questionKeys", questionKeys);
        assertEquals(SURVEY_ID + ":q_Aa", expression.getValue(context));
        context.setVariable("questionKeys", collisionKeys);
        assertEquals(SURVEY_ID + ":q_BB", expression.getValue(context));
        context.setVariable("questionKeys", Arrays.asList("q_1", "q_2"));
        assertEquals(SURVEY_ID + ":q_1,q_2", expression.getValue(context));
    }

    @Test
    public void testGetTextStatList_anonymous() {
        // mock 数据：同一天内按提交先后插入，提交标识与先后相反
        when(versionService.getVersionListBySurveyId(eq(SURVEY_ID))).thenReturn(buildVersions(true));
        insertAnswer(buildAnswer(VERSION, "q_4", "第一份").setAnonymous(true).setClientAnswerId("c"));
        insertAnswer(buildAnswer(VERSION, "q_4", "第二份").setAnonymous(true).setClientAnswerId("a"));
        insertAnswer(buildAnswer(VERSION, "q_4", "第三份").setAnonymous(true).setClientAnswerId("b"));

        // 调用
        List<SurveyTextStatRespVO> texts = statisticsService.getTextStatList(SURVEY_ID, "q_4", null, USER_ID);
        // 断言：不返回答卷编号，时间只到天，顺序不反映提交先后
        assertEquals(Arrays.asList("第二份", "第三份", "第一份"), convertList(texts, SurveyTextStatRespVO::getValue));
        assertTrue(texts.stream().allMatch(text -> text.getAnswerId() == null));
        assertTrue(texts.stream().allMatch(text ->
                SUBMIT_TIME.toLocalDate().atStartOfDay().equals(text.getEndTime())));
    }

    @Test
    public void testGetTextStatList_anonymousExceeded() {
        // mock 数据：同一天 25 份，提交标识与先后相反；另有前一天的 1 份
        when(versionService.getVersionListBySurveyId(eq(SURVEY_ID))).thenReturn(buildVersions(true));
        insertAnswer(buildAnswer(VERSION, "q_4", "前一天").setAnonymous(true).setClientAnswerId("00")
                .setEndTime(SUBMIT_TIME.minusDays(1)));
        for (int i = 1; i <= 25; i++) {
            insertAnswer(buildAnswer(VERSION, "q_4", "第" + i + "份").setAnonymous(true)
                    .setClientAnswerId(String.valueOf(50 - i)));
        }

        // 调用
        List<String> before = convertList(statisticsService.getTextStatList(SURVEY_ID, "q_4", null, USER_ID),
                SurveyTextStatRespVO::getValue);
        // 断言：同一天的全部参与，按提交标识取前 20 份，不是最近的 20 份
        assertEquals(20, before.size());
        assertEquals("第25份", before.get(0));
        assertEquals("第6份", before.get(19));

        // mock 数据：新提交 1 份，提交标识排在 20 名之后
        insertAnswer(buildAnswer(VERSION, "q_4", "最新").setAnonymous(true).setClientAnswerId("99"));

        // 调用，并断言：前后对比找不出最新的提交；分题统计与之一致
        assertEquals(before, convertList(statisticsService.getTextStatList(SURVEY_ID, "q_4", null, USER_ID),
                SurveyTextStatRespVO::getValue));
        assertEquals(before, convertList(statisticsService.getQuestionStatList(SURVEY_ID,
                Collections.singleton("q_4"), null, USER_ID).get(0).getTexts(), SurveyTextStatRespVO::getValue));
    }

    @Test
    public void testGetTextStatList_exceeded() {
        // mock 数据：实名答卷 25 份
        for (int i = 1; i <= 25; i++) {
            insertAnswer(buildAnswer(VERSION, "q_4", "第" + i + "份").setClientAnswerId(String.valueOf(50 - i)));
        }

        // 调用
        List<SurveyTextStatRespVO> texts = statisticsService.getTextStatList(SURVEY_ID, "q_4", null, USER_ID);
        // 断言：按编号倒序取最近 20 份
        assertEquals(20, texts.size());
        assertEquals("第25份", texts.get(0).getValue());
        assertEquals("第6份", texts.get(19).getValue());
    }

    @Test
    public void testGetCrossStat_success() {
        // mock 数据
        insertSamples();

        // 调用
        SurveyCrossStatRespVO cross = statisticsService.getCrossStat(buildCrossReqVO("q_1", "q_2"), USER_ID);
        // 断言：多选按答卷去重，行合计不等于单元格之和
        assertEquals("性别", cross.getRowTitle());
        assertEquals(3L, cross.getSampleCount());
        assertEquals(Arrays.asList("p", "q", "o"), convertList(cross.getCols(), SurveyCrossStatRespVO.Col::getKey));
        SurveyCrossStatRespVO.Row row = cross.getRows().get(0);
        assertEquals("m", row.getKey());
        assertEquals("男", row.getLabel());
        assertEquals(2L, row.getTotal());
        assertEquals(1L, row.getCells().get(0).getCount());
        assertDecimal("0.5", row.getCells().get(0).getRowRate());
        assertDecimal("0.5", row.getCells().get(0).getColRate());
        assertEquals(2L, row.getCells().get(1).getCount());
        assertDecimal("1", row.getCells().get(1).getRowRate());
    }

    @Test
    public void testGetCrossStat_systemKey() {
        // mock 数据
        insertSamples();
        // mock 方法
        when(deptApi.getDeptMap(any())).thenReturn(
                Collections.singletonMap(10L, new DeptRespDTO().setId(10L).setName("研发部")));

        // 调用
        SurveyCrossStatRespVO cross = statisticsService.getCrossStat(buildCrossReqVO("$dept", "$level"), USER_ID);
        // 断言：部门翻译名称，等级列出全部定义
        assertEquals(1, cross.getRows().size());
        assertEquals("研发部", cross.getRows().get(0).getLabel());
        assertEquals(Arrays.asList("一般", "优秀"), convertList(cross.getCols(), SurveyCrossStatRespVO.Col::getLabel));
        assertEquals(Arrays.asList(1L, 2L),
                convertList(cross.getRows().get(0).getCells(), SurveyCrossStatRespVO.Cell::getCount));

        // 调用，并断言：渠道翻译名称
        cross = statisticsService.getCrossStat(buildCrossReqVO("$channel", "q_1"), USER_ID);
        assertEquals("默认渠道", cross.getRows().get(0).getLabel());
        assertEquals(4L, cross.getRows().get(0).getTotal());
    }

    @Test
    public void testGetCrossStat_anonymous() {
        // mock 数据
        when(versionService.getVersionListBySurveyId(eq(SURVEY_ID))).thenReturn(buildVersions(true));
        insertAnswer(buildAnswer(VERSION, "q_1", choice("m"), "q_2", choice("p")).setAnonymous(true));

        // 调用，并断言异常：不能按渠道、部门分析
        assertServiceException(() -> statisticsService.getCrossStat(buildCrossReqVO("$channel", "q_2"), USER_ID),
                STATISTICS_CROSS_INVALID, "匿名问卷不支持按渠道分析");
        assertServiceException(() -> statisticsService.getCrossStat(buildCrossReqVO("q_2", "$dept"), USER_ID),
                STATISTICS_CROSS_INVALID, "匿名问卷不支持按部门分析");

        // 调用，并断言：题目之间不受影响
        assertEquals(1L, statisticsService.getCrossStat(buildCrossReqVO("q_1", "q_2"), USER_ID).getSampleCount());
    }

    @Test
    public void testGetCrossStat_multipleBatch() {
        // mock 数据：跨 2 个读取批次；q_1 每 2 份、q_2 每 3 份循环，其中每 3 份有 1 份多选
        List<SurveyAnswerDO> answers = new ArrayList<>();
        for (int i = 0; i < 600; i++) {
            answers.add(buildAnswer(VERSION, "q_1", choice(i % 2 == 0 ? "m" : "f"),
                    "q_2", i % 3 == 0 ? choice("p", "q") : choice(i % 3 == 1 ? "p" : "q")));
        }
        answerMapper.insertBatch(answers);

        // 调用
        SurveyCrossStatRespVO cross = statisticsService.getCrossStat(buildCrossReqVO("q_1", "q_2"), USER_ID);
        // 断言：没有重复或遗漏
        assertEquals(600L, cross.getSampleCount());
        assertEquals(Arrays.asList("m", "f"), convertList(cross.getRows(), SurveyCrossStatRespVO.Row::getKey));
        for (SurveyCrossStatRespVO.Row row : cross.getRows()) {
            assertEquals(300L, row.getTotal());
            assertEquals(Arrays.asList(200L, 200L, 0L),
                    convertList(row.getCells(), SurveyCrossStatRespVO.Cell::getCount));
        }
    }

    @Test
    public void testGetCrossStat_invalid() {
        // 调用，并断言异常
        assertServiceException(() -> statisticsService.getCrossStat(buildCrossReqVO("q_1", "q_1"), USER_ID),
                STATISTICS_CROSS_INVALID, "行变量与列变量不能是同一道题");
        assertServiceException(() -> statisticsService.getCrossStat(buildCrossReqVO("q_1", "q_4"), USER_ID),
                STATISTICS_CROSS_INVALID, "「建议」不支持交叉分析");
        assertServiceException(() -> statisticsService.getCrossStat(buildCrossReqVO("q_11.r9", "q_1"), USER_ID),
                STATISTICS_CROSS_INVALID, "「满意度」的行或层级不存在");
    }

    @Test
    public void testGetEvaluationStat_success() {
        // mock 数据：得分 10、4、10，旧版本没有测评
        insertSamples();

        // 调用
        SurveyEvaluationStatRespVO stat = statisticsService.getEvaluationStat(SURVEY_ID, USER_ID);
        // 断言：总分
        assertEquals(3L, stat.getCount());
        assertDecimal("8", stat.getAvg());
        assertDecimal("10", stat.getMedian());
        assertDecimal("4", stat.getMin());
        assertDecimal("10", stat.getMax());
        assertDecimal("0", stat.getTheoryMin());
        assertDecimal("10", stat.getTheoryMax());
        // 断言：直方图左闭右开，最后一段含上界
        assertEquals(10, stat.getHistograms().size());
        assertEquals(1L, stat.getHistograms().get(4).getCount());
        assertEquals(2L, stat.getHistograms().get(9).getCount());
        assertEquals(3L, stat.getHistograms().stream().mapToLong(SurveyEvaluationStatRespVO.Bucket::getCount).sum());
        // 断言：等级与维度
        assertEquals(Arrays.asList(1L, 2L), convertList(stat.getLevels(), SurveyEvaluationStatRespVO.Level::getCount));
        assertDecimal("0.6667", stat.getLevels().get(1).getRate());
        assertEquals("态度", stat.getDimensions().get(0).getName());
        assertDecimal("8", stat.getDimensions().get(0).getAvgScore());
        assertDecimal("10", stat.getDimensions().get(0).getMaxScore());
        assertDecimal("80", stat.getDimensions().get(0).getAvgRate());
    }

    @Test
    public void testExportWordReport_success() throws IOException {
        // mock 数据
        insertSamples();
        // 准备参数
        SurveyStatisticsExportWordReqVO reqVO = new SurveyStatisticsExportWordReqVO().setSurveyId(SURVEY_ID);

        // 调用：默认包含已删除的题目
        String text = getWordText(statisticsService.exportWordReport(reqVO, USER_ID));
        // 断言：超过 10 道题时也全部输出
        assertThat(text).contains("一、回收概览", "二、测评汇总", "三、分题统计", "1. 性别（", "13. 附件（", "14. 旧题（", "，已删除）", "质量");

        // 调用：不包含已删除的题目，隐藏没有人选的选项
        text = getWordText(statisticsService.exportWordReport(reqVO.setShowRemoved(false).setHideEmpty(true), USER_ID));
        // 断言
        assertThat(text).contains("13. 附件（").doesNotContain("旧题", "其他");
    }

    @Test
    public void testExportWordReport_noPermission() {
        // mock 方法
        when(permissionService.validateSurveyReadable(eq(SURVEY_ID), eq(USER_ID)))
                .thenThrow(exception(SURVEY_NO_PERMISSION));

        // 调用，并断言异常
        assertServiceException(() -> statisticsService.exportWordReport(
                new SurveyStatisticsExportWordReqVO().setSurveyId(SURVEY_ID), USER_ID), SURVEY_NO_PERMISSION);
    }

    @Test
    public void testGetPublicReport_success() {
        // mock 数据
        insertSamples();
        insertAnswer(buildAnswer(VERSION, "q_1", choice("m")).setEndTime(LocalDateTime.now()));
        // 准备参数
        SurveyDO survey = permissionService.validateSurveyReadable(SURVEY_ID, USER_ID);

        // 调用
        SurveyStatisticsReportRespBO report = statisticsService.getPublicReport(survey);
        // 断言：概览与近 30 天趋势
        assertEquals(5L, report.getOverview().getAnswerCount());
        assertEquals(30, report.getTrends().size());
        assertEquals(LocalDate.now().atStartOfDay(), report.getTrends().get(29).getTime());
        assertEquals(1L, report.getTrends().get(29).getCount());
        // 断言：全部未删除的题目，按问卷顺序排列
        assertEquals(13, report.getQuestions().size());
        assertEquals("q_1", report.getQuestions().get(0).getQuestionKey());
        assertTrue(report.getQuestions().stream().noneMatch(SurveyQuestionStatRespVO::getRemoved));
        // 断言：测评
        assertEquals(4L, report.getEvaluation().getCount());
        // 断言：可以按缓存的方式序列化
        @SuppressWarnings("unchecked")
        RedisSerializer<Object> serializer = (RedisSerializer<Object>) YudaoRedisAutoConfiguration.buildRedisSerializer();
        assertEquals(JsonUtils.toJsonString(report),
                JsonUtils.toJsonString(serializer.deserialize(serializer.serialize(report))));
    }

    @Test
    public void testGetPublicReport_statDisabled() {
        // mock 数据
        insertSamples();
        // mock 方法：q_1 关闭公开统计
        mockStatDisabled();

        // 调用
        SurveyStatisticsReportRespBO report = statisticsService.getPublicReport(
                permissionService.validateSurveyReadable(SURVEY_ID, USER_ID));
        // 断言：公开报表跳过该题，其余题目不受影响
        assertEquals(12, report.getQuestions().size());
        assertEquals("q_2", report.getQuestions().get(0).getQuestionKey());

        // 调用：后台分题统计
        List<SurveyQuestionStatRespVO> stats = statisticsService.getQuestionStatList(SURVEY_ID,
                Arrays.asList("q_1", "q_2"), null, USER_ID);
        // 断言：仍可查看，并标记为不公开；没有设置的题目默认公开
        assertEquals(4L, stats.get(0).getAnswerCount());
        assertFalse(stats.get(0).getStatEnabled());
        assertTrue(stats.get(1).getStatEnabled());
    }

    @Test
    public void testGetPublicReport_withoutEvaluation() {
        // mock 方法：最新版本没有测评
        when(versionService.getSchema(any(), eq(VERSION))).thenAnswer(invocation -> buildSchema(VERSION).setEvaluation(null));

        // 调用
        SurveyStatisticsReportRespBO report = statisticsService.getPublicReport(
                permissionService.validateSurveyReadable(SURVEY_ID, USER_ID));
        // 断言
        assertNull(report.getEvaluation());
        assertEquals(0L, report.getOverview().getAnswerCount());
    }

    @Test
    public void testGetQuestionStatList_channelCode() {
        // mock 数据
        insertAnswer(buildAnswer(VERSION, "q_1", choice("m")));
        insertAnswer(buildAnswer(VERSION, "q_1", choice("f")).setChannelCode("poster"));
        insertAnswer(buildAnswer(VERSION, "q_1", choice("f")).setChannelCode("poster"));
        insertAnswer(buildAnswer(VERSION, "q_1", choice("f")).setChannelCode("poster")
                .setStatus(SurveyAnswerStatusEnum.INVALID.getStatus()));

        // 调用，并断言：只统计该渠道的有效答卷；不传渠道时统计全部
        assertEquals(2L, getAnswerCount("poster"));
        assertEquals(1L, getAnswerCount("default"));
        assertEquals(0L, getAnswerCount("unknown"));
        assertEquals(3L, getAnswerCount(null));
        assertEquals(3L, getAnswerCount(""));

        // mock 方法：匿名问卷
        when(versionService.getVersionListBySurveyId(eq(SURVEY_ID))).thenReturn(buildVersions(true));

        // 调用，并断言：忽略渠道，避免暴露渠道分布
        assertEquals(3L, getAnswerCount("poster"));
    }

    private Long getAnswerCount(String channelCode) {
        return statisticsService.getQuestionStatList(SURVEY_ID, Collections.singletonList("q_1"), channelCode, USER_ID)
                .get(0).getAnswerCount();
    }

    @Test
    public void testGetQuestionStatList_tenantIsolation() {
        // mock 数据：两个租户的答卷使用相同的问卷编号
        insertSamples();
        TenantUtils.execute(OTHER_TENANT_ID, () -> {
            insertAnswer(buildAnswer(VERSION, "q_1", choice("f"), "q_2", choice("p")));
        });

        // 调用，并断言：只统计当前租户的答卷
        assertEquals(4L, statisticsService.getQuestionStatList(SURVEY_ID, Collections.singletonList("q_1"), null, USER_ID)
                .get(0).getAnswerCount());
        assertEquals(3L, statisticsService.getCrossStat(buildCrossReqVO("q_1", "q_2"), USER_ID).getSampleCount());
        TenantUtils.execute(OTHER_TENANT_ID, () -> {
            assertEquals(1L, statisticsService.getOverview(SURVEY_ID, USER_ID).getAnswerCount());
        });
    }

    @Test
    public void testGetHomeSummaryAndTrendList() {
        initContext();
        // mock 数据：自己负责、只读协作、读写协作、无关、在回收站中的问卷，各有一份今日答卷
        createHomeSurvey(OWNER_ID, null, SurveyStatusEnum.COLLECTING);
        createHomeSurvey(OTHER_USER_ID, SurveyPermissionLevelEnum.READ, SurveyStatusEnum.COLLECTING);
        createHomeSurvey(OTHER_USER_ID, SurveyPermissionLevelEnum.WRITE, SurveyStatusEnum.COLLECTING);
        Long strangerId = createHomeSurvey(OTHER_USER_ID, null, SurveyStatusEnum.COLLECTING);
        createHomeSurvey(OWNER_ID, null, SurveyStatusEnum.RECYCLED);
        // 其他租户的问卷
        TenantContextHolder.setTenantId(OTHER_TENANT_ID);
        createHomeSurvey(OWNER_ID, null, SurveyStatusEnum.COLLECTING);
        TenantContextHolder.setTenantId(TENANT_ID);
        answerMapper.insert(SurveyTestData.buildAnswer(strangerId, SurveyAnswerStatusEnum.VALID));

        // mock 方法
        when(permissionService.getPermissionListByUserId(eq(OWNER_ID)))
                .thenReturn(permissionMapper.selectListByUserId(OWNER_ID));

        // 调用，并断言：负责与协作的都计入汇总，回收站中的不计入
        SurveyHomeSummaryRespVO summary = statisticsService.getHomeSummary(OWNER_ID);
        assertEquals(3, summary.getSurveyCount());
        assertEquals(3, summary.getCollectingCount());
        assertEquals(3, summary.getAnswerCount());
        assertEquals(3, summary.getTodayAnswerCount());
        // 最近编辑同样不包含回收站中的问卷
        assertEquals(3, surveyMapper.selectRecentList(OWNER_ID, null, 10).size());
        // 趋势补齐没有答卷的日期
        List<SurveyHomeTrendRespVO> trend = statisticsService.getHomeTrendList(7, OWNER_ID);
        assertEquals(7, trend.size());
        assertEquals(LocalDate.now().minusDays(6).toString(), trend.get(0).getDate());
        assertEquals(0, trend.get(0).getCount());
        assertEquals(3, trend.get(6).getCount());
    }

    @Test
    public void testGetHomeTrendList_excluded() {
        initContext();
        // mock 数据：负责人同时有协作权限，只统计一次
        Long ownedId = createHomeSurvey(OWNER_ID, SurveyPermissionLevelEnum.WRITE, SurveyStatusEnum.COLLECTING);
        // mock 数据：同一问卷的其他协作者、作废与已删除的答卷，都不影响数量
        permissionMapper.insert(new SurveyPermissionDO().setSurveyId(ownedId).setUserId(OTHER_USER_ID)
                .setLevel(SurveyPermissionLevelEnum.READ.getLevel()));
        answerMapper.insert(SurveyTestData.buildAnswer(ownedId, SurveyAnswerStatusEnum.INVALID));
        SurveyAnswerDO deletedAnswer = SurveyTestData.buildAnswer(ownedId, SurveyAnswerStatusEnum.VALID);
        answerMapper.insert(deletedAnswer);
        answerMapper.deleteById(deletedAnswer.getId());
        // mock 数据：问卷在回收站、已彻底删除、协作权限已删除的，不统计
        createHomeSurvey(OWNER_ID, null, SurveyStatusEnum.RECYCLED);
        surveyMapper.deleteById(createHomeSurvey(OWNER_ID, null, SurveyStatusEnum.RECYCLED));
        Long removedId = createHomeSurvey(OTHER_USER_ID, SurveyPermissionLevelEnum.READ, SurveyStatusEnum.COLLECTING);
        permissionMapper.deleteListBySurveyId(removedId);

        // 调用
        List<SurveyHomeTrendRespVO> trend = statisticsService.getHomeTrendList(1, OWNER_ID);
        // 断言
        assertEquals(1, trend.size());
        assertEquals(1, trend.get(0).getCount());
    }

    /**
     * 4 份有效答卷：3 份最新版本，1 份旧版本
     */
    private static List<SurveyAnswerDO> buildSamples() {
        return Arrays.asList(
                buildAnswer(VERSION, "q_1", choice("m"), "q_2", choice("p", "q"), "q_3", 10, "q_4", "很好",
                        "q_5", map("r1", 5, "r2", 3), "q_6", Arrays.asList("a", "b", "c"),
                        "q_7", map("a", 60, "b", 40), "q_8", map("paths", Arrays.asList("a", "a1")),
                        "q_9", map("start", "2026-01-01", "end", "2026-01-03"), "q_10", "13800138000",
                        "q_11", map("r1", "c1", "r2", "c2"), "q_12", 20,
                        "q_13", Collections.singletonList(map("name", "a.png", "url", "http://f/a.png", "size", 1))),
                buildAnswer(VERSION, "q_1", choice("f"), "q_2", choice("p"), "q_3", 9, "q_4", LONG_TEXT,
                        "q_5", map("r1", 4), "q_6", Arrays.asList("b", "a", "c"), "q_7", map("a", 30, "b", 70),
                        "q_8", map("paths", Arrays.asList("a", "a2")), "q_11", map("r1", "c2"),
                        "q_12", new BigDecimal("31.5")),
                buildAnswer(VERSION, "q_1", choice("m"), "q_2", choice("q"), "q_3", 6,
                        "q_8", map("paths", Arrays.asList("b", "b1"))),
                buildAnswer(OLD_VERSION, "q_1", choice("x"), "q_3", 8, "q_old", choice("o1")));
    }

    /**
     * 断言分布列表
     *
     * @param expected 名称与答卷数交替，按顺序排列
     */
    private static void assertItems(List<SurveyStatisticsOverviewRespVO.Item> items, Object... expected) {
        List<Object> actual = new ArrayList<>();
        items.forEach(item -> Collections.addAll(actual, item.getName(), item.getCount()));
        assertEquals(Arrays.asList(expected), actual);
    }

    private List<SurveyAnswerDO> insertSamples() {
        return convertList(buildSamples(), this::insertAnswer);
    }

    /**
     * 修改最新版本 q_1 的题型；合并会改动问卷内容，每次都返回新对象
     */
    private void mockLatestQuestionType(String type) {
        when(versionService.getSchema(any(), eq(VERSION))).thenAnswer(invocation -> {
            SurveySchema schema = buildSchema(VERSION);
            CollUtil.findOne(schema.getQuestions(), question -> "q_1".equals(question.getKey())).setType(type);
            return schema;
        });
    }

    private void mockSurvey(SurveyAccessModeEnum accessMode, SurveyRespondentScopeEnum respondentScope, int viewCount) {
        when(permissionService.validateSurveyReadable(eq(SURVEY_ID), eq(USER_ID)))
                .thenReturn(new SurveyDO().setId(SURVEY_ID).setViewCount(viewCount).setAnswerCount(0)
                        .setAccessMode(accessMode.getMode())
                        .setRespondentScope(respondentScope != null ? respondentScope.getScope() : null)
                        .setChannels(Collections.singletonList(
                                new SurveyDO.Channel().setCode("wechat").setName("公众号"))));
    }

    private void insertRespondent(Long surveyId, SurveyRespondentTypeEnum respondentType,
                                  SurveyRespondentSourceEnum source, int submitCount) {
        SurveyRespondentDO respondent = new SurveyRespondentDO().setSurveyId(surveyId).setType(respondentType.getType())
                .setSource(source.getSource()).setSubmitCount(submitCount);
        if (respondentType == SurveyRespondentTypeEnum.INTERNAL) {
            respondent.setUserId(RandomUtil.randomLong(1, Integer.MAX_VALUE));
        } else {
            respondent.setExtKey(RandomUtil.randomString(16));
        }
        respondentMapper.insert(respondent);
    }

    /**
     * 关闭最新版本 q_1 的公开统计；合并会改动问卷内容，每次都返回新对象
     */
    private void mockStatDisabled() {
        when(versionService.getSchema(any(), eq(VERSION))).thenAnswer(invocation -> {
            SurveySchema schema = buildSchema(VERSION);
            CollUtil.findOne(schema.getQuestions(), question -> "q_1".equals(question.getKey())).setStatEnabled(false);
            return schema;
        });
    }

    /**
     * 把最新版本的 q_4 改为定位题；合并会改动问卷内容，每次都返回新对象
     */
    private static SurveySchema buildLocationSchema() {
        SurveySchema schema = buildSchema(VERSION);
        CollUtil.findOne(schema.getQuestions(), question -> "q_4".equals(question.getKey())).setType("location");
        return schema;
    }

    private void insertLocationAnswer(String addr) {
        insertAnswer(buildAnswer(VERSION).setAnswers(map("q_4", map("lng", 120.15, "lat", 30.28, "addr", addr))));
    }

    private SurveyAnswerDO insertAnswer(SurveyAnswerDO answer) {
        answerMapper.insert(answer);
        return answer;
    }

    /**
     * 解析 Word 文档，获得段落与表格的全部文字
     */
    private static String getWordText(byte[] content) throws IOException {
        try (XWPFWordExtractor extractor = new XWPFWordExtractor(new XWPFDocument(new ByteArrayInputStream(content)))) {
            return extractor.getText();
        }
    }

    private static SurveyStatisticsTrendReqVO buildTrendReqVO(String granularity, LocalDateTime startTime,
                                                              LocalDateTime endTime) {
        return new SurveyStatisticsTrendReqVO().setSurveyId(SURVEY_ID).setGranularity(granularity)
                .setStartTime(startTime).setEndTime(endTime);
    }

    private static SurveyStatisticsCrossReqVO buildCrossReqVO(String rowKey, String columnKey) {
        return new SurveyStatisticsCrossReqVO().setSurveyId(SURVEY_ID).setRowKey(rowKey).setColumnKey(columnKey);
    }

    private static void assertOption(SurveyQuestionStatRespVO.Option option, String key, Long count, String rate,
                                     boolean removed) {
        assertEquals(key, option.getKey());
        assertEquals(count, option.getCount());
        assertDecimal(rate, option.getRate());
        assertEquals(removed, option.getRemoved());
    }

    private static void assertDecimal(String expected, BigDecimal actual) {
        assertNotNull(actual);
        assertEquals(0, new BigDecimal(expected).compareTo(actual), () -> "期望 " + expected + "，实际 " + actual);
    }

    private Long createHomeSurvey(Long ownerId, SurveyPermissionLevelEnum level, SurveyStatusEnum status) {
        SurveyDO survey = buildSurvey().setOwnerId(ownerId).setStatus(status.getStatus()).setAnswerCount(1);
        surveyMapper.insert(survey);
        if (level != null) {
            permissionMapper.insert(new SurveyPermissionDO().setSurveyId(survey.getId()).setUserId(OWNER_ID)
                    .setLevel(level.getLevel()));
        }
        answerMapper.insert(SurveyTestData.buildAnswer(survey.getId(), SurveyAnswerStatusEnum.VALID));
        return survey.getId();
    }

}
