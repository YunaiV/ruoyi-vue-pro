package cn.iocoder.yudao.module.survey.service.survey;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateChannelsReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateCollectReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateEvaluationReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdatePublicQueriesReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateWebhooksReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateWebhooksRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyMapper;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyIpLimitPeriodEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyPermissionLevelEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyResultTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyTargetScopeEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookEventEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookPresetEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyEvaluationConfig;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.service.survey.bo.SurveyAccessRespBO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.google.common.util.concurrent.Uninterruptibles;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.object.BeanUtils.toBean;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.survey.service.answer.SurveySubmitTestData.*;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.OTHER_USER_ID;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.OWNER_ID;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.clearContext;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.initContext;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link SurveySettingServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({SurveySettingServiceImpl.class, SurveyTestData.TenantConfiguration.class})
public class SurveySettingServiceImplTest extends BaseDbUnitTest {

    private static final String URL = "https://www.iocoder.cn/hook?token=abcdefgh";

    @Resource
    private SurveySettingServiceImpl settingService;

    @Resource
    private SurveyMapper surveyMapper;
    @Resource
    private PlatformTransactionManager transactionManager;

    @MockitoBean
    private SurveyPermissionService permissionService;
    @MockitoBean
    private SurveyVersionService versionService;

    private SurveyDO survey;

    @BeforeEach
    public void setUp() {
        initContext();
        survey = buildSurvey(new SurveyDO.Collect()).setAnswerCount(5);
        surveyMapper.insert(survey);
        when(permissionService.validatePermission(any(), any(), any())).thenAnswer(invocation ->
                surveyMapper.selectById((Long) invocation.getArgument(0)));
        when(permissionService.validateVisible(any(), any())).thenAnswer(invocation ->
                surveyMapper.selectById((Long) invocation.getArgument(0)));
        when(versionService.getVersion(any(), any())).thenReturn(buildVersion(survey));
    }

    @AfterEach
    public void tearDown() {
        clearContext();
    }

    @Test
    public void testUpdate_concurrently() throws Exception {
        // 准备参数：同时保存 3 个分区
        SurveySettingUpdateWebhooksReqVO webhooksReqVO = buildWebhooksReqVO(buildWebhookItem());
        SurveySettingUpdateChannelsReqVO channelsReqVO = buildChannelsReqVO("wechat", "微信");
        SurveySettingUpdateCollectReqVO collectReqVO = buildCollectReqVO().setMaxAnswerCount(10);

        // 调用
        List<Throwable> errors = runConcurrently(3, index -> {
            if (index == 0) {
                settingService.updateWebhooks(OWNER_ID, webhooksReqVO);
            } else if (index == 1) {
                settingService.updateChannels(OWNER_ID, channelsReqVO);
            } else {
                settingService.updateCollect(OWNER_ID, collectReqVO);
            }
        });
        // 断言：互不覆盖
        assertTrue(errors.isEmpty(), () -> errors.toString());
        SurveyDO dbSurvey = getSurvey();
        assertEquals(10, dbSurvey.getMaxAnswerCount());
        assertEquals("推送", dbSurvey.getWebhooks().get(0).getName());
        assertEquals("wechat", dbSurvey.getChannels().get(0).getCode());
    }

    @Test
    public void testUpdate_otherSectionChanged() {
        // 准备参数：打开收集设置
        SurveySettingUpdateCollectReqVO collectReqVO = loadCollectReqVO();
        collectReqVO.getCollect().setClosedMessage("最新安排");

        // 调用：打开页面后，他人保存了其它分区
        settingService.updateWebhooks(OWNER_ID, buildWebhooksReqVO(buildWebhookItem()));
        settingService.updatePublicQueries(OWNER_ID, buildPublicQueriesReqVO(
                toPublicQueryItem(buildPublicQuery(null, "查询", "q_name", 1))));
        settingService.updateChannels(OWNER_ID, buildChannelsReqVO("wechat", "微信"));
        settingService.updateCollect(OWNER_ID, collectReqVO);
        // 断言：全部修改都保留
        SurveyDO dbSurvey = getSurvey();
        assertEquals("最新安排", dbSurvey.getCollect().getClosedMessage());
        assertEquals("推送", dbSurvey.getWebhooks().get(0).getName());
        assertEquals("查询", dbSurvey.getPublicQueries().get(0).getName());
        assertEquals("wechat", dbSurvey.getChannels().get(0).getCode());
    }

    @Test
    public void testUpdateCollect_notExists() {
        // mock 数据
        surveyMapper.deleteById(survey.getId());

        // 调用，并断言异常
        assertServiceException(() -> settingService.updateCollect(OWNER_ID, buildCollectReqVO()), SURVEY_NOT_EXISTS);
    }

    @Test
    public void testUpdateCollect_password() {
        // 准备参数：没有设置密码
        SurveySettingUpdateCollectReqVO reqVO = buildCollectReqVO().setAccessMode(SurveyAccessModeEnum.PASSWORD.getMode());

        // 调用，并断言异常
        assertServiceException(() -> settingService.updateCollect(OWNER_ID, reqVO), SETTING_PASSWORD_REQUIRED);

        // 调用：设置密码
        reqVO.getCollect().setPassword("123456");
        settingService.updateCollect(OWNER_ID, reqVO);
        // 断言
        assertEquals("123456", getSurvey().getCollect().getPassword());

        // 调用：不传密码时保持不变
        reqVO.getCollect().setPassword(null);
        settingService.updateCollect(OWNER_ID, reqVO);
        // 断言
        assertEquals("123456", getSurvey().getCollect().getPassword());

        // 调用，并断言异常：清除密码
        reqVO.getCollect().setPassword("");
        assertServiceException(() -> settingService.updateCollect(OWNER_ID, reqVO), SETTING_PASSWORD_REQUIRED);
    }

    @Test
    public void testUpdateCollect_clearUnusedFields() {
        // 准备参数：内部员工
        SurveySettingUpdateCollectReqVO reqVO = buildCollectReqVO(new SurveyDO.Collect()
                .setIpLimitPeriod(SurveyIpLimitPeriodEnum.TOTAL.getPeriod()).setIpLimitCount(1))
                .setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode()).setPerTargetLimit(1);

        // 调用，并断言异常：没有选择填写范围
        assertServiceException(() -> settingService.updateCollect(OWNER_ID, reqVO),
                SETTING_INVALID, "请选择内部员工的填写范围");

        // 调用
        settingService.updateCollect(OWNER_ID, reqVO.setTargetScope(SurveyTargetScopeEnum.ALL.getScope()));
        // 断言：不按 IP 限次
        SurveyDO dbSurvey = getSurvey();
        assertEquals(SurveyTargetScopeEnum.ALL.getScope(), dbSurvey.getTargetScope());
        assertEquals(1, dbSurvey.getPerTargetLimit());
        assertNull(dbSurvey.getCollect().getIpLimitPeriod());
        assertNull(dbSurvey.getCollect().getIpLimitCount());

        // 调用：切换为公开访问，仍提交残留的填写范围
        settingService.updateCollect(OWNER_ID, reqVO.setAccessMode(SurveyAccessModeEnum.PUBLIC.getMode()));
        // 断言：无法识别填写人，只按 IP 限次
        dbSurvey = getSurvey();
        assertNull(dbSurvey.getTargetScope());
        assertNull(dbSurvey.getPerTargetLimit());
        assertEquals(1, dbSurvey.getCollect().getIpLimitCount());
    }

    @Test
    public void testUpdateCollect_result() {
        // mock 数据
        surveyMapper.updateById(new SurveyDO().setId(survey.getId()).setAnonymous(true));

        // 调用，并断言异常：匿名问卷不能公开投票结果
        assertServiceException(() -> settingService.updateCollect(OWNER_ID, buildCollectReqVO(SurveyResultTypeEnum.VOTE)),
                SETTING_ANONYMOUS_NOT_ALLOWED, "公开投票结果");

        // 调用，并断言异常：跳转地址不正确
        SurveySettingUpdateCollectReqVO reqVO = buildCollectReqVO(SurveyResultTypeEnum.REDIRECT);
        reqVO.getCollect().setRedirectUrl("javascript:alert(1)");
        assertServiceException(() -> settingService.updateCollect(OWNER_ID, reqVO),
                SETTING_INVALID, "跳转地址须以 http:// 或 https:// 开头");
    }

    @Test
    public void testUpdateCollect_votePermission() {
        // mock 方法：只有编辑权限
        mockNoDataPermission();

        // 调用，并断言异常：不能开启公开投票结果
        SurveySettingUpdateCollectReqVO voteReqVO = buildCollectReqVO(SurveyResultTypeEnum.VOTE);
        assertServiceException(() -> settingService.updateCollect(OWNER_ID, voteReqVO), SURVEY_NO_PERMISSION);

        // mock 数据：已公开投票结果
        surveyMapper.updateById(new SurveyDO().setId(survey.getId()).setCollect(
                new SurveyDO.Collect().setResultType(SurveyResultTypeEnum.VOTE.getType())));

        // 调用，并断言异常：不能关闭
        SurveySettingUpdateCollectReqVO thanksReqVO = buildCollectReqVO(SurveyResultTypeEnum.THANKS);
        assertServiceException(() -> settingService.updateCollect(OWNER_ID, thanksReqVO), SURVEY_NO_PERMISSION);

        // 调用：公开投票结果不变时，可以保存其它设置
        settingService.updateCollect(OWNER_ID, voteReqVO.setAccessMode(SurveyAccessModeEnum.WHITELIST.getMode()));
        // 断言
        assertEquals(SurveyAccessModeEnum.WHITELIST.getMode(), getSurvey().getAccessMode());
        assertEquals(SurveyResultTypeEnum.VOTE.getType(), getSurvey().getCollect().getResultType());

        // mock 方法：拥有全部权限
        doAnswer(invocation -> getSurvey()).when(permissionService)
                .validatePermission(any(), any(), eq(SurveyPermissionLevelEnum.ADMIN));

        // 调用
        settingService.updateCollect(OWNER_ID, thanksReqVO);
        // 断言
        assertEquals(SurveyResultTypeEnum.THANKS.getType(), getSurvey().getCollect().getResultType());
    }

    @Test
    public void testUpdateCollect_maxAnswerCount() {
        // mock 数据：已发布，已回收 5 份
        updateMaxAnswerCount(10);
        // mock 方法：可查看数据
        when(permissionService.getAccess(any(), eq(OWNER_ID))).thenReturn(buildAccess(true));

        // 调用，并断言异常：小于已回收数量时返回真实数量
        assertServiceException(() -> settingService.updateCollect(OWNER_ID, buildCollectReqVO().setMaxAnswerCount(4)),
                SETTING_MAX_ANSWER_COUNT_TOO_SMALL, 5);
        // 断言：设置没有变化
        assertEquals(10, getSurvey().getMaxAnswerCount());

        // 调用：改为已回收数量
        settingService.updateCollect(OWNER_ID, buildCollectReqVO().setMaxAnswerCount(5));
        // 断言
        assertEquals(5, getSurvey().getMaxAnswerCount());

        // 调用：清空
        settingService.updateCollect(OWNER_ID, buildCollectReqVO());
        // 断言
        assertNull(getSurvey().getMaxAnswerCount());
    }

    @Test
    public void testUpdateCollect_maxAnswerCountNoDataPermission() {
        // mock 方法：只有编辑权限
        mockNoDataPermission();
        when(permissionService.getAccess(any(), eq(OWNER_ID))).thenReturn(buildAccess(false));
        // mock 数据：已发布，已回收 5 份
        updateMaxAnswerCount(10);

        // 调用，并断言异常：小于、等于、大于已回收数量与清空的报错一致
        for (Integer maxAnswerCount : Arrays.asList(4, 5, 20, null)) {
            assertServiceException(() -> settingService.updateCollect(OWNER_ID,
                    buildCollectReqVO().setMaxAnswerCount(maxAnswerCount)), SURVEY_NO_PERMISSION);
        }

        // 调用：上限不变，修改其它设置
        settingService.updateCollect(OWNER_ID, buildCollectReqVO().setMaxAnswerCount(10)
                .setAccessMode(SurveyAccessModeEnum.WHITELIST.getMode()).setPerTargetLimit(2));
        // 断言
        assertEquals(10, getSurvey().getMaxAnswerCount());
        assertEquals(2, getSurvey().getPerTargetLimit());

        // mock 数据：原上限已小于已回收数量
        updateMaxAnswerCount(4);

        // 调用，并断言异常：原样提交时不提示已回收数量
        assertServiceException(() -> settingService.updateCollect(OWNER_ID, buildCollectReqVO().setMaxAnswerCount(4)),
                SETTING_MAX_ANSWER_COUNT_LESS_THAN_COLLECTED);
    }

    @Test
    public void testUpdateCollect_maxAnswerCountDraft() {
        // mock 数据：尚未发布，没有答卷
        updateDraft();
        // mock 方法：只有编辑权限
        mockNoDataPermission();

        // 调用：设置上限
        settingService.updateCollect(OWNER_ID, buildCollectReqVO().setMaxAnswerCount(20));
        // 断言
        assertEquals(20, getSurvey().getMaxAnswerCount());

        // 调用：清空上限
        settingService.updateCollect(OWNER_ID, buildCollectReqVO());
        // 断言
        assertNull(getSurvey().getMaxAnswerCount());
    }

    @Test
    public void testUpdateCollect_maxAnswerCountPublishConcurrently() throws Exception {
        // mock 数据：尚未发布，没有答卷
        updateDraft();
        // mock 方法：只有编辑权限
        mockNoDataPermission();
        CountDownLatch publishing = new CountDownLatch(1);

        // 调用：首次发布并回收 5 份，提交前开始修改上限
        List<Throwable> errors = runConcurrently(2, index -> {
            if (index == 0) {
                new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                    surveyMapper.updateById(new SurveyDO().setId(survey.getId()).setVersion(1).setAnswerCount(5)
                            .setStatus(SurveyStatusEnum.COLLECTING.getStatus()));
                    publishing.countDown();
                    // 留出时间，让修改上限的请求在提交前执行到等待锁
                    Uninterruptibles.sleepUninterruptibly(300, TimeUnit.MILLISECONDS);
                });
            } else {
                assertTrue(Uninterruptibles.awaitUninterruptibly(publishing, 5, TimeUnit.SECONDS));
                // 断言异常：不能按发布前的草稿状态保存
                assertServiceException(() -> settingService.updateCollect(OWNER_ID,
                        buildCollectReqVO().setMaxAnswerCount(20)), SURVEY_NO_PERMISSION);
            }
        });
        // 断言：上限没有变化
        assertTrue(errors.isEmpty(), () -> errors.toString());
        assertEquals(1, getSurvey().getVersion());
        assertNull(getSurvey().getMaxAnswerCount());
    }

    @Test
    public void testUpdateEvaluation() {
        // 准备参数
        SurveySettingUpdateEvaluationReqVO reqVO = new SurveySettingUpdateEvaluationReqVO().setSurveyId(survey.getId())
                .setEvaluation(new SurveyEvaluationConfig().setEnabled(false));

        // 调用
        settingService.updateEvaluation(OWNER_ID, reqVO);
        // 断言：写入草稿，其余内容保留
        SurveySchema content = getSurvey().getContent();
        assertFalse(content.getEvaluation().getEnabled());
        assertEquals(survey.getContent().getQuestions().size(), content.getQuestions().size());
    }

    @Test
    public void testUpdateChannels() {
        // 调用
        settingService.updateChannels(OWNER_ID, buildChannelsReqVO("wechat", "微信"));
        // 断言
        assertEquals(Collections.singletonList(new SurveyDO.Channel().setCode("wechat").setName("微信")),
                getSurvey().getChannels());

        // 调用，并断言异常：系统保留、重复
        assertServiceException(() -> settingService.updateChannels(OWNER_ID, buildChannelsReqVO("mail", "邮件")),
                SETTING_INVALID, "渠道码「mail」为系统保留");
        SurveySettingUpdateChannelsReqVO.Channel channel = new SurveySettingUpdateChannelsReqVO.Channel()
                .setCode("weibo").setName("微博");
        assertServiceException(() -> settingService.updateChannels(OWNER_ID, new SurveySettingUpdateChannelsReqVO()
                .setSurveyId(survey.getId()).setChannels(Arrays.asList(channel, channel))),
                SETTING_INVALID, "渠道码「weibo」重复");

        // 调用：清空
        settingService.updateChannels(OWNER_ID, new SurveySettingUpdateChannelsReqVO().setSurveyId(survey.getId())
                .setChannels(Collections.emptyList()));
        // 断言
        assertTrue(getSurvey().getChannels().isEmpty());
    }

    @Test
    public void testUpdateWebhooks_secret() {
        // 准备参数
        SurveySettingUpdateWebhooksReqVO.Webhook item = buildWebhookItem();

        // 调用：自动生成密钥，只在本次返回
        SurveySettingUpdateWebhooksRespVO respVO = settingService.updateWebhooks(OWNER_ID, buildWebhooksReqVO(item));
        // 断言
        assertEquals(1, respVO.getSecrets().size());
        SurveyDO.Webhook webhook = getSurvey().getWebhooks().get(0);
        assertEquals(respVO.getSecrets().get(0).getSecret(), webhook.getSecret());
        assertEquals(URL, webhook.getUrl());

        // 调用：不传地址与密钥时保持不变
        item.setId(webhook.getId()).setUrl(null);
        respVO = settingService.updateWebhooks(OWNER_ID, buildWebhooksReqVO(item));
        // 断言
        assertTrue(respVO.getSecrets().isEmpty());
        assertEquals(webhook, getSurvey().getWebhooks().get(0));

        // 调用：重置密钥
        respVO = settingService.updateWebhooks(OWNER_ID, buildWebhooksReqVO(item.setResetSecret(true)));
        // 断言
        assertEquals(1, respVO.getSecrets().size());
        assertNotEquals(webhook.getSecret(), getSurvey().getWebhooks().get(0).getSecret());

        // 调用：切换预设，不沿用另一个平台的密钥
        item.setPreset(SurveyWebhookPresetEnum.DINGTALK.getPreset()).setResetSecret(false);
        settingService.updateWebhooks(OWNER_ID, buildWebhooksReqVO(item));
        // 断言
        assertNull(getSurvey().getWebhooks().get(0).getSecret());
    }

    @Test
    public void testUpdateWebhooks_invalid() {
        // 准备参数
        SurveySettingUpdateWebhooksReqVO.Webhook item = buildWebhookItem();

        // 调用，并断言异常：超过数量、编号不存在、没有地址
        assertServiceException(() -> settingService.updateWebhooks(OWNER_ID,
                buildWebhooksReqVO(item, item, item, item, item, item)), WEBHOOK_EXCEEDED, 5);
        assertServiceException(() -> settingService.updateWebhooks(OWNER_ID,
                buildWebhooksReqVO(buildWebhookItem().setId("not_exists"))), WEBHOOK_NOT_EXISTS);
        assertServiceException(() -> settingService.updateWebhooks(OWNER_ID,
                buildWebhooksReqVO(buildWebhookItem().setUrl(null))), WEBHOOK_URL_INVALID, "请填写「推送」的推送地址");
    }

    @Test
    public void testUpdatePublicQueries_conditionUpdatable() {
        // 准备参数：条件题设为可修改
        SurveySettingUpdatePublicQueriesReqVO.PublicQuery item = toPublicQueryItem(
                buildPublicQuery(null, "查询", "q_name", 2));
        SurveySettingUpdatePublicQueriesReqVO reqVO = buildPublicQueriesReqVO(item);

        // 调用，并断言异常：启用与停用时都不能新增
        for (boolean enabled : new boolean[]{true, false}) {
            item.setEnabled(enabled);
            assertServiceException(() -> settingService.updatePublicQueries(OWNER_ID, reqVO),
                    SETTING_INVALID, "公开查询「查询」的条件题不能设为可修改");
        }

        // 调用：条件题改为只读
        item.setEnabled(true).setFields(Collections.singletonMap("q_name", 1));
        settingService.updatePublicQueries(OWNER_ID, reqVO);
        // 断言
        SurveyDO.PublicQuery publicQuery = getSurvey().getPublicQueries().get(0);
        assertTrue(publicQuery.getEnabled());
        assertTrue(publicQuery.getQueryCode().startsWith(survey.getCode() + "_"));
        assertEquals(Collections.singletonMap("q_name", 1), publicQuery.getFields());
    }

    @Test
    public void testUpdatePublicQueries_allowUpdate() {
        // 准备参数：只有 1 道条件题，且没有密码
        SurveySettingUpdatePublicQueriesReqVO.PublicQuery item = toPublicQueryItem(
                buildPublicQuery(null, "查询", "q_name", 1)).setAllowUpdate(true);
        String reason = "公开查询「查询」允许修改时，须至少设置 2 道条件题或查询密码";

        // 调用，并断言异常：密码为空、空串、空白都不算设置
        for (String password : Arrays.asList(null, "", " ")) {
            assertServiceException(() -> settingService.updatePublicQueries(OWNER_ID,
                    buildPublicQueriesReqVO(item.setPassword(password))), SETTING_INVALID, reason);
        }

        // 调用，并断言：设置密码
        settingService.updatePublicQueries(OWNER_ID, buildPublicQueriesReqVO(item.setPassword("123456")));
        SurveyDO.PublicQuery publicQuery = getSurvey().getPublicQueries().get(0);
        assertTrue(publicQuery.getAllowUpdate());

        // 调用，并断言：沿用原密码
        item.setQueryCode(publicQuery.getQueryCode()).setPassword(null);
        settingService.updatePublicQueries(OWNER_ID, buildPublicQueriesReqVO(item));
        assertEquals("123456", getSurvey().getPublicQueries().get(0).getPassword());

        // 调用，并断言异常：清除密码
        assertServiceException(() -> settingService.updatePublicQueries(OWNER_ID,
                buildPublicQueriesReqVO(item.setPassword(""))), SETTING_INVALID, reason);

        // 调用，并断言：清除密码，同时改为 2 道条件题
        settingService.updatePublicQueries(OWNER_ID, buildPublicQueriesReqVO(
                item.setConditionKeys(Arrays.asList("q_name", "q_radio"))));
        assertNull(getSurvey().getPublicQueries().get(0).getPassword());
    }

    @Test
    public void testUpdatePublicQueries_allowUpdateDisabled() {
        // 准备参数：停用，只有 1 道条件题且没有密码
        SurveySettingUpdatePublicQueriesReqVO.PublicQuery item = toPublicQueryItem(
                buildPublicQuery(null, "查询", "q_name", 1)).setAllowUpdate(true).setEnabled(false);

        // 调用，并断言：停用时可以保存
        settingService.updatePublicQueries(OWNER_ID, buildPublicQueriesReqVO(item));
        SurveyDO.PublicQuery publicQuery = getSurvey().getPublicQueries().get(0);
        assertTrue(publicQuery.getAllowUpdate());

        // 调用，并断言异常：启用时必须满足要求
        item.setQueryCode(publicQuery.getQueryCode()).setEnabled(true);
        assertServiceException(() -> settingService.updatePublicQueries(OWNER_ID, buildPublicQueriesReqVO(item)),
                SETTING_INVALID, "公开查询「查询」允许修改时，须至少设置 2 道条件题或查询密码");
    }

    @Test
    public void testUpdatePublicQueries_allowUpdateRetained() {
        // mock 数据：规则上线前保存的配置
        SurveyDO.PublicQuery publicQuery = buildPublicQuery("code_1", "查询", "q_name", 1).setAllowUpdate(true);
        updatePublicQueries(publicQuery);

        // 调用，并断言异常：原样保留也需要补齐
        SurveySettingUpdatePublicQueriesReqVO.PublicQuery item = toPublicQueryItem(publicQuery);
        assertServiceException(() -> settingService.updatePublicQueries(OWNER_ID, buildPublicQueriesReqVO(item)),
                SETTING_INVALID, "公开查询「查询」允许修改时，须至少设置 2 道条件题或查询密码");

        // 调用：停用
        settingService.updatePublicQueries(OWNER_ID, buildPublicQueriesReqVO(item.setEnabled(false)));
        // 断言
        assertFalse(getSurvey().getPublicQueries().get(0).getEnabled());
    }

    @Test
    public void testUpdatePublicQueries_disableInvalid() {
        // mock 数据：两条无效的旧配置，分别为条件题可修改、条件题已删除
        SurveyDO.PublicQuery updatableQuery = buildPublicQuery("code_1", "查询一", "q_name", 2);
        SurveyDO.PublicQuery removedQuery = buildPublicQuery("code_2", "查询二", "q_removed", 1);
        updatePublicQueries(updatableQuery, removedQuery);
        // 准备参数
        SurveySettingUpdatePublicQueriesReqVO.PublicQuery updatableItem = toPublicQueryItem(updatableQuery);
        SurveySettingUpdatePublicQueriesReqVO reqVO = buildPublicQueriesReqVO(updatableItem, toPublicQueryItem(removedQuery));

        // 调用：停用其中一条
        updatableItem.setEnabled(false);
        settingService.updatePublicQueries(OWNER_ID, reqVO);
        // 断言：不受另一条影响
        List<SurveyDO.PublicQuery> publicQueries = getSurvey().getPublicQueries();
        assertFalse(publicQueries.get(0).getEnabled());
        assertTrue(publicQueries.get(1).getEnabled());

        // 调用，并断言异常：重新启用时需要完整校验
        updatableItem.setEnabled(true);
        assertServiceException(() -> settingService.updatePublicQueries(OWNER_ID, reqVO),
                SETTING_INVALID, "公开查询「查询一」的条件题不能设为可修改");

        // 调用：删除其中一条
        settingService.updatePublicQueries(OWNER_ID, buildPublicQueriesReqVO(toPublicQueryItem(publicQueries.get(1))));
        // 断言
        publicQueries = getSurvey().getPublicQueries();
        assertEquals(1, publicQueries.size());
        assertEquals("code_2", publicQueries.get(0).getQueryCode());
    }

    @Test
    public void testUpdatePublicQueries_anonymousDisableOne() {
        // mock 数据：两个查询均启用，条件题都已删除
        updateAnonymousSurvey(buildAnonymousQuery("query_a", true), buildAnonymousQuery("query_b", true));

        // 调用：只停用第一个
        settingService.updatePublicQueries(OWNER_ID, buildPublicQueriesReqVO(
                buildAnonymousQueryItem("query_a", false), buildAnonymousQueryItem("query_b", true)));
        // 断言：不被第二个拦截，其余配置沿用原值
        List<SurveyDO.PublicQuery> publicQueries = getSurvey().getPublicQueries();
        assertEquals(Arrays.asList(buildAnonymousQuery("query_a", false), buildAnonymousQuery("query_b", true)),
                publicQueries);
        // 断言：校验数据外发权限
        verify(permissionService).validatePermission(survey.getId(), OWNER_ID, SurveyPermissionLevelEnum.ADMIN);
    }

    @Test
    public void testUpdatePublicQueries_anonymousRemoveOne() {
        // mock 数据
        updateAnonymousSurvey(buildAnonymousQuery("query_a", true), buildAnonymousQuery("query_b", true));

        // 调用：只移除第一个
        settingService.updatePublicQueries(OWNER_ID, buildPublicQueriesReqVO(buildAnonymousQueryItem("query_b", true)));
        // 断言
        assertEquals(Collections.singletonList(buildAnonymousQuery("query_b", true)), getSurvey().getPublicQueries());
    }

    @Test
    public void testUpdatePublicQueries_anonymousEnableOrCreateDenied() {
        // mock 数据
        updateAnonymousSurvey(buildAnonymousQuery("query_a", false));

        // 调用，并断言异常：重新启用
        assertServiceException(() -> settingService.updatePublicQueries(OWNER_ID,
                buildPublicQueriesReqVO(buildAnonymousQueryItem("query_a", true))),
                SETTING_ANONYMOUS_NOT_ALLOWED, "公开查询");

        // 调用，并断言异常：新增，即使未启用
        assertServiceException(() -> settingService.updatePublicQueries(OWNER_ID,
                buildPublicQueriesReqVO(buildAnonymousQueryItem(null, false))),
                SETTING_ANONYMOUS_NOT_ALLOWED, "公开查询");
        // 断言：未保存，且两次都校验数据外发权限
        assertEquals(Collections.singletonList(buildAnonymousQuery("query_a", false)), getSurvey().getPublicQueries());
        verify(permissionService, times(2))
                .validatePermission(survey.getId(), OWNER_ID, SurveyPermissionLevelEnum.ADMIN);
    }

    @Test
    public void testGetSurveySetting_mask() {
        // mock 数据
        surveyMapper.updateById(new SurveyDO().setId(survey.getId())
                .setCollect(new SurveyDO.Collect().setPassword("collect-pwd"))
                .setWebhooks(Collections.singletonList(new SurveyDO.Webhook().setId("w_1").setName("推送")
                        .setPreset(SurveyWebhookPresetEnum.GENERIC.getPreset()).setUrl(URL).setSecret("secret-1234")))
                .setPublicQueries(Collections.singletonList(
                        buildPublicQuery("code_1", "查询", "q_name", 1).setPassword("query-pwd"))));
        // mock 方法：拥有数据外发权限
        when(permissionService.getAccess(any(), any())).thenReturn(buildAccess(true).setDataEgress(true));

        // 调用
        SurveySettingRespVO respVO = settingService.getSurveySetting(OWNER_ID, survey.getId());
        // 断言：不返回密码、密钥与完整地址
        String json = JsonUtils.toJsonString(respVO);
        for (String secret : Arrays.asList("collect-pwd", "abcdefgh", "secret-1234", "query-pwd")) {
            assertFalse(json.contains(secret), secret);
        }
        assertTrue(respVO.getCollect().getHasPassword());
        assertEquals("1234", respVO.getWebhooks().get(0).getSecretTail());
        assertTrue(respVO.getPublicQueries().get(0).getHasPassword());

        // mock 方法：没有数据外发权限
        when(permissionService.getAccess(any(), any())).thenReturn(buildAccess(false).setDataEgress(false));

        // 调用
        respVO = settingService.getSurveySetting(OTHER_USER_ID, survey.getId());
        // 断言：不返回推送与公开查询
        assertNull(respVO.getWebhooks());
        assertNull(respVO.getPublicQueries());
        assertTrue(respVO.getCollect().getHasPassword());
    }

    private SurveyDO getSurvey() {
        return surveyMapper.selectById(survey.getId());
    }

    /**
     * 模拟仅编辑协作者：可以编辑，没有数据权限
     */
    private void mockNoDataPermission() {
        doThrow(exception(SURVEY_NO_PERMISSION)).when(permissionService)
                .validatePermission(any(), any(), eq(SurveyPermissionLevelEnum.ADMIN));
    }

    private static SurveyAccessRespBO buildAccess(boolean canViewData) {
        return new SurveyAccessRespBO().setCanEdit(true).setCanViewData(canViewData).setDataEgress(false);
    }

    private void updateMaxAnswerCount(Integer maxAnswerCount) {
        surveyMapper.updateById(new SurveyDO().setId(survey.getId()).setMaxAnswerCount(maxAnswerCount));
    }

    /**
     * 改为尚未发布、没有答卷；线上版本需要显式置空
     */
    private void updateDraft() {
        surveyMapper.update(new LambdaUpdateWrapper<SurveyDO>()
                .set(SurveyDO::getStatus, SurveyStatusEnum.DRAFT.getStatus()).set(SurveyDO::getVersion, null)
                .set(SurveyDO::getAnswerCount, 0).eq(SurveyDO::getId, survey.getId()));
    }

    private void updatePublicQueries(SurveyDO.PublicQuery... publicQueries) {
        surveyMapper.updateById(new SurveyDO().setId(survey.getId()).setPublicQueries(Arrays.asList(publicQueries)));
    }

    /**
     * 将问卷改为匿名，并写入已有的公开查询
     */
    private void updateAnonymousSurvey(SurveyDO.PublicQuery... publicQueries) {
        surveyMapper.updateById(new SurveyDO().setId(survey.getId()).setAnonymous(true));
        updatePublicQueries(publicQueries);
    }

    private SurveySettingUpdateCollectReqVO buildCollectReqVO() {
        return buildCollectReqVO(new SurveyDO.Collect());
    }

    private SurveySettingUpdateCollectReqVO buildCollectReqVO(SurveyResultTypeEnum resultType) {
        return buildCollectReqVO(new SurveyDO.Collect().setResultType(resultType.getType()));
    }

    private SurveySettingUpdateCollectReqVO buildCollectReqVO(SurveyDO.Collect collect) {
        return new SurveySettingUpdateCollectReqVO().setSurveyId(survey.getId())
                .setAccessMode(SurveyAccessModeEnum.PUBLIC.getMode())
                .setCollect(toBean(collect, SurveySettingUpdateCollectReqVO.Collect.class));
    }

    /**
     * 打开收集设置，并用查询结果构建提交
     */
    private SurveySettingUpdateCollectReqVO loadCollectReqVO() {
        when(permissionService.getAccess(any(), any())).thenReturn(buildAccess(true));
        SurveySettingRespVO respVO = settingService.getSurveySetting(OWNER_ID, survey.getId());
        return new SurveySettingUpdateCollectReqVO().setSurveyId(respVO.getSurveyId())
                .setAccessMode(respVO.getAccessMode()).setMaxAnswerCount(respVO.getMaxAnswerCount())
                .setCollect(toBean(respVO.getCollect(), SurveySettingUpdateCollectReqVO.Collect.class));
    }

    private SurveySettingUpdateChannelsReqVO buildChannelsReqVO(String code, String name) {
        return new SurveySettingUpdateChannelsReqVO().setSurveyId(survey.getId()).setChannels(
                Collections.singletonList(new SurveySettingUpdateChannelsReqVO.Channel().setCode(code).setName(name)));
    }

    private SurveySettingUpdateWebhooksReqVO buildWebhooksReqVO(SurveySettingUpdateWebhooksReqVO.Webhook... items) {
        return new SurveySettingUpdateWebhooksReqVO().setSurveyId(survey.getId()).setWebhooks(Arrays.asList(items));
    }

    private static SurveySettingUpdateWebhooksReqVO.Webhook buildWebhookItem() {
        return new SurveySettingUpdateWebhooksReqVO.Webhook().setName("推送").setEnabled(true)
                .setPreset(SurveyWebhookPresetEnum.GENERIC.getPreset())
                .setEvents(Collections.singletonList(SurveyWebhookEventEnum.ANSWER_SUBMIT.getType())).setUrl(URL);
    }

    private SurveySettingUpdatePublicQueriesReqVO buildPublicQueriesReqVO(
            SurveySettingUpdatePublicQueriesReqVO.PublicQuery... items) {
        return new SurveySettingUpdatePublicQueriesReqVO().setSurveyId(survey.getId())
                .setPublicQueries(Arrays.asList(items));
    }

    private static SurveyDO.PublicQuery buildAnonymousQuery(String queryCode, boolean enabled) {
        return buildPublicQuery(queryCode, queryCode, "q_removed", 1).setEnabled(enabled)
                .setPassword("123456").setFields(Collections.emptyMap());
    }

    /**
     * 构建提交项；名称与原值不同，用于确认匿名问卷沿用原配置
     */
    private static SurveySettingUpdatePublicQueriesReqVO.PublicQuery buildAnonymousQueryItem(String queryCode,
                                                                                             boolean enabled) {
        return toPublicQueryItem(buildAnonymousQuery(queryCode, enabled)).setName("查询");
    }

    private static SurveyDO.PublicQuery buildPublicQuery(String queryCode, String name, String conditionKey,
                                                         Integer permission) {
        return new SurveyDO.PublicQuery().setQueryCode(queryCode).setName(name).setEnabled(true)
                .setConditionKeys(Collections.singletonList(conditionKey))
                .setFields(Collections.singletonMap(conditionKey, permission)).setAllowUpdate(false);
    }

    /**
     * 构建提交项；密码不回显，因此不带上
     */
    private static SurveySettingUpdatePublicQueriesReqVO.PublicQuery toPublicQueryItem(SurveyDO.PublicQuery publicQuery) {
        return toBean(publicQuery, SurveySettingUpdatePublicQueriesReqVO.PublicQuery.class).setPassword(null);
    }

}
