package cn.iocoder.yudao.module.survey.service.survey;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.SetUtils;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.validation.ValidationUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.framework.web.config.WebProperties;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.survey.controller.admin.sensitiveword.vo.SurveySensitiveWordSaveReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyAiFormulaReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyAiGenerateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyAiGenerateRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyAiGenerateStreamRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyDraftSaveReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyPublishCheckRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyQuestionImportExcelVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyQuestionImportRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateChannelsReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateCollectReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateEvaluationReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateReportShareReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateShareQueriesReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateSyncApiReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveySettingUpdateWebhooksReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting.SurveyWordTemplateRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyCreateFromTemplateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyCreateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyPageReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyStatusCountRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyTransferOwnerReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyUpdateReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.group.SurveyGroupDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyOptionQuotaDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyPermissionDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyRespondentDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyVersionDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.webhook.SurveyWebhookLogDO;
import cn.iocoder.yudao.module.survey.dal.mysql.answer.SurveyAnswerMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.group.SurveyGroupMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyOptionQuotaMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyPermissionMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyRespondentMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyVersionMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.webhook.SurveyWebhookLogMapper;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyAnswerDraftRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyAnswerOpenTimeRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyDrawPoolRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyIpLimitRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyUploadSizeRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.survey.SurveyHttpOptionRedisDAO;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyIpLimitPeriodEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyOptionQuotaTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyPermissionLevelEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuotaFullStrategyEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentScopeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentSourceEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyResultTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyViewTypeEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookEventEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookLogStatusEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookPresetEnum;
import cn.iocoder.yudao.module.survey.framework.ai.core.SurveyAiClient;
import cn.iocoder.yudao.module.survey.framework.config.SurveyProperties;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyEvaluationConfig;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyI18nConfig;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyLocaleTranslation;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlot;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlotKeyUtils;
import cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerQueryServiceImpl;
import cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerUpdateServiceImpl;
import cn.iocoder.yudao.module.survey.service.answer.SurveySubmitTestData;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyMergedQuestionRespBO;
import cn.iocoder.yudao.module.survey.service.group.SurveyGroupServiceImpl;
import cn.iocoder.yudao.module.survey.service.ocr.SurveyOcrService;
import cn.iocoder.yudao.module.survey.service.sensitiveword.SurveySensitiveWordServiceImpl;
import cn.iocoder.yudao.module.survey.service.statistics.SurveyStatisticsService;
import cn.iocoder.yudao.module.survey.service.template.SurveyTemplateService;
import cn.iocoder.yudao.module.survey.service.webhook.SurveyWebhookLogServiceImpl;
import cn.iocoder.yudao.module.survey.util.SurveyAiUtils;
import cn.iocoder.yudao.module.survey.util.SurveyWordPrintUtils;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dict.DictDataApi;
import cn.iocoder.yudao.module.system.api.mail.MailSendApi;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.sms.SmsCodeApi;
import cn.iocoder.yudao.module.system.api.social.SocialClientApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import cn.iocoder.yudao.module.system.enums.social.SocialTypeEnum;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.fasterxml.jackson.databind.JsonNode;
import com.github.yulichang.autoconfigure.MybatisPlusJoinAutoConfiguration;
import jakarta.annotation.Resource;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.AdditionalAnswers;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.part.ReasoningPart;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import reactor.core.publisher.Flux;

import javax.sql.DataSource;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.SetUtils.asSet;
import static cn.iocoder.yudao.framework.common.util.object.BeanUtils.toBean;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link SurveyServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({SurveyServiceImpl.class, SurveyPermissionServiceImpl.class, SurveyGroupServiceImpl.class,
        SurveyVersionServiceImpl.class, SurveyOptionQuotaServiceImpl.class, SurveyRespondentServiceImpl.class,
        SurveyAnswerQueryServiceImpl.class, SurveyAnswerUpdateServiceImpl.class, SurveyWebhookLogServiceImpl.class,
        SurveySensitiveWordServiceImpl.class, SurveyAnswerOpenTimeRedisDAO.class, SurveyDrawPoolRedisDAO.class, SurveyUploadSizeRedisDAO.class,
        SurveyAnswerDraftRedisDAO.class, SurveyIpLimitRedisDAO.class, SurveyProperties.class, SurveyTestData.TenantConfiguration.class,
        SurveyOptionSourceServiceImpl.class})
@ImportAutoConfiguration(MybatisPlusJoinAutoConfiguration.class) // 基类未引入，连表查询按返回类型映射时需要
@MockitoBean(types = {SurveyStatisticsService.class, DeptApi.class,
        MailSendApi.class, NotifyMessageSendApi.class, SmsCodeApi.class, WebProperties.class,
        SurveyHttpOptionRedisDAO.class, SurveyOcrService.class})
public class SurveyServiceImplTest extends BaseDbAndRedisUnitTest {

    private static final Long SURVEY_ID = 1024L;
    private static final Long OTHER_SURVEY_ID = 2048L;
    private static final String URL = "https://www.iocoder.cn/hook?token=abcdefgh";

    @Resource
    private SurveyServiceImpl surveyService;
    @Resource
    private SurveyVersionServiceImpl versionService;
    @Resource
    private SurveyGroupServiceImpl groupService;
    @MockitoSpyBean
    private SurveyPermissionServiceImpl permissionService;
    @Resource
    private SurveySensitiveWordServiceImpl sensitiveWordService;
    @Resource
    private SurveyProperties surveyProperties;

    @Resource
    private SurveyMapper surveyMapper;
    @Resource
    private SurveyVersionMapper versionMapper;
    @Resource
    private SurveyGroupMapper groupMapper;
    @Resource
    private SurveyPermissionMapper permissionMapper;
    @Resource
    private SurveyOptionQuotaMapper optionQuotaMapper;
    @Resource
    private SurveyAnswerMapper answerMapper;
    @Resource
    private SurveyWebhookLogMapper webhookLogMapper;
    @Resource
    private SurveyRespondentMapper respondentMapper;

    @Resource
    private DataSource dataSource;

    @MockitoBean
    private DictDataApi dictDataApi;
    @MockitoBean
    private SurveyTemplateService templateService;
    @MockitoBean
    private PermissionApi permissionApi;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private SurveyAiClient aiClient;
    @MockitoBean
    private SocialClientApi socialClientApi;
    @MockitoBean
    private FileApi fileApi;

    /**
     * 投放设置单测使用的问卷；由 {@link #createSettingSurvey()} 准备
     */
    private SurveyDO settingSurvey;

    @BeforeEach
    public void setUp() {
        initContext();
    }

    @AfterEach
    public void tearDown() {
        clearContext();
    }

    @Test
    public void testCreateSurvey_success() {
        // 调用
        Long id = surveyService.createSurvey(new SurveyCreateReqVO().setTitle("新问卷")
                .setTags(Arrays.asList("客户", "年度")), OWNER_ID);
        // 断言
        SurveyDO survey = surveyMapper.selectById(id);
        assertTrue(survey.getCode().matches("[0-9a-zA-Z]{8,10}"));
        assertEquals(OWNER_ID, survey.getOwnerId());
        assertEquals(TENANT_ID, survey.getTenantId());
        assertEquals(Arrays.asList("客户", "年度"), survey.getTags());
        assertEquals(SurveyStatusEnum.DRAFT.getStatus(), survey.getStatus());
        assertNull(survey.getGroupId());
        assertNull(survey.getVersion());
        assertEquals(0, survey.getDraftRevision());
        assertFalse(survey.getAnonymous());
        assertEquals(0, survey.getMaxAnswerCount());
        // 断言：内容补全默认样式，设置写入默认值
        assertNotNull(survey.getContent().getStyle().getPrimaryColor());
        assertEquals(SurveyAccessModeEnum.PUBLIC.getMode(), survey.getAccessMode());
        assertEquals(SurveyResultTypeEnum.THANKS.getType(), survey.getCollect().getResultType());
        assertFalse(survey.getCollect().getCaptchaEnabled());
        assertFalse(survey.getCollect().getOwnerMailEnabled());
        assertTrue(survey.getWebhooks().isEmpty());
        assertTrue(survey.getShareQueries().isEmpty());
    }

    @Test
    public void testCreateSurvey_description() {
        // 调用
        Long id = surveyService.createSurvey(new SurveyCreateReqVO().setTitle("新问卷")
                .setDescription("<b>说明</b><script>alert(1)</script>"), OWNER_ID);
        // 断言：说明被清洗
        assertEquals("<b>说明</b>", surveyMapper.selectById(id).getDescription());

        // 调用，并断言异常：未超过入参的长度限制，但转义后超过字段长度
        assertServiceException(() -> surveyService.createSurvey(new SurveyCreateReqVO().setTitle("新问卷")
                        .setDescription("<b>说明</b>" + StrUtil.repeat('&', 900)), OWNER_ID),
                SURVEY_CONTENT_TOO_LARGE, "问卷说明不能超过 1000 个字符");
    }

    @Test
    public void testCreateSurvey_codeUsed() {
        // mock 方法：前 2 次生成的短码已被其他租户使用
        SurveyMapper mapper = mock(SurveyMapper.class, AdditionalAnswers.delegatesTo(surveyMapper));
        doReturn(1L, 1L, 0L).when(mapper).selectCount(any(SFunction.class), any());
        ReflectionTestUtils.setField(surveyService, "surveyMapper", mapper);
        try {
            // 调用
            Long id = surveyService.createSurvey(new SurveyCreateReqVO().setTitle("新问卷"), OWNER_ID);
            // 断言：换用未使用的短码
            assertNotNull(surveyMapper.selectById(id).getCode());
            verify(mapper, times(3)).selectCount(any(SFunction.class), any());

            // mock 方法：短码始终已被使用
            doReturn(1L).when(mapper).selectCount(any(SFunction.class), any());

            // 调用，并断言异常
            assertServiceException(() -> surveyService.createSurvey(new SurveyCreateReqVO().setTitle("新问卷"), OWNER_ID),
                    SURVEY_CODE_GENERATE_FAIL);
        } finally {
            ReflectionTestUtils.setField(surveyService, "surveyMapper", surveyMapper);
        }
    }

    @Test
    public void testUpdateSurvey_anonymousLocked() {
        // mock 数据：只有一份作废答卷，且已被删除
        Long id = createSurvey(buildSurvey());
        SurveyAnswerDO answer = buildAnswer(id, SurveyAnswerStatusEnum.INVALID);
        answerMapper.insert(answer);
        answerMapper.deleteById(answer.getId());

        // 准备参数
        SurveyUpdateReqVO reqVO = buildUpdateReqVO(id).setAnonymous(true);

        // 调用，并断言异常
        assertServiceException(() -> surveyService.updateSurvey(reqVO, OWNER_ID), SURVEY_ANONYMOUS_LOCKED);
        // 断言：匿名设置已锁定
        assertEquals(Collections.singleton(id), surveyService.getAnonymousLockedSurveyIds(Collections.singleton(id)));
    }

    @Test
    public void testUpdateSurvey_anonymousChangeable() {
        // mock 数据
        Long id = createSurvey(buildSurvey());

        // 调用，并断言
        surveyService.updateSurvey(buildUpdateReqVO(id).setAnonymous(true), OWNER_ID);
        SurveyDO survey = surveyMapper.selectById(id);
        assertTrue(survey.getAnonymous());
    }

    @Test
    public void testCreateSurveyFromTemplate() {
        // 准备参数
        SurveyCreateFromTemplateReqVO reqVO = new SurveyCreateFromTemplateReqVO().setTitle("来自模板").setTemplateId(1L);
        // mock 方法
        when(templateService.getEnableTemplateSchema(eq(1L))).thenReturn(buildSchema());

        // 调用
        Long id = surveyService.createSurveyFromTemplate(reqVO, OWNER_ID);
        // 断言
        SurveyDO survey = surveyMapper.selectById(id);
        assertEquals("来自模板", survey.getTitle());
        assertEquals(buildSchema().getQuestions(), survey.getContent().getQuestions());
    }

    @Test
    public void testUpdateSurvey_anonymousShareQuery() {
        // mock 数据：已启用公开查询
        Long id = createSurvey(buildSurvey().setShareQueries(buildShareQueries(true)));

        // 调用，并断言异常
        assertServiceException(() -> surveyService.updateSurvey(buildUpdateReqVO(id).setAnonymous(true), OWNER_ID),
                SETTING_ANONYMOUS_NOT_ALLOWED, "公开查询，请先停用");
        // 断言：匿名设置没有变化
        SurveyDO survey = surveyMapper.selectById(id);
        assertFalse(survey.getAnonymous());

        // mock 数据：停用公开查询
        surveyMapper.updateById(new SurveyDO().setId(id)
                .setShareQueries(buildShareQueries(false)));

        // 调用：重新切换
        surveyService.updateSurvey(buildUpdateReqVO(id).setAnonymous(true), OWNER_ID);
        // 断言
        assertTrue(surveyMapper.selectById(id).getAnonymous());
    }

    @Test
    public void testUpdateSurvey_anonymousCheckIn() {
        // mock 数据：已开启签到核销
        Long id = createSurvey(buildSurvey().setCollect(new SurveyDO.Collect().setCheckInEnabled(true)));

        // 调用，并断言异常
        assertServiceException(() -> surveyService.updateSurvey(buildUpdateReqVO(id).setAnonymous(true), OWNER_ID),
                SETTING_ANONYMOUS_NOT_ALLOWED, "签到核销，请先关闭签到核销");
        // 断言：匿名设置没有变化
        assertFalse(surveyMapper.selectById(id).getAnonymous());
    }

    @Test
    public void testUpdateSurvey_anonymousVote() {
        // mock 数据：已公开投票结果
        Long id = createSurvey(buildSurvey().setCollect(
                new SurveyDO.Collect().setResultType(SurveyResultTypeEnum.VOTE.getType())));

        // 调用，并断言异常
        assertServiceException(() -> surveyService.updateSurvey(buildUpdateReqVO(id).setAnonymous(true), OWNER_ID),
                SETTING_ANONYMOUS_NOT_ALLOWED, "公开投票结果，请先关闭公开投票");
        // 断言：匿名设置没有变化
        SurveyDO survey = surveyMapper.selectById(id);
        assertFalse(survey.getAnonymous());

        // mock 数据：改为感谢语
        surveyMapper.updateById(new SurveyDO().setId(id).setCollect(
                new SurveyDO.Collect().setResultType(SurveyResultTypeEnum.THANKS.getType())));

        // 调用：重新切换
        surveyService.updateSurvey(buildUpdateReqVO(id).setAnonymous(true), OWNER_ID);
        // 断言
        assertTrue(surveyMapper.selectById(id).getAnonymous());
    }

    @Test
    public void testUpdateSurvey_tags() {
        // mock 数据
        Long id = createSurvey(buildSurvey());

        // 调用，并断言
        surveyService.updateSurvey(buildUpdateReqVO(id).setTags(Collections.singletonList("重点")), OWNER_ID);
        SurveyDO survey = surveyMapper.selectById(id);
        assertEquals(Collections.singletonList("重点"), survey.getTags());
    }

    @Test
    public void testUpdateSurvey_group() {
        // mock 数据：可编辑的协作者
        Long groupId = createGroup("公共分组");
        Long id = createSurvey(buildSurvey());
        createPermission(id, SurveyPermissionLevelEnum.WRITE);

        // 调用，并断言：协作者可以设置分组
        surveyService.updateSurvey(buildUpdateReqVO(id).setGroupId(groupId), OTHER_USER_ID);
        assertEquals(groupId, surveyMapper.selectById(id).getGroupId());

        // 调用，并断言：协作者可以移到未分组
        surveyService.updateSurvey(buildUpdateReqVO(id).setGroupId(null), OTHER_USER_ID);
        assertNull(surveyMapper.selectById(id).getGroupId());

        // 调用，并断言异常：分组不存在
        assertServiceException(() -> surveyService.updateSurvey(buildUpdateReqVO(id).setGroupId(groupId + 1), OWNER_ID),
                GROUP_NOT_EXISTS);
    }

    @Test
    public void testUpdateSurveyListGroupId() {
        // mock 数据：一份读写，一份只读
        Long groupId = createGroup("公共分组");
        Long writeId = createSurvey(buildSurvey());
        createPermission(writeId, SurveyPermissionLevelEnum.WRITE);
        Long readId = createSurvey(buildSurvey());
        createPermission(readId, SurveyPermissionLevelEnum.READ);

        // 调用，并断言异常：分组不存在
        assertServiceException(() -> surveyService.updateSurveyListGroupId(Collections.singleton(writeId), groupId + 1, OWNER_ID),
                GROUP_NOT_EXISTS);

        // 调用，并断言异常：任意一份不存在
        assertServiceException(() -> surveyService.updateSurveyListGroupId(Arrays.asList(writeId, -1L), groupId, OWNER_ID),
                SURVEY_NOT_EXISTS);

        // 调用，并断言：没有选择问卷时直接返回
        surveyService.updateSurveyListGroupId(Collections.emptyList(), groupId, OWNER_ID);

        // 调用，并断言异常：任意一份没有编辑权限
        assertServiceException(() -> surveyService.updateSurveyListGroupId(Arrays.asList(writeId, readId), groupId, OTHER_USER_ID),
                SURVEY_NO_PERMISSION);
        // 断言：整批都不移动
        assertNull(surveyMapper.selectById(writeId).getGroupId());

        // 调用，并断言：可编辑的协作者移动
        surveyService.updateSurveyListGroupId(Collections.singleton(writeId), groupId, OTHER_USER_ID);
        assertEquals(groupId, surveyMapper.selectById(writeId).getGroupId());
        assertNull(surveyMapper.selectById(readId).getGroupId());

        // 调用，并断言：负责人移到未分组
        surveyService.updateSurveyListGroupId(Arrays.asList(writeId, readId), null, OWNER_ID);
        assertNull(surveyMapper.selectById(writeId).getGroupId());
    }

    @Test
    public void testUpdateSurveyListGroupId_admin() {
        // mock 数据
        Long groupId = createGroup("公共分组");
        Long id = createSurvey(buildSurvey());
        // mock 方法：超级管理员，不是负责人与协作者
        when(permissionApi.hasAnyRoles(eq(OTHER_USER_ID), any(String[].class))).thenReturn(true);

        // 调用
        surveyService.updateSurveyListGroupId(Collections.singleton(id), groupId, OTHER_USER_ID);
        // 断言
        assertEquals(groupId, surveyMapper.selectById(id).getGroupId());
    }

    @Test
    public void testTransferSurveyOwner() {
        // mock 数据
        Long groupId = createGroup("公共分组");
        Long id = createSurvey(buildSurvey().setGroupId(groupId));
        permissionMapper.insert(new SurveyPermissionDO().setSurveyId(id).setUserId(OTHER_USER_ID)
                .setLevel(SurveyPermissionLevelEnum.WRITE.getLevel()));
        when(adminUserApi.getUser(OTHER_USER_ID)).thenReturn(new AdminUserRespDTO().setId(OTHER_USER_ID)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()));

        // 调用
        surveyService.transferSurveyOwner(new SurveyTransferOwnerReqVO().setId(id)
                .setNewOwnerId(OTHER_USER_ID).setKeepCollaborator(true), OWNER_ID);
        // 断言：新负责人不再是协作者，原负责人保留为协作者，分组保持不变
        SurveyDO survey = surveyMapper.selectById(id);
        assertEquals(OTHER_USER_ID, survey.getOwnerId());
        assertEquals(groupId, survey.getGroupId());
        List<SurveyPermissionDO> collaborators = permissionMapper.selectList(SurveyPermissionDO::getSurveyId, id);
        assertEquals(Collections.singletonList(OWNER_ID), convertList(collaborators, SurveyPermissionDO::getUserId));
        assertEquals(SurveyPermissionLevelEnum.WRITE.getLevel(), collaborators.get(0).getLevel());
    }

    @Test
    public void testResumeSurvey_anonymousNotPublished() {
        // mock 数据：线上版本为实名，暂停后改为匿名
        Long id = createSurvey(buildSurvey().setStatus(SurveyStatusEnum.PAUSED.getStatus()).setAnonymous(true));
        SurveyVersionDO version = createVersion(id);
        surveyMapper.updateById(new SurveyDO().setId(id).setVersion(version.getVersion()));

        // 调用，并断言异常
        assertServiceException(() -> surveyService.resumeSurvey(id, OWNER_ID), SURVEY_ANONYMOUS_NOT_PUBLISHED);
    }

    @Test
    public void testResumeSurvey_success() {
        // mock 数据
        Long id = createPausedSurvey();

        // 调用
        surveyService.resumeSurvey(id, OWNER_ID);
        // 断言
        assertEquals(SurveyStatusEnum.COLLECTING.getStatus(), surveyMapper.selectById(id).getStatus());
    }

    @Test
    public void testCopySurvey() {
        // mock 数据：设置含密码、渠道、推送与公开查询
        SurveyDO source = buildSurvey().setStatus(SurveyStatusEnum.COLLECTING.getStatus()).setVersion(3)
                .setDraftRevision(7).setAnswerCount(5).setViewCount(9).setAccessMode(SurveyAccessModeEnum.PASSWORD.getMode())
                .setCollect(new SurveyDO.Collect().setPassword("abc123").setSyncApiEnabled(true).setSyncApiKey("sync-key")
                        .setReportShareEnabled(true).setReportSharePassword("report-pwd")
                        .setResultType(SurveyResultTypeEnum.THANKS.getType()).setResultMessage("感谢"))
                .setChannels(Collections.singletonList(new SurveyDO.Channel().setCode("wechat").setName("公众号")))
                .setWebhooks(Collections.singletonList(new SurveyDO.Webhook().setId("w_1").setSecret("SEC123")))
                .setShareQueries(buildShareQueries(true));
        Long id = createSurvey(source);
        createQuota(id, SurveySlotKeyUtils.option("q_1", "o_yes"));

        // 调用
        Long newId = surveyService.copySurvey(id, OWNER_ID);
        // 断言：主档
        SurveyDO copy = surveyMapper.selectById(newId);
        assertEquals("满意度调查 - 副本", copy.getTitle());
        assertNotEquals(source.getCode(), copy.getCode());
        assertEquals(SurveyStatusEnum.DRAFT.getStatus(), copy.getStatus());
        assertNull(copy.getVersion());
        assertEquals(0, copy.getDraftRevision());
        assertEquals(0, copy.getAnswerCount());
        assertEquals(0, copy.getViewCount());
        // 断言：内容一致
        assertEquals(surveyMapper.selectById(id).getContent(), copy.getContent());
        // 断言：密码、数据同步 API、公开统计报表、推送与公开查询不复制
        assertNull(copy.getCollect().getPassword());
        assertNull(copy.getCollect().getReportShareEnabled());
        assertNull(copy.getCollect().getReportSharePassword());
        assertNull(copy.getCollect().getSyncApiEnabled());
        assertNull(copy.getCollect().getSyncApiKey());
        assertEquals("感谢", copy.getCollect().getResultMessage());
        assertEquals("wechat", copy.getChannels().get(0).getCode());
        assertTrue(copy.getWebhooks().isEmpty());
        assertTrue(copy.getShareQueries().isEmpty());
        // 断言：名额从 0 开始占用
        List<SurveyOptionQuotaDO> quotas = optionQuotaMapper.selectList(SurveyOptionQuotaDO::getSurveyId, newId);
        assertEquals(1, quotas.size());
        assertEquals("q_1", quotas.get(0).getQuestionKey());
        assertEquals("o_yes", quotas.get(0).getItemKey());
        assertEquals(10, quotas.get(0).getLimitCount());
        assertEquals(0, quotas.get(0).getUsedCount());
    }

    @Test
    public void testCopySurvey_collaborator() {
        // mock 数据
        Long groupId = createGroup("公共分组");
        Long id = createSurvey(buildSurvey().setGroupId(groupId));
        createPermission(id, SurveyPermissionLevelEnum.WRITE);

        // 调用
        Long newId = surveyService.copySurvey(id, OTHER_USER_ID);
        // 断言：继承原问卷的分组
        SurveyDO copy = surveyMapper.selectById(newId);
        assertEquals(OTHER_USER_ID, copy.getOwnerId());
        assertEquals(groupId, copy.getGroupId());
    }

    @Test
    public void testDeleteSurvey_collecting() {
        Long id = createSurvey(buildSurvey().setStatus(SurveyStatusEnum.COLLECTING.getStatus()));
        assertServiceException(() -> surveyService.deleteSurvey(id, OWNER_ID), SURVEY_DELETE_FAIL_COLLECTING);
    }

    @Test
    public void testPauseSurvey_viewDataCollaborator() {
        // mock 数据：只读的协作者
        Long id = createSurvey(buildSurvey().setStatus(SurveyStatusEnum.COLLECTING.getStatus()));
        permissionMapper.insert(new SurveyPermissionDO().setSurveyId(id).setUserId(OTHER_USER_ID)
                .setLevel(SurveyPermissionLevelEnum.READ.getLevel()));

        // 调用，并断言异常
        assertThrows(ServiceException.class, () -> surveyService.pauseSurvey(id, OTHER_USER_ID));
        // 断言：仍在收集中
        assertEquals(SurveyStatusEnum.COLLECTING.getStatus(), surveyMapper.selectById(id).getStatus());
    }

    @Test
    public void testDeleteSurvey_collaborator() {
        // mock 数据：读写的协作者
        Long id = createSurvey(buildSurvey());
        permissionMapper.insert(new SurveyPermissionDO().setSurveyId(id).setUserId(OTHER_USER_ID)
                .setLevel(SurveyPermissionLevelEnum.WRITE.getLevel()));

        // 调用，并断言异常
        assertThrows(ServiceException.class, () -> surveyService.deleteSurvey(id, OTHER_USER_ID));
        // 断言：问卷未移入回收站
        assertEquals(SurveyStatusEnum.DRAFT.getStatus(), surveyMapper.selectById(id).getStatus());
    }

    @Test
    public void testChangeStatus_statusError() {
        // mock 数据
        Long draftId = createSurvey(buildSurvey());
        Long collectingId = createPausedSurvey();
        surveyService.resumeSurvey(collectingId, OWNER_ID);

        // 调用，并断言异常：未在收集中不能暂停，收集中不能重复恢复
        assertServiceException(() -> surveyService.pauseSurvey(draftId, OWNER_ID), SURVEY_STATUS_ERROR);
        assertServiceException(() -> surveyService.resumeSurvey(collectingId, OWNER_ID), SURVEY_STATUS_ERROR);

        // 调用：暂停
        surveyService.pauseSurvey(collectingId, OWNER_ID);
        // 断言
        assertEquals(SurveyStatusEnum.PAUSED.getStatus(), surveyMapper.selectById(collectingId).getStatus());
    }

    @Test
    public void testDeleteAndRestoreSurvey() {
        // mock 数据
        Long id = createSurvey(buildSurvey());

        // 调用：移入回收站
        surveyService.deleteSurvey(id, OWNER_ID);
        // 断言：没有删除，只改为回收站状态
        assertEquals(SurveyStatusEnum.RECYCLED.getStatus(), surveyMapper.selectById(id).getStatus());
        assertEquals(Collections.singletonList(id), getRecycleIds(OWNER_ID));

        // 调用，并断言：其他用户看不到
        assertTrue(getRecycleIds(OTHER_USER_ID).isEmpty());

        // 调用，并断言异常：其他用户不能恢复
        assertServiceException(() -> surveyService.restoreSurvey(id, OTHER_USER_ID), SURVEY_NO_PERMISSION);

        // mock 数据：切换到其他租户
        TenantContextHolder.setTenantId(OTHER_TENANT_ID);

        // 调用，并断言：其他租户看不到
        assertTrue(getRecycleIds(OWNER_ID).isEmpty());

        // 调用，并断言异常：其他租户不能恢复或彻底删除
        assertServiceException(() -> surveyService.restoreSurvey(id, OWNER_ID), SURVEY_NOT_IN_RECYCLE);
        assertServiceException(() -> surveyService.deleteSurveyPermanently(id, "满意度调查", OWNER_ID), SURVEY_NOT_IN_RECYCLE);

        // mock 数据：切换回本租户
        TenantContextHolder.setTenantId(TENANT_ID);

        // 调用：恢复
        surveyService.restoreSurvey(id, OWNER_ID);
        // 断言：从未发布的恢复为草稿
        assertEquals(SurveyStatusEnum.DRAFT.getStatus(), surveyMapper.selectById(id).getStatus());

        // 调用，并断言异常：不能重复恢复
        assertServiceException(() -> surveyService.restoreSurvey(id, OWNER_ID), SURVEY_NOT_IN_RECYCLE);
    }

    @Test
    public void testRestoreSurvey_published() {
        // mock 数据：发布过的问卷
        Long id = createPausedSurvey();
        surveyService.deleteSurvey(id, OWNER_ID);

        // 调用
        surveyService.restoreSurvey(id, OWNER_ID);
        // 断言：恢复为已暂停
        assertEquals(SurveyStatusEnum.PAUSED.getStatus(), surveyMapper.selectById(id).getStatus());
    }

    @Test
    public void testRestoreSurveyList_success() {
        // mock 数据：未发布、发布过的问卷各 1 份
        Long draftId = createSurvey(buildSurvey());
        Long pausedId = createPausedSurvey();
        surveyService.deleteSurvey(draftId, OWNER_ID);
        surveyService.deleteSurvey(pausedId, OWNER_ID);

        // 调用：重复的编号只处理一次
        surveyService.restoreSurveyList(Arrays.asList(draftId, pausedId, draftId), OWNER_ID);
        // 断言
        assertEquals(SurveyStatusEnum.DRAFT.getStatus(), surveyMapper.selectById(draftId).getStatus());
        assertEquals(SurveyStatusEnum.PAUSED.getStatus(), surveyMapper.selectById(pausedId).getStatus());
    }

    @Test
    public void testRestoreSurveyList_rollback() {
        // mock 数据：recycledId 在回收站中，activeId 不在
        Long recycledId = createSurvey(buildSurvey());
        surveyService.deleteSurvey(recycledId, OWNER_ID);
        Long activeId = createSurvey(buildSurvey());

        // 调用，并断言异常：无权限、包含不在回收站的问卷
        assertServiceException(() -> surveyService.restoreSurveyList(Collections.singletonList(recycledId), OTHER_USER_ID),
                SURVEY_NO_PERMISSION);
        assertServiceException(() -> surveyService.restoreSurveyList(Arrays.asList(recycledId, activeId), OWNER_ID),
                SURVEY_NOT_IN_RECYCLE);
        // 断言：整批都没有恢复
        assertEquals(SurveyStatusEnum.RECYCLED.getStatus(), surveyMapper.selectById(recycledId).getStatus());
    }

    @Test
    public void testRecycledSurvey_hidden() {
        // mock 数据：发布过、有协作者的问卷，移入回收站
        Long id = createPausedSurvey();
        createPermission(id, SurveyPermissionLevelEnum.WRITE);
        surveyService.deleteSurvey(id, OWNER_ID);

        // 调用，并断言：各列表都不展示
        assertTrue(getPageIds(OWNER_ID, SurveyViewTypeEnum.OWNED).isEmpty());
        assertTrue(getPageIds(OWNER_ID, SurveyViewTypeEnum.ALL).isEmpty());
        assertTrue(getPageIds(OTHER_USER_ID, SurveyViewTypeEnum.COLLABORATED).isEmpty());
        assertTrue(surveyService.getRecentSurveyList(null, 10, OWNER_ID).isEmpty());
        assertTrue(surveyService.getSurveyList(Collections.singleton(id)).isEmpty());
        assertEquals(0L, surveyService.getSurveyStatusCount(buildPageReqVO(SurveyViewTypeEnum.OWNED), OWNER_ID).getTotal());

        // 调用，并断言异常：负责人也不能查看或操作
        assertServiceException(() -> surveyService.getSurvey(id, OWNER_ID), SURVEY_NOT_EXISTS);
        assertServiceException(() -> surveyService.updateSurvey(buildUpdateReqVO(id), OWNER_ID), SURVEY_NOT_EXISTS);
        assertServiceException(() -> surveyService.copySurvey(id, OWNER_ID), SURVEY_NOT_EXISTS);
        assertServiceException(() -> surveyService.resumeSurvey(id, OWNER_ID), SURVEY_NOT_EXISTS);
        assertServiceException(() -> surveyService.deleteSurvey(id, OWNER_ID), SURVEY_NOT_EXISTS);
        assertServiceException(() -> surveyService.updateSurveyListGroupId(Collections.singleton(id), null, OWNER_ID),
                SURVEY_NOT_EXISTS);
    }

    @Test
    public void testDeleteSurveyPermanently() {
        // mock 数据
        Long id = createSurveyWithRelations();
        Long otherId = createSurveyWithRelations();
        surveyService.deleteSurvey(id, OWNER_ID);

        // 调用，并断言异常：标题不一致
        assertServiceException(() -> surveyService.deleteSurveyPermanently(id, "错误标题", OWNER_ID), SURVEY_PURGE_TITLE_NOT_MATCH);

        // 调用
        surveyService.deleteSurveyPermanently(id, "满意度调查", OWNER_ID);
        // 断言：主档与关联数据均逻辑删除，其他问卷不受影响
        assertPermanentlyDeleted(id);
        assertNotNull(surveyMapper.selectById(otherId));
        assertRelationCount(otherId, 1);
    }

    @Test
    public void testDeleteSurveyPermanently_deletedAnswer() {
        // mock 数据：答卷此前已被逻辑删除
        Long id = createSurveyWithRelations();
        answerMapper.deleteById(answerMapper.selectOne(SurveyAnswerDO::getSurveyId, id).getId());
        surveyService.deleteSurvey(id, OWNER_ID);

        // 调用
        surveyService.deleteSurveyPermanently(id, "满意度调查", OWNER_ID);
        // 断言：此前已删除的答卷不影响清除
        assertPermanentlyDeleted(id);

        // 调用，并断言异常：不能恢复，也不能重复清除
        assertServiceException(() -> surveyService.restoreSurvey(id, OWNER_ID), SURVEY_NOT_IN_RECYCLE);
        assertServiceException(() -> surveyService.deleteSurveyPermanently(id, "满意度调查", OWNER_ID),
                SURVEY_NOT_IN_RECYCLE);
    }

    @Test
    public void testGetSurveyPage_viewType() {
        // mock 数据：负责、协作、无关、其他租户各一个
        Long ownedId = createSurvey(buildSurvey());
        Long collaboratedId = createSurvey(buildSurvey().setOwnerId(OTHER_USER_ID));
        permissionMapper.insert(new SurveyPermissionDO().setSurveyId(collaboratedId).setUserId(OWNER_ID)
                .setLevel(SurveyPermissionLevelEnum.WRITE.getLevel()));
        Long strangerId = createSurvey(buildSurvey().setOwnerId(OTHER_USER_ID));
        TenantContextHolder.setTenantId(OTHER_TENANT_ID);
        createSurvey(buildSurvey());
        TenantContextHolder.setTenantId(TENANT_ID);

        // 调用，并断言
        assertEquals(Collections.singletonList(ownedId), getPageIds(OWNER_ID, SurveyViewTypeEnum.OWNED));
        assertEquals(Collections.singletonList(collaboratedId), getPageIds(OWNER_ID, SurveyViewTypeEnum.COLLABORATED));
        assertEquals(Arrays.asList(collaboratedId, ownedId), getPageIds(OWNER_ID, SurveyViewTypeEnum.ALL));

        // mock 方法：管理员
        when(permissionApi.hasAnyRoles(eq(OWNER_ID), any(String[].class))).thenReturn(true);

        // 调用，并断言：管理员可见全部
        assertEquals(Arrays.asList(strangerId, collaboratedId, ownedId), getPageIds(OWNER_ID, SurveyViewTypeEnum.ALL));
    }

    @Test
    public void testGetSurveyPage_duplicatePermission() {
        // mock 数据：并发添加时，同一协作者有两条记录；另有一条协作记录已被移除
        Long id = createSurvey(buildSurvey().setAnswerCount(3)
                .setChannels(Collections.singletonList(new SurveyDO.Channel().setCode("wechat").setName("公众号"))));
        createPermission(id, SurveyPermissionLevelEnum.WRITE);
        createPermission(id, SurveyPermissionLevelEnum.WRITE);
        Long removedId = createSurvey(buildSurvey());
        createPermission(removedId, SurveyPermissionLevelEnum.WRITE);
        permissionMapper.delete(SurveyPermissionDO::getSurveyId, removedId);

        // 调用，并断言：各视图的列表与总数都不重复，且不包含已移除协作的问卷
        for (SurveyViewTypeEnum viewType : Arrays.asList(SurveyViewTypeEnum.COLLABORATED, SurveyViewTypeEnum.ALL)) {
            PageResult<SurveyDO> pageResult = surveyService.getSurveyPage(buildPageReqVO(viewType), OTHER_USER_ID);
            assertEquals(1L, pageResult.getTotal());
            assertEquals(Collections.singletonList(id), convertList(pageResult.getList(), SurveyDO::getId));
            assertEquals(1L, surveyService.getSurveyStatusCount(buildPageReqVO(viewType), OTHER_USER_ID).getTotal());
        }
        // 断言：JSON 字段正常解析
        SurveyDO survey = surveyService.getRecentSurveyList(null, 10, OTHER_USER_ID).get(0);
        assertEquals(surveyMapper.selectById(id).getContent(), survey.getContent());
        assertEquals("wechat", survey.getChannels().get(0).getCode());

        // 调用，并断言：首页的数量与回收总量不重复统计
        assertEquals(1, surveyService.getRecentSurveyList(null, 10, OTHER_USER_ID).size());
        assertEquals(1L, surveyMapper.selectCountByVisible(OTHER_USER_ID, false, null));
        assertEquals(3L, selectAnswerCountSum());
    }

    @Test
    public void testBuildSurveyVOList() {
        // mock 数据：一份协作的草稿，一份已发布且没有修改
        Long draftId = createSurvey(buildSurvey());
        createPermission(draftId, SurveyPermissionLevelEnum.WRITE);
        Long publishedId = createSurvey(buildSurvey());
        surveyService.publish(publishedId, null, OWNER_ID);
        // mock 方法
        when(adminUserApi.getUserMap(Collections.singleton(OWNER_ID))).thenReturn(
                Collections.singletonMap(OWNER_ID, new AdminUserRespDTO().setId(OWNER_ID).setNickname("芋艿")));

        // 调用
        List<SurveyRespVO> list = surveyService.buildSurveyVOList(Arrays.asList(
                surveyMapper.selectById(publishedId), surveyMapper.selectById(draftId)), OTHER_USER_ID);
        // 断言：保持顺序，权限级别取当前用户的
        assertEquals(Arrays.asList(publishedId, draftId), convertList(list, SurveyRespVO::getId));
        assertEquals("芋艿", list.get(0).getOwnerName());
        assertFalse(list.get(0).getHasUnpublishedChange());
        assertFalse(list.get(0).getAnonymousLocked());
        assertTrue(list.get(1).getHasUnpublishedChange());
        assertEquals(SurveyPermissionLevelEnum.WRITE.getLevel(), list.get(1).getPermissionLevel());

        // 调用，并断言：空列表
        assertTrue(surveyService.buildSurveyVOList(Collections.emptyList(), OTHER_USER_ID).isEmpty());
    }

    @Test
    public void testSelectAnswerCountSum() {
        // 调用，并断言：没有可见的问卷
        assertEquals(0L, selectAnswerCountSum());

        // mock 数据：负责的问卷，同时有本人的协作记录
        Long ownedId = createSurvey(buildSurvey().setAnswerCount(2));
        surveyMapper.updateById(new SurveyDO().setId(ownedId).setOwnerId(OTHER_USER_ID));
        createPermission(ownedId, SurveyPermissionLevelEnum.WRITE);
        // mock 数据：协作的问卷，协作记录重复
        Long collaboratedId = createSurvey(buildSurvey().setAnswerCount(3));
        createPermission(collaboratedId, SurveyPermissionLevelEnum.WRITE);
        createPermission(collaboratedId, SurveyPermissionLevelEnum.WRITE);
        // mock 数据：无关、已移除协作、已移入回收站的问卷
        createSurvey(buildSurvey().setAnswerCount(10));
        Long removedId = createSurvey(buildSurvey().setAnswerCount(20));
        createPermission(removedId, SurveyPermissionLevelEnum.WRITE);
        permissionMapper.delete(SurveyPermissionDO::getSurveyId, removedId);
        Long recycledId = createSurvey(buildSurvey().setAnswerCount(40));
        createPermission(recycledId, SurveyPermissionLevelEnum.WRITE);
        surveyMapper.updateById(new SurveyDO().setId(recycledId).setStatus(SurveyStatusEnum.RECYCLED.getStatus()));

        // 调用，并断言：每份问卷只累计一次
        assertEquals(5L, selectAnswerCountSum());
    }

    private Long selectAnswerCountSum() {
        return surveyMapper.selectAnswerCountSum(OTHER_USER_ID, convertSet(
                permissionMapper.selectListByUserId(OTHER_USER_ID), SurveyPermissionDO::getSurveyId));
    }

    @Test
    public void testGetSurveyPage_groupAndTag() {
        // mock 数据
        Long parentId = createGroup("上级");
        SurveyGroupDO child = new SurveyGroupDO().setParentId(parentId).setName("下级").setSort(0);
        groupMapper.insert(child);
        Long id = createSurvey(buildSurvey().setGroupId(child.getId()).setTags(Arrays.asList("客户", "年度")));
        Long ungroupedId = createSurvey(buildSurvey().setTags(Collections.singletonList("客户满意")));

        // 调用，并断言：按上级分组查询时包含下级
        SurveyPageReqVO reqVO = buildPageReqVO(SurveyViewTypeEnum.OWNED).setGroupId(parentId);
        assertEquals(Collections.singletonList(id), convertList(surveyService.getSurveyPage(reqVO, OWNER_ID).getList(), SurveyDO::getId));

        // 调用，并断言：标签按完整匹配
        reqVO = buildPageReqVO(SurveyViewTypeEnum.OWNED).setTag("客户");
        assertEquals(Collections.singletonList(id), convertList(surveyService.getSurveyPage(reqVO, OWNER_ID).getList(), SurveyDO::getId));

        // 调用，并断言：只查未分组的
        reqVO = buildPageReqVO(SurveyViewTypeEnum.OWNED).setGroupId(SurveyPageReqVO.GROUP_ID_UNGROUPED);
        assertEquals(Collections.singletonList(ungroupedId), convertList(surveyService.getSurveyPage(reqVO, OWNER_ID).getList(), SurveyDO::getId));

        // 调用，并断言：分组不存在时查无结果，不会退化为查询全部
        reqVO = buildPageReqVO(SurveyViewTypeEnum.OWNED).setGroupId(child.getId() + 1);
        assertTrue(surveyService.getSurveyPage(reqVO, OWNER_ID).getList().isEmpty());
        assertEquals(0L, surveyService.getSurveyStatusCount(reqVO, OWNER_ID).getTotal());
    }

    @Test
    public void testGetSurveyPage_groupAllViews() {
        // mock 数据：负责人与协作者共用同一个分组
        Long groupId = createGroup("公共分组");
        Long groupedId = createSurvey(buildSurvey().setGroupId(groupId));
        createPermission(groupedId, SurveyPermissionLevelEnum.WRITE);
        Long ungroupedId = createSurvey(buildSurvey());
        createPermission(ungroupedId, SurveyPermissionLevelEnum.WRITE);
        Long recycledId = createSurvey(buildSurvey().setGroupId(groupId));
        surveyService.deleteSurvey(recycledId, OWNER_ID);
        Long recycledUngroupedId = createSurvey(buildSurvey());
        surveyService.deleteSurvey(recycledUngroupedId, OWNER_ID);

        // 调用，并断言：各视图都按分组筛选
        assertGroupPage(OWNER_ID, SurveyViewTypeEnum.OWNED, groupId, groupedId, ungroupedId);
        assertGroupPage(OTHER_USER_ID, SurveyViewTypeEnum.COLLABORATED, groupId, groupedId, ungroupedId);
        assertGroupPage(OTHER_USER_ID, SurveyViewTypeEnum.ALL, groupId, groupedId, ungroupedId);
        assertGroupPage(OWNER_ID, SurveyViewTypeEnum.RECYCLE, groupId, recycledId, recycledUngroupedId);

        // 调用，并断言：状态数量同样按分组筛选
        assertEquals(1L, surveyService.getSurveyStatusCount(
                buildPageReqVO(SurveyViewTypeEnum.COLLABORATED).setGroupId(groupId), OTHER_USER_ID).getTotal());
    }

    @Test
    public void testGetSurveyCountMapByGroupId() {
        // mock 数据：两个负责人各一份，另有未分组、回收站内的问卷
        Long groupId = createGroup("公共分组");
        createSurvey(buildSurvey().setGroupId(groupId));
        createSurvey(buildSurvey().setGroupId(groupId).setOwnerId(OTHER_USER_ID));
        createSurvey(buildSurvey());
        surveyService.deleteSurvey(createSurvey(buildSurvey().setGroupId(groupId)), OWNER_ID);

        // 调用，并断言
        assertEquals(Collections.singletonMap(groupId, 2), surveyService.getSurveyCountMapByGroupId());
    }

    @Test
    public void testGetSurveyStatusCount() {
        // mock 数据
        createSurvey(buildSurvey());
        createSurvey(buildSurvey().setStatus(SurveyStatusEnum.COLLECTING.getStatus()));
        createSurvey(buildSurvey().setStatus(SurveyStatusEnum.PAUSED.getStatus()));
        createSurvey(buildSurvey().setStatus(SurveyStatusEnum.PAUSED.getStatus()));

        // 调用，并断言
        SurveyStatusCountRespVO count = surveyService.getSurveyStatusCount(
                buildPageReqVO(SurveyViewTypeEnum.OWNED), OWNER_ID);
        assertEquals(new SurveyStatusCountRespVO().setTotal(4L).setDraft(1L).setCollecting(1L).setPaused(2L), count);
    }

    @Test
    public void testSaveDraft_success() {
        // mock 数据
        Long id = createSurvey(buildSurvey());
        // 准备参数：标题带有脚本，应当被清洗
        SurveySchema schema = buildSchema();
        schema.getQuestions().get(0).setTitle("<b>是否参加</b><script>alert(1)</script>");

        // 调用
        surveyService.saveDraft(new SurveyDraftSaveReqVO().setId(id).setTitle("新标题")
                .setDescription("<b>说明</b><script>alert(1)</script>").setContent(schema).setDraftRevision(0), OWNER_ID);
        // 断言
        SurveyDO survey = surveyMapper.selectById(id);
        assertEquals("新标题", survey.getTitle());
        assertEquals("<b>说明</b>", survey.getDescription());
        assertEquals("<b>是否参加</b>", survey.getContent().getQuestions().get(0).getTitle());
    }

    @Test
    public void testSaveDraft_draftRevision() {
        // mock 数据
        Long id = createSurvey(buildSurvey());
        // 准备参数
        SurveySchema schema = buildSchema();
        schema.getQuestions().get(0).setTitle("修改后");

        // 调用，并断言：修订号一致时保存，并加 1
        assertEquals(1, surveyService.saveDraft(new SurveyDraftSaveReqVO().setId(id).setTitle("第一次")
                .setContent(buildSchema()).setDraftRevision(0), OWNER_ID));
        assertEquals(2, surveyService.saveDraft(new SurveyDraftSaveReqVO().setId(id).setTitle("第二次")
                .setContent(schema).setDraftRevision(1), OWNER_ID));
        // 断言：内容完整写入
        SurveyDO survey = surveyMapper.selectById(id);
        assertEquals(2, survey.getDraftRevision());
        assertEquals("第二次", survey.getTitle());
        assertEquals(schema, survey.getContent());

        // 调用，并断言异常：接口必须传入修订号，避免旧页面不经校验就覆盖
        assertThrows(ConstraintViolationException.class, () -> ValidationUtils.validate(
                new SurveyDraftSaveReqVO().setId(id).setTitle("第三次").setContent(schema)));
    }

    @Test
    public void testSaveDraft_surveyUpdated() {
        // mock 数据：设计器打开修订号 0 的草稿后，标题、说明、匿名在列表中被修改
        Long id = createSurvey(buildSurvey());
        surveyService.updateSurvey(buildUpdateReqVO(id).setTitle("列表改的标题"), OWNER_ID);

        // 调用，并断言异常：设计器的自动保存不能覆盖列表的修改
        assertServiceException(() -> surveyService.saveDraft(new SurveyDraftSaveReqVO().setId(id).setTitle("设计器的标题")
                .setContent(buildSchema()).setDraftRevision(0), OWNER_ID), SURVEY_DRAFT_CONFLICT);
        // 断言
        SurveyDO survey = surveyMapper.selectById(id);
        assertEquals("列表改的标题", survey.getTitle());
        assertEquals(1, survey.getDraftRevision());

        // 调用，并断言：说明、匿名变化时，同样递增修订号
        surveyService.updateSurvey(buildUpdateReqVO(id).setTitle("列表改的标题").setDescription("新说明"), OWNER_ID);
        assertEquals(2, surveyMapper.selectById(id).getDraftRevision());
        surveyService.updateSurvey(buildUpdateReqVO(id).setTitle("列表改的标题").setDescription("新说明")
                .setAnonymous(true), OWNER_ID);
        assertEquals(3, surveyMapper.selectById(id).getDraftRevision());
    }

    @Test
    public void testUpdateSurvey_draftRevision() {
        // mock 数据：修订号 0 的草稿已被设计器修改
        Long id = createSurvey(buildSurvey());
        surveyService.saveDraft(new SurveyDraftSaveReqVO().setId(id).setTitle("设计器的标题")
                .setContent(buildSchema()).setDraftRevision(0), OWNER_ID);

        // 调用，并断言异常：编辑弹窗打开时的修订号已过期
        assertServiceException(() -> surveyService.updateSurvey(buildUpdateReqVO(id).setTitle("列表改的标题")
                .setDraftRevision(0), OWNER_ID), SURVEY_DRAFT_CONFLICT);
        // 断言
        assertEquals("设计器的标题", surveyMapper.selectById(id).getTitle());

        // 调用，并断言：修订号一致时保存，并加 1
        surveyService.updateSurvey(buildUpdateReqVO(id).setTitle("列表改的标题").setDraftRevision(1), OWNER_ID);
        assertEquals("列表改的标题", surveyMapper.selectById(id).getTitle());
        assertEquals(2, surveyMapper.selectById(id).getDraftRevision());
    }

    @Test
    public void testUpdateSurvey_draftNotChanged() {
        // mock 数据
        Long id = createSurvey(buildSurvey());
        surveyService.updateSurvey(buildUpdateReqVO(id), OWNER_ID);
        Integer draftRevision = surveyMapper.selectById(id).getDraftRevision();

        // 调用：只修改标签
        surveyService.updateSurvey(buildUpdateReqVO(id).setTags(Collections.singletonList("新标签")), OWNER_ID);
        // 断言：不影响已打开的设计器
        SurveyDO survey = surveyMapper.selectById(id);
        assertEquals(Collections.singletonList("新标签"), survey.getTags());
        assertEquals(draftRevision, survey.getDraftRevision());
    }

    @Test
    public void testSaveDraft_conflict() {
        // mock 数据：修订号 0 的草稿已被他人修改
        Long id = createSurvey(buildSurvey());
        SurveySchema schema = buildSchema();
        schema.getQuestions().get(0).setTitle("他人的修改");
        surveyService.saveDraft(new SurveyDraftSaveReqVO().setId(id).setTitle("他人的标题")
                .setContent(schema).setDraftRevision(0), OWNER_ID);

        // 调用，并断言异常
        assertServiceException(() -> surveyService.saveDraft(new SurveyDraftSaveReqVO().setId(id).setTitle("过期的标题")
                .setContent(buildSchema()).setDraftRevision(0), OWNER_ID), SURVEY_DRAFT_CONFLICT);
        // 断言：没有覆盖他人的修改
        SurveyDO survey = surveyMapper.selectById(id);
        assertEquals(1, survey.getDraftRevision());
        assertEquals("他人的标题", survey.getTitle());
        assertEquals(schema, survey.getContent());
    }

    @Test
    public void testSaveDraft_concurrently() throws Exception {
        // mock 数据
        Long id = createSurvey(buildSurvey());

        // 调用：基于同一修订号，同时保存 4 次
        List<Throwable> errors = SurveySubmitTestData.runConcurrently(4, index -> surveyService.saveDraft(
                new SurveyDraftSaveReqVO().setId(id).setTitle("标题 " + index).setContent(buildSchema())
                        .setDraftRevision(0), OWNER_ID));
        // 断言：只有 1 次成功，其余冲突
        assertEquals(3, errors.size());
        errors.forEach(error -> assertEquals(SURVEY_DRAFT_CONFLICT.getCode(),
                assertInstanceOf(ServiceException.class, error).getCode()));
        assertEquals(1, surveyMapper.selectById(id).getDraftRevision());
    }

    @Test
    public void testSaveDraft_nullElement() {
        // mock 数据
        Long id = createSurvey(buildSurvey());
        // 准备参数：逻辑条件、计分题目中存在空元素
        SurveySchema conditionSchema = buildSchema();
        conditionSchema.getLogicRules().get(0).setConditions(Collections.singletonList(null));
        SurveySchema itemSchema = buildSchema().setEvaluation(
                new SurveyEvaluationConfig().setItems(Collections.singletonList(null)));

        // 调用，并断言异常
        assertServiceException(() -> surveyService.saveDraft(new SurveyDraftSaveReqVO().setId(id).setTitle("标题")
                .setContent(conditionSchema).setDraftRevision(0), OWNER_ID), SURVEY_CONTENT_INVALID, "存在空的逻辑条件");
        assertServiceException(() -> surveyService.saveDraft(new SurveyDraftSaveReqVO().setId(id).setTitle("标题")
                .setContent(itemSchema).setDraftRevision(0), OWNER_ID), SURVEY_CONTENT_INVALID, "存在空的计分题目");
        // 断言：草稿没有变化
        assertEquals("满意度调查", surveyMapper.selectById(id).getTitle());
    }

    @Test
    public void testSaveDraft_viewDataOnly() {
        // mock 数据
        Long id = createSurvey(buildSurvey());
        permissionMapper.insert(new SurveyPermissionDO().setSurveyId(id).setUserId(OTHER_USER_ID)
                .setLevel(SurveyPermissionLevelEnum.READ.getLevel()));

        // 调用，并断言异常
        assertServiceException(() -> surveyService.saveDraft(new SurveyDraftSaveReqVO().setId(id)
                .setTitle("标题").setContent(buildSchema()).setDraftRevision(0), OTHER_USER_ID), SURVEY_NO_PERMISSION);
    }

    @Test
    public void testPublish_versionImmutable() {
        // mock 数据
        Long id = createSurvey(buildSurvey());

        // 调用：首次发布
        Integer first = surveyService.publish(id, null, OWNER_ID);
        // 断言
        assertEquals(1, first);
        SurveyDO survey = surveyMapper.selectById(id);
        assertEquals(first, survey.getVersion());
        assertEquals(SurveyStatusEnum.COLLECTING.getStatus(), survey.getStatus());
        SurveyVersionDO firstVersion = getVersion(id, first);
        assertEquals(survey.getContent(), firstVersion.getContent());

        // 调用：修改草稿后再次发布
        SurveySchema schema = buildSchema();
        schema.getQuestions().get(1).setTitle("修改后的标题");
        surveyService.saveDraft(new SurveyDraftSaveReqVO().setId(id).setTitle("第二版").setContent(schema)
                .setDraftRevision(0), OWNER_ID);
        Integer second = surveyService.publish(id, null, OWNER_ID);
        // 断言：版本号递增，旧版本保持不变
        assertEquals(2, second);
        assertEquals(second, surveyMapper.selectById(id).getVersion());
        SurveyVersionDO oldVersion = getVersion(id, first);
        assertEquals("满意度调查", oldVersion.getTitle());
        assertEquals(firstVersion.getContent(), oldVersion.getContent());
    }

    @Test
    public void testPublish_dictOption() {
        // mock 数据
        Long id = createSurvey(buildSurvey());
        SurveySchema schema = buildSchema();
        schema.getQuestions().add(new SurveyQuestion().setKey("q_dict").setType("radio").setTitle("字典")
                .setOptionSource("dict").setOptionDictType("survey_level")
                .setOptions(Collections.singletonList(new SurveyOption().setKey("0").setLabel("否"))));

        // 调用：保存草稿
        surveyService.saveDraft(new SurveyDraftSaveReqVO().setId(id).setTitle("字典").setContent(schema)
                .setDraftRevision(0), OWNER_ID);
        // 断言：不保存字典的选项
        SurveyQuestion question = CollUtil.getLast(surveyMapper.selectById(id).getContent().getQuestions());
        assertEquals("survey_level", question.getOptionDictType());
        assertNull(question.getOptions());

        // 调用，并断言异常：字典不存在
        assertServiceException(() -> surveyService.publish(id, null, OWNER_ID), SURVEY_PUBLISH_CHECK_FAIL,
                "第 " + schema.getQuestions().size() + " 题绑定的系统字典不存在或无可用项");

        // mock 方法
        when(dictDataApi.getDictDataList(eq("survey_level"))).thenReturn(Arrays.asList(
                buildDictData("0", "否", true), buildDictData("9", "停用", false)));

        // 调用，并断言：发布的版本同样不固化选项
        Integer version = surveyService.publish(id, null, OWNER_ID);
        assertNull(CollUtil.getLast(getVersion(id, version).getContent().getQuestions()).getOptions());

        // 调用，并断言：合并题目时实时读取字典，停用项标记为已删除
        SurveyMergedQuestionRespBO merged = versionService.getMergedQuestionMap(id).get("q_dict");
        assertEquals(Arrays.asList("0", "9"), convertList(merged.getQuestion().getOptions(), SurveyOption::getKey));
        assertEquals(Collections.singleton("9"), merged.getRemovedOptionKeys());
        assertTrue(merged.getDynamicOption());
    }

    @Test
    public void testPublish_optionSourceOutsideTransaction() {
        // mock 数据：题目绑定动态选项
        SurveySchema schema = buildSchema();
        schema.getQuestions().add(new SurveyQuestion().setKey("q_dict").setType("radio").setTitle("字典")
                .setOptionSource("dict").setOptionDictType("survey_level"));
        Long id = createSurvey(buildSurvey().setContent(schema));
        // mock 方法：记录获取动态选项时是否处于事务中
        List<Boolean> transactionActives = new ArrayList<>();
        when(dictDataApi.getDictDataList(eq("survey_level"))).thenAnswer(invocation -> {
            transactionActives.add(TransactionSynchronizationManager.isActualTransactionActive());
            return Collections.singletonList(buildDictData("0", "否", true));
        });

        // 调用
        assertEquals(1, surveyService.publish(id, null, OWNER_ID));
        // 断言：全部在事务外获取
        assertFalse(transactionActives.isEmpty());
        assertFalse(transactionActives.contains(true));
    }

    @Test
    public void testPublish_settingChangedDuringCheck() {
        // mock 数据：读取问卷后，他人改为密码访问，但没有设置密码；投放设置不影响草稿修订号
        Long id = createSurvey(buildSurvey());
        SurveyDO oldSurvey = surveyMapper.selectById(id);
        surveyMapper.updateById(new SurveyDO().setId(id).setAccessMode(SurveyAccessModeEnum.PASSWORD.getMode()));
        // mock 方法：返回修改前读取的问卷
        doReturn(oldSurvey).when(permissionService).validateSurveyWritable(id, OWNER_ID);

        // 调用，并断言异常：事务内使用最新的投放设置复核
        assertServiceException(() -> surveyService.publish(id, null, OWNER_ID),
                SURVEY_PUBLISH_CHECK_FAIL, "已选择密码访问，请设置访问密码");
        // 断言：没有产生版本
        assertEquals(0, versionMapper.selectCount(SurveyVersionDO::getSurveyId, id));
    }

    @Test
    public void testPublish_shuffle() {
        // mock 数据
        Long id = createSurvey(buildSurvey());
        // 准备参数：开启题目与选项的随机排序
        SurveySchema schema = buildSchema();
        schema.getStyle().setShuffleQuestions(true);
        schema.getQuestions().get(0).setProps(Collections.singletonMap("shuffleOptions", true));

        // 调用：保存草稿
        surveyService.saveDraft(new SurveyDraftSaveReqVO().setId(id).setTitle("随机排序").setContent(schema)
                .setDraftRevision(0), OWNER_ID);
        // 断言：设置保留，题目与选项仍按原顺序存储
        assertEquals(schema, surveyMapper.selectById(id).getContent());

        // 调用：发布，再关闭草稿的随机排序
        Integer version = surveyService.publish(id, null, OWNER_ID);
        surveyService.saveDraft(new SurveyDraftSaveReqVO().setId(id).setTitle("随机排序").setContent(buildSchema())
                .setDraftRevision(1), OWNER_ID);
        // 断言：版本快照不受草稿影响
        SurveySchema content = getVersion(id, version).getContent();
        assertEquals(schema, content);
        assertTrue(content.getStyle().getShuffleQuestions());
        assertEquals(true, content.getQuestions().get(0).getProps().get("shuffleOptions"));
        assertFalse(surveyMapper.selectById(id).getContent().getStyle().getShuffleQuestions());
    }

    @Test
    public void testPublish_concurrently() throws Exception {
        // mock 数据：尚未发布的草稿
        Long id = createSurvey(buildSurvey());

        // 调用：同时发布 4 次
        List<Throwable> errors = SurveySubmitTestData.runConcurrently(4, index -> surveyService.publish(id, null, OWNER_ID));
        // 断言：只有 1 次成功，其余被拦截
        assertEquals(3, errors.size());
        errors.forEach(error -> assertTrue(SetUtils.asSet(SURVEY_STATUS_ERROR.getCode(), SURVEY_NO_UNPUBLISHED_CHANGE.getCode())
                .contains(assertInstanceOf(ServiceException.class, error).getCode()), error::toString));
        // 断言：没有产生重复的版本
        assertEquals(1, versionMapper.selectCount(SurveyVersionDO::getSurveyId, id));
        SurveyDO survey = surveyMapper.selectById(id);
        assertEquals(1, survey.getVersion());
        assertEquals(SurveyStatusEnum.COLLECTING.getStatus(), survey.getStatus());
    }

    @Test
    public void testPublish_draftChanged() {
        // mock 数据：读取问卷后，已被其它请求首次发布
        Long id = createSurvey(buildSurvey());
        SurveyDO oldSurvey = surveyMapper.selectById(id);
        surveyService.publish(id, null, OWNER_ID);
        // mock 方法：返回发布前读取的问卷
        doReturn(oldSurvey).when(permissionService).validateSurveyWritable(id, OWNER_ID);

        // 调用，并断言异常
        assertServiceException(() -> surveyService.publish(id, null, OWNER_ID), SURVEY_STATUS_ERROR);
        // 断言：写入的版本已回滚
        assertEquals(1, versionMapper.selectCount(SurveyVersionDO::getSurveyId, id));
        assertEquals(1, surveyMapper.selectById(id).getVersion());
    }

    @Test
    public void testPublish_draftRevision() {
        // mock 数据：修订号 0 的草稿已被他人修改
        Long id = createSurvey(buildSurvey());
        surveyService.saveDraft(new SurveyDraftSaveReqVO().setId(id).setTitle("他人的标题")
                .setContent(buildSchema()).setDraftRevision(0), OWNER_ID);

        // 调用，并断言异常：修订号已过期
        assertServiceException(() -> surveyService.publish(id, 0, OWNER_ID), SURVEY_DRAFT_CONFLICT);
        // 断言：没有产生版本
        assertEquals(0, versionMapper.selectCount(SurveyVersionDO::getSurveyId, id));
        assertEquals(SurveyStatusEnum.DRAFT.getStatus(), surveyMapper.selectById(id).getStatus());

        // 调用，并断言：修订号一致时发布，且不改变修订号
        assertEquals(1, surveyService.publish(id, 1, OWNER_ID));
        assertEquals(1, surveyMapper.selectById(id).getDraftRevision());
    }

    @Test
    public void testPublish_draftChangedDuringCheck() {
        // mock 数据：读取问卷后，草稿被他人修改
        Long id = createSurvey(buildSurvey());
        SurveyDO oldSurvey = surveyMapper.selectById(id);
        surveyService.saveDraft(new SurveyDraftSaveReqVO().setId(id).setTitle("他人的标题")
                .setContent(buildSchema()).setDraftRevision(0), OWNER_ID);
        // mock 方法：返回修改前读取的问卷
        doReturn(oldSurvey).when(permissionService).validateSurveyWritable(id, OWNER_ID);

        // 调用，并断言异常：传入的修订号与读取时一致，写入前仍被拦截；没有传入时同样拦截
        assertServiceException(() -> surveyService.publish(id, 0, OWNER_ID), SURVEY_DRAFT_CONFLICT);
        assertServiceException(() -> surveyService.publish(id, null, OWNER_ID), SURVEY_DRAFT_CONFLICT);
        // 断言：没有产生版本
        assertEquals(0, versionMapper.selectCount(SurveyVersionDO::getSurveyId, id));
        assertNull(surveyMapper.selectById(id).getVersion());
    }

    @Test
    public void testPublish_versionOrStatusChanged() {
        // mock 数据：已发布，并修改了草稿
        Long id = createSurvey(buildSurvey());
        surveyService.publish(id, null, OWNER_ID);
        surveyMapper.updateById(new SurveyDO().setId(id).setTitle("第二版"));
        SurveyDO oldSurvey = surveyMapper.selectById(id);
        // mock 方法：返回修改前读取的问卷
        doReturn(oldSurvey).when(permissionService).validateSurveyWritable(id, OWNER_ID);

        // 调用，并断言异常：读取之后被暂停
        surveyMapper.updateById(new SurveyDO().setId(id).setStatus(SurveyStatusEnum.PAUSED.getStatus()));
        assertServiceException(() -> surveyService.publish(id, null, OWNER_ID), SURVEY_STATUS_ERROR);
        // 断言：写入的版本已回滚，保持暂停
        assertEquals(1, versionMapper.selectCount(SurveyVersionDO::getSurveyId, id));
        assertEquals(1, surveyMapper.selectById(id).getVersion());
        assertEquals(SurveyStatusEnum.PAUSED.getStatus(), surveyMapper.selectById(id).getStatus());

        // 调用，并断言异常：读取之后线上版本已变化
        surveyMapper.updateById(new SurveyDO().setId(id).setStatus(SurveyStatusEnum.COLLECTING.getStatus()).setVersion(9));
        assertServiceException(() -> surveyService.publish(id, null, OWNER_ID), SURVEY_STATUS_ERROR);
        // 断言：写入的版本已回滚
        assertEquals(1, versionMapper.selectCount(SurveyVersionDO::getSurveyId, id));
        assertEquals(9, surveyMapper.selectById(id).getVersion());
    }

    @Test
    public void testPublish_duplicateVersion() {
        // mock 数据：历史并发产生的重复版本，以最新一条为准
        Long id = createSurvey(buildSurvey());
        createVersion(id);
        SurveyVersionDO lastVersion = createVersion(id);
        versionMapper.updateById(new SurveyVersionDO().setId(lastVersion.getId()).setTitle("最新版本"));
        surveyMapper.updateById(new SurveyDO().setId(id).setVersion(1).setTitle("最新版本"));

        // 调用，并断言异常：与最新一条一致，没有未发布的修改
        assertServiceException(() -> surveyService.publish(id, null, OWNER_ID), SURVEY_NO_UNPUBLISHED_CHANGE);
    }

    @Test
    public void testGetSurveyByCode() {
        // mock 数据：短码重复的问卷，以及其它短码的问卷
        createSurvey(buildSurvey().setCode("Ab12Cd34"));
        Long lastId = createSurvey(buildSurvey().setCode("Ab12Cd34"));
        createSurvey(buildSurvey());

        // 调用，并断言：取最新一条
        assertEquals(lastId, surveyService.getSurveyByCode("Ab12Cd34").getId());
        assertNull(surveyService.getSurveyByCode("notExists"));
    }

    @Test
    public void testValidateInternalSurvey() {
        // mock 数据：已发布的内部问卷
        SurveyDO survey = buildSurvey().setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode())
                .setStatus(SurveyStatusEnum.COLLECTING.getStatus()).setVersion(1);
        surveyMapper.insert(survey);
        Long id = survey.getId();

        // 调用，并断言：收集中、已暂停都可通过
        assertEquals(id, surveyService.validateInternalSurvey(id).getId());
        surveyMapper.updateById(new SurveyDO().setId(id).setStatus(SurveyStatusEnum.PAUSED.getStatus()));
        assertEquals(id, surveyService.validateInternalSurvey(id).getId());

        // 调用，并断言异常：不存在、草稿、在回收站中、非内部填写
        assertServiceException(() -> surveyService.validateInternalSurvey(-1L), SHARE_CODE_INVALID);
        surveyMapper.updateById(new SurveyDO().setId(id).setStatus(SurveyStatusEnum.DRAFT.getStatus()));
        assertServiceException(() -> surveyService.validateInternalSurvey(id), SHARE_CODE_INVALID);
        surveyMapper.updateById(new SurveyDO().setId(id).setStatus(SurveyStatusEnum.RECYCLED.getStatus()));
        assertServiceException(() -> surveyService.validateInternalSurvey(id), SHARE_CODE_INVALID);
        surveyMapper.updateById(new SurveyDO().setId(id).setStatus(SurveyStatusEnum.COLLECTING.getStatus())
                .setAccessMode(SurveyAccessModeEnum.PUBLIC.getMode()));
        assertServiceException(() -> surveyService.validateInternalSurvey(id), SHARE_CODE_INVALID);
    }

    @Test
    public void testPublish_noUnpublishedChange() {
        // mock 数据：已发布，之后只修改了立即生效的投放设置
        Long id = createSurvey(buildSurvey());
        surveyService.publish(id, null, OWNER_ID);
        surveyMapper.updateById(new SurveyDO().setId(id)
                .setCollect(new SurveyDO.Collect().setOwnerMailEnabled(true)));

        // 调用，并断言异常
        assertServiceException(() -> surveyService.publish(id, null, OWNER_ID), SURVEY_NO_UNPUBLISHED_CHANGE);
        // 断言：没有产生新版本
        assertEquals(1, versionMapper.selectCount());
        assertTrue(surveyService.getUnpublishedChangeSurveyIds(Collections.singleton(id)).isEmpty());

        // mock 数据：只修改标题的大小写
        surveyMapper.updateById(new SurveyDO().setId(id).setTitle("Survey"));
        surveyService.publish(id, null, OWNER_ID);
        surveyMapper.updateById(new SurveyDO().setId(id).setTitle("SURVEY"));

        // 调用，并断言：算作未发布的修改
        assertEquals(Collections.singleton(id), surveyService.getUnpublishedChangeSurveyIds(Collections.singleton(id)));
        assertEquals(3, surveyService.publish(id, null, OWNER_ID));
    }

    @Test
    public void testGetUnpublishedChangeSurveyIds() {
        // mock 数据：尚未发布、已发布、发布后修改了匿名设置
        Long draftId = createSurvey(buildSurvey());
        Long publishedId = createSurvey(buildSurvey());
        surveyService.publish(publishedId, null, OWNER_ID);
        Long changedId = createSurvey(buildSurvey());
        surveyService.publish(changedId, null, OWNER_ID);
        surveyMapper.updateById(new SurveyDO().setId(changedId).setAnonymous(true));

        // 调用，并断言
        assertEquals(SetUtils.asSet(draftId, changedId), surveyService.getUnpublishedChangeSurveyIds(
                Arrays.asList(draftId, publishedId, changedId)));
        assertTrue(surveyService.getUnpublishedChangeSurveyIds(Collections.emptySet()).isEmpty());
    }

    @Test
    public void testPublish_pausedKeepsPaused() {
        // mock 数据
        Long id = createSurvey(buildSurvey().setStatus(SurveyStatusEnum.PAUSED.getStatus()));

        // 调用，并断言
        surveyService.publish(id, null, OWNER_ID);
        assertEquals(SurveyStatusEnum.PAUSED.getStatus(), surveyMapper.selectById(id).getStatus());
    }

    @Test
    public void testPublish_passwordRequired() {
        // mock 数据
        Long id = createSurvey(buildSurvey().setAccessMode(SurveyAccessModeEnum.PASSWORD.getMode()));

        // 调用，并断言异常
        assertServiceException(() -> surveyService.publish(id, null, OWNER_ID),
                SURVEY_PUBLISH_CHECK_FAIL, "已选择密码访问，请设置访问密码");
    }

    @Test
    public void testCheckPublish_anonymousConflict() {
        // mock 数据
        Long id = createSurvey(buildSurvey().setAnonymous(true).setCollect(
                new SurveyDO.Collect().setResultType(SurveyResultTypeEnum.VOTE.getType())));

        // 调用
        List<SurveyPublishCheckRespVO> errors = surveyService.checkPublish(id, OWNER_ID);
        // 断言
        assertEquals(1, errors.size());
        assertEquals("E05", errors.get(0).getCode());

        // 调用，并断言异常：发布时重新检查
        assertServiceException(() -> surveyService.publish(id, null, OWNER_ID),
                SURVEY_PUBLISH_CHECK_FAIL, errors.get(0).getMessage());
        // 断言：没有产生版本
        assertEquals(0, versionMapper.selectCount());
        assertNull(surveyMapper.selectById(id).getVersion());
    }

    @Test
    public void testCheckPublish_shape() {
        // mock 数据：发布后，同一题目由单选改为数字
        Long id = createSurvey(buildSurvey());
        surveyService.publish(id, null, OWNER_ID);
        SurveySchema schema = buildSchema().setLogicRules(Collections.emptyList());
        schema.getQuestions().set(0, new SurveyQuestion().setKey("q_1").setType("input_number").setTitle("人数"));
        surveyService.saveDraft(new SurveyDraftSaveReqVO().setId(id).setTitle("标题").setContent(schema)
                .setDraftRevision(0), OWNER_ID);

        // 调用
        List<SurveyPublishCheckRespVO> errors = surveyService.checkPublish(id, OWNER_ID);
        // 断言
        assertEquals(1, errors.size());
        assertEquals("E09", errors.get(0).getCode());
        assertEquals("q_1", errors.get(0).getQuestionKey());
    }

    @Test
    public void testRestoreDraft() {
        // mock 数据
        Long id = createSurvey(buildSurvey());
        Integer version = surveyService.publish(id, null, OWNER_ID);
        SurveySchema schema = buildSchema();
        schema.getQuestions().get(0).setTitle("修改后");
        surveyService.saveDraft(new SurveyDraftSaveReqVO().setId(id).setTitle("修改后").setContent(schema)
                .setDraftRevision(0), OWNER_ID);

        // 调用，并断言异常：版本不存在
        assertServiceException(() -> surveyService.restoreDraft(id, version + 1, null, OWNER_ID), VERSION_NOT_EXISTS);

        // 调用：恢复
        Integer draftRevision = surveyService.restoreDraft(id, version, null, OWNER_ID);
        // 断言
        assertEquals(2, draftRevision);
        SurveyDO survey = surveyMapper.selectById(id);
        assertEquals(draftRevision, survey.getDraftRevision());
        assertEquals("满意度调查", survey.getTitle());
        assertEquals("是否参加", survey.getContent().getQuestions().get(0).getTitle());
    }

    @Test
    public void testRestoreDraft_conflict() {
        // mock 数据：发布后，修订号 0 的草稿已被他人修改
        Long id = createSurvey(buildSurvey());
        Integer version = surveyService.publish(id, null, OWNER_ID);
        SurveySchema schema = buildSchema();
        schema.getQuestions().get(0).setTitle("他人的修改");
        surveyService.saveDraft(new SurveyDraftSaveReqVO().setId(id).setTitle("他人的标题")
                .setContent(schema).setDraftRevision(0), OWNER_ID);

        // 调用，并断言异常
        assertServiceException(() -> surveyService.restoreDraft(id, version, 0, OWNER_ID), SURVEY_DRAFT_CONFLICT);
        // 断言：没有覆盖他人的修改
        SurveyDO survey = surveyMapper.selectById(id);
        assertEquals(1, survey.getDraftRevision());
        assertEquals("他人的标题", survey.getTitle());
        assertEquals(schema, survey.getContent());

        // 调用，并断言：修订号一致时恢复
        assertEquals(2, surveyService.restoreDraft(id, version, 1, OWNER_ID));
        assertEquals("满意度调查", surveyMapper.selectById(id).getTitle());
    }

    @Test
    public void testCheckSurvey_success() {
        assertTrue(surveyService.checkSurvey(buildCheckSurvey()).isEmpty());
    }

    @Test
    public void testCheckSurvey_schema() {
        // 准备参数：单选题没有选项
        SurveyDO survey = buildCheckSurvey();
        survey.getContent().getQuestions().get(0).setOptions(Collections.emptyList());

        // 调用
        List<SurveyPublishCheckRespVO> items = surveyService.checkSurvey(survey);
        // 断言：返回问卷内容的检查结果，并定位到题目
        assertTrue(convertList(items, SurveyPublishCheckRespVO::getQuestionKey).contains("q_1"));
    }

    @Test
    public void testCheckSurvey_password() {
        // 准备参数
        SurveyDO survey = buildCheckSurvey().setAccessMode(SurveyAccessModeEnum.PASSWORD.getMode());

        // 调用，并断言：未设置密码
        assertItem(survey, "E10", "setting", "已选择密码访问，请设置访问密码");

        // 调用，并断言：已设置密码
        survey.getCollect().setPassword("abc123");
        assertTrue(surveyService.checkSurvey(survey).isEmpty());
    }

    @Test
    public void testCheckSurvey_whitelist() {
        // 准备参数
        SurveyDO survey = buildCheckSurvey().setAccessMode(SurveyAccessModeEnum.WHITELIST.getMode());
        // mock 数据：其它来源、内部员工与其它问卷不计入
        createExternalRespondent(SURVEY_ID, SurveyRespondentSourceEnum.AUTO, "E01");
        createInternalRespondent(SURVEY_ID, SurveyRespondentSourceEnum.ASSIGNED, 1L);
        createExternalRespondent(OTHER_SURVEY_ID, SurveyRespondentSourceEnum.ASSIGNED, "E02");

        // 调用，并断言：没有指定对象
        assertItem(survey, "E10", "respondent", "已选择外部白名单，请先添加名单");

        // mock 数据：添加指定对象
        createExternalRespondent(SURVEY_ID, SurveyRespondentSourceEnum.ASSIGNED, "E03");

        // 调用，并断言
        assertTrue(surveyService.checkSurvey(survey).isEmpty());
    }

    @Test
    public void testCheckSurvey_private() {
        // 准备参数
        SurveyDO survey = buildCheckSurvey().setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode());
        // mock 数据：其它来源与其它问卷不计入
        createInternalRespondent(SURVEY_ID, SurveyRespondentSourceEnum.AUTO, 1L);
        createInternalRespondent(OTHER_SURVEY_ID, SurveyRespondentSourceEnum.ASSIGNED, 2L);

        // 调用，并断言：未设置填写范围
        assertItem(survey, "E10", "setting", "已选择内部员工填写，请设置填写范围");

        // 调用，并断言：全员填写不需要名单
        survey.setRespondentScope(SurveyRespondentScopeEnum.ALL.getScope());
        assertTrue(surveyService.checkSurvey(survey).isEmpty());

        // 调用，并断言：没有指定员工
        survey.setRespondentScope(SurveyRespondentScopeEnum.SPECIFIED.getScope());
        assertItem(survey, "E10", "respondent", "已选择指定员工填写，请先添加员工");

        // mock 数据：添加指定员工
        createInternalRespondent(SURVEY_ID, SurveyRespondentSourceEnum.ASSIGNED, 3L);

        // 调用，并断言
        assertTrue(surveyService.checkSurvey(survey).isEmpty());
    }

    @Test
    public void testCheckSurvey_anonymous() {
        // 准备参数：公开查询与公开投票都会让他人看到答案
        SurveyDO survey = buildCheckSurvey().setAnonymous(true)
                .setShareQueries(Collections.singletonList(buildShareQuery("q_1")));
        survey.getCollect().setResultType(SurveyResultTypeEnum.VOTE.getType());

        // 调用，并断言：公开查询定位到公开查询设置，公开投票定位到收集设置
        assertEquals(Arrays.asList("E05:query", "E05:setting"),
                convertList(surveyService.checkSurvey(survey), item -> item.getCode() + ":" + item.getTarget()));

        // 调用，并断言：实名问卷可以使用，未设置匿名时视为实名
        assertTrue(surveyService.checkSurvey(survey.setAnonymous(false)).isEmpty());
        assertTrue(surveyService.checkSurvey(survey.setAnonymous(null)).isEmpty());
    }

    @Test
    public void testCheckSurvey_organizationSelect() {
        // 准备参数
        SurveyDO survey = buildCheckSurvey().setContent(buildSchema().setLogicRules(Collections.emptyList())
                .setQuestions(Collections.singletonList(new SurveyQuestion().setKey("q_user").setTitle("负责人")
                        .setType(SurveyQuestionTypeEnum.USER_SELECT.getType()))));

        // 调用，并断言：公开填写不支持成员、部门选择题
        assertItem(survey, "E10", "question", "第 1 题为成员选择题，仅支持内部员工填写，请将访问模式改为内部员工填写或删除该题");
        survey.getContent().getQuestions().get(0).setType(SurveyQuestionTypeEnum.DEPT_SELECT.getType());
        assertItem(survey, "E10", "question", "第 1 题为部门选择题，仅支持内部员工填写，请将访问模式改为内部员工填写或删除该题");

        // 调用，并断言：内部员工填写时可以使用
        survey.setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode())
                .setRespondentScope(SurveyRespondentScopeEnum.ALL.getScope());
        assertTrue(surveyService.checkSurvey(survey).isEmpty());
    }

    @Test
    public void testCheckSurvey_anonymousVoteStat() {
        // 准备参数：匿名问卷开启作答页实时票数
        SurveyDO survey = buildCheckSurvey().setAnonymous(true);
        for (String prop : Arrays.asList("showVoteCount", "showVotePercent")) {
            survey.getContent().getQuestions().get(0).setProps(Collections.singletonMap(prop, true));

            // 调用，并断言
            assertItem(survey.setAnonymous(true), "E05", "question", "第 1 题开启了作答页实时票数，匿名问卷不支持，请先关闭");
            assertTrue(surveyService.checkSurvey(survey.setAnonymous(false)).isEmpty());
        }
    }

    @Test
    public void testCheckSurvey_shareQuery() {
        // 准备参数：条件题的题型不支持
        SurveyDO survey = buildCheckSurvey();
        survey.getContent().getQuestions().get(0).setType(SurveyQuestionTypeEnum.CHECKBOX.getType());
        survey.setShareQueries(Collections.singletonList(buildShareQuery("q_1")));

        // 调用，并断言
        assertItem(survey, "E10", "query", "公开查询「结果查询」的条件题须为单行文本、数字、日期、单选或随机编号题，请重新选择或停用");

        // 调用，并断言：停用后不再检查
        survey.getShareQueries().get(0).setEnabled(false);
        assertTrue(surveyService.checkSurvey(survey).isEmpty());
    }

    @Test
    public void testCheckSurvey_shareQueryQuestionRemoved() {
        // 准备参数：草稿已删除条件题
        SurveyDO survey = buildCheckSurvey().setShareQueries(Collections.singletonList(buildShareQuery("q_removed")));

        // 调用，并断言
        assertItem(survey, "E10", "query", "公开查询「结果查询」的条件题已被删除，请重新选择或停用");

        // 调用，并断言：停用后不再检查
        survey.getShareQueries().get(0).setEnabled(false);
        assertTrue(surveyService.checkSurvey(survey).isEmpty());
    }

    @Test
    public void testCheckSurvey_booking() {
        // 准备参数
        SurveyDO survey = buildCheckSurvey().setContent(buildSchema().setLogicRules(Collections.emptyList())
                .setQuestions(Collections.singletonList(new SurveyQuestion().setKey("q_booking").setTitle("预约时间")
                        .setType(SurveyQuestionTypeEnum.BOOKING.getType()))));

        // 调用，并断言：未设置时段
        assertItem(survey, "E06", "booking", "第 1 题尚未设置预约时段");

        // mock 数据：同一题只有选项名额
        optionQuotaMapper.insert(new SurveyOptionQuotaDO().setSurveyId(SURVEY_ID).setQuestionKey("q_booking")
                .setType(SurveyOptionQuotaTypeEnum.OPTION.getType()).setItemKey("a").setLimitCount(10).setUsedCount(0)
                .setFullStrategy(SurveyQuotaFullStrategyEnum.DISABLE_OPTION.getStrategy()));

        // 调用，并断言：选项名额不算预约时段
        assertItem(survey, "E06", "booking", "第 1 题尚未设置预约时段");

        // mock 数据：添加时段
        SurveySlot slot = SurveySlotKeyUtils.booking("q_booking", "20991231", "0900-1000");
        optionQuotaMapper.insert(new SurveyOptionQuotaDO().setSurveyId(SURVEY_ID).setQuestionKey(slot.getQuestionKey())
                .setType(slot.getType()).setItemKey(slot.getItemKey()).setLimitCount(10).setUsedCount(0)
                .setFullStrategy(SurveyQuotaFullStrategyEnum.DISABLE_OPTION.getStrategy()));

        // 调用，并断言
        assertTrue(surveyService.checkSurvey(survey).isEmpty());
    }

    @Test
    public void testCheckSurvey_shape() {
        // 准备参数：v1 的 q_1 为单选，v2 已删除 q_1，草稿以相同标识加入文本题
        SurveySchema draft = buildSchema().setLogicRules(Collections.emptyList());
        draft.getQuestions().get(0).setType(SurveyQuestionTypeEnum.INPUT_TEXT.getType()).setOptions(null);
        SurveyDO survey = buildCheckSurvey().setVersion(2).setContent(draft);
        // mock 数据：历史版本
        SurveySchema second = buildSchema();
        second.setQuestions(second.getQuestions().subList(1, 2));
        createVersions(buildSchema(), second);

        // 调用，并断言：与任一历史版本冲突都阻断
        assertItem(survey, "E09", "question", "第 1 题已由单选改为单行文本，请删除后新建题目");
    }

    @Test
    public void testCheckSurvey_removedQuestion() {
        // 准备参数：相对线上版本删除了 q_2
        SurveySchema draft = buildSchema().setLogicRules(Collections.emptyList());
        draft.setQuestions(draft.getQuestions().subList(0, 1));
        // mock 数据：历史版本
        createVersions(buildSchema());

        // 调用，并断言：不影响发布
        assertTrue(surveyService.checkSurvey(buildCheckSurvey().setVersion(1).setContent(draft)).isEmpty());
    }

    @Test
    public void testCheckSurvey_sensitiveWord() {
        // mock 数据
        createSensitiveWord("刷单", CommonStatusEnum.ENABLE);
        createSensitiveWord("博彩", CommonStatusEnum.ENABLE);
        createSensitiveWord("兼职日结", CommonStatusEnum.ENABLE);
        // 准备参数：选项文案包含敏感词
        SurveyDO optionSurvey = buildCheckSurvey();
        optionSurvey.getContent().getQuestions().get(0).getOptions().get(1).setLabel("<b>刷</b>单");

        // 调用，并断言：标题、说明、感谢语与题目选项
        assertItem(buildCheckSurvey().setTitle("博彩调查"), "E11", "survey", "问卷标题包含敏感词：博彩");
        assertItem(buildCheckSurvey().setDescription("<p>招募兼职日结</p>"), "E11", "survey", "问卷说明包含敏感词：兼职日结");
        assertItem(buildCheckSurvey().setCollect(new SurveyDO.Collect().setResultMessage("<p>欢迎兼职日结</p>")),
                "E11", "setting", "收集设置中的感谢语包含敏感词：兼职日结");
        assertItem(optionSurvey, "E11", "question", "第 1 题包含敏感词：刷单");

        // 调用，并断言：没有敏感词
        assertTrue(surveyService.checkSurvey(buildCheckSurvey()).isEmpty());
    }

    @Test
    public void testPublish_sensitiveWord() {
        // mock 数据
        Long wordId = createSensitiveWord("刷单", CommonStatusEnum.ENABLE);
        Long id = createSurvey(buildSurvey());
        // 准备参数：草稿的第 2 题包含敏感词
        SurveySchema schema = buildSchema();
        schema.getQuestions().get(1).setTitle("是否参与过刷单");

        // 调用：保存草稿不受影响
        surveyService.saveDraft(new SurveyDraftSaveReqVO().setId(id).setTitle("满意度调查").setContent(schema)
                .setDraftRevision(0), OWNER_ID);
        // 断言
        assertEquals("是否参与过刷单", surveyMapper.selectById(id).getContent().getQuestions().get(1).getTitle());

        // 调用，并断言：检查返回可以定位的阻断项
        List<SurveyPublishCheckRespVO> items = surveyService.checkPublish(id, OWNER_ID);
        assertEquals(Collections.singletonList(new SurveyPublishCheckRespVO().setCode("E11").setTarget("question")
                .setQuestionKey("q_2").setMessage("第 2 题包含敏感词：刷单")), items);

        // 调用，并断言异常
        assertServiceException(() -> surveyService.publish(id, null, OWNER_ID), SURVEY_PUBLISH_CHECK_FAIL, "第 2 题包含敏感词：刷单");
        // 断言：没有产生版本
        assertEquals(0, versionMapper.selectCount());

        // 调用：停用敏感词后重新发布
        sensitiveWordService.updateSensitiveWord(buildSensitiveWordReqVO("刷单", CommonStatusEnum.DISABLE).setId(wordId));
        // 断言
        assertTrue(surveyService.checkPublish(id, OWNER_ID).isEmpty());
        assertEquals(1, surveyService.publish(id, null, OWNER_ID));
    }

    @Test
    public void testUpdateSetting_concurrently() throws Exception {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();
        // 准备参数：同时保存 3 个分区
        SurveySettingUpdateWebhooksReqVO webhooksReqVO = buildWebhooksReqVO(buildWebhookItem());
        SurveySettingUpdateChannelsReqVO channelsReqVO = buildChannelsReqVO("wechat", "微信");
        SurveySettingUpdateCollectReqVO collectReqVO = buildCollectReqVO().setMaxAnswerCount(10);

        // 调用
        List<Throwable> errors = SurveySubmitTestData.runConcurrently(3, index -> {
            if (index == 0) {
                surveyService.updateWebhooks(webhooksReqVO, OWNER_ID);
            } else if (index == 1) {
                surveyService.updateChannels(channelsReqVO, OWNER_ID);
            } else {
                surveyService.updateCollect(collectReqVO, OWNER_ID);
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
    public void testUpdateSetting_otherSectionChanged() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();
        // 准备参数：打开收集设置
        SurveySettingUpdateCollectReqVO collectReqVO = loadCollectReqVO();
        collectReqVO.getCollect().setClosedMessage("最新安排");

        // 调用：打开页面后，他人保存了其它分区
        surveyService.updateWebhooks(buildWebhooksReqVO(buildWebhookItem()), OWNER_ID);
        surveyService.updateShareQueries(buildShareQueriesReqVO(
                toShareQueryItem(buildShareQuery(null, "查询", "q_name", 1))), OWNER_ID);
        surveyService.updateChannels(buildChannelsReqVO("wechat", "微信"), OWNER_ID);
        surveyService.updateCollect(collectReqVO, OWNER_ID);
        // 断言：全部修改都保留
        SurveyDO dbSurvey = getSurvey();
        assertEquals("最新安排", dbSurvey.getCollect().getClosedMessage());
        assertEquals("推送", dbSurvey.getWebhooks().get(0).getName());
        assertEquals("查询", dbSurvey.getShareQueries().get(0).getName());
        assertEquals("wechat", dbSurvey.getChannels().get(0).getCode());
    }

    @Test
    public void testUpdateCollect_notExists() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();
        // mock 方法
        doThrow(exception(SURVEY_NOT_EXISTS)).when(permissionService).validateSurveyWritable(any(), any());

        // 调用，并断言异常
        assertServiceException(() -> surveyService.updateCollect(buildCollectReqVO(), OWNER_ID), SURVEY_NOT_EXISTS);
    }

    @Test
    public void testUploadWordTemplate_success() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();
        surveyService.updateCollect(buildCollectReqVO(new SurveyDO.Collect().setClosedMessage("已结束")), OWNER_ID);
        // mock 方法
        byte[] content = SurveyWordPrintUtils.buildSampleTemplate(buildSchema(), false);
        when(fileApi.createFile(eq(content), endsWith(".docx"), isNull(), any())).thenReturn("/file/print.docx");

        // 调用：扩展名忽略大小写，文件名去掉目录
        SurveyWordTemplateRespVO respVO = surveyService.uploadWordTemplate(settingSurvey.getId(),
                buildWordFile("C:\\模板\\报名表.DOCX", content), OWNER_ID);
        // 断言：只修改模板，其它收集设置不变
        assertEquals("/file/print.docx", respVO.getUrl());
        assertEquals("报名表.DOCX", respVO.getName());
        SurveyDO.Collect collect = getSurvey().getCollect();
        assertEquals("/file/print.docx", collect.getWordPrintTemplateUrl());
        assertEquals("报名表.DOCX", collect.getWordPrintTemplateName());
        assertEquals("已结束", collect.getClosedMessage());

        // 调用：保存其它收集设置，不传模板
        surveyService.updateCollect(buildCollectReqVO(), OWNER_ID);
        // 断言：模板保留，且能够回显
        SurveySettingRespVO settingRespVO = surveyService.getSurveySetting(settingSurvey.getId(), OWNER_ID);
        assertEquals("/file/print.docx", settingRespVO.getCollect().getWordPrintTemplateUrl());
        assertEquals("报名表.DOCX", settingRespVO.getCollect().getWordPrintTemplateName());

        // 调用：移除模板
        surveyService.updateCollect(buildCollectReqVO(new SurveyDO.Collect().setWordPrintTemplateUrl("")), OWNER_ID);
        // 断言
        assertNull(getSurvey().getCollect().getWordPrintTemplateUrl());
        assertNull(getSurvey().getCollect().getWordPrintTemplateName());
    }

    @Test
    public void testUploadWordTemplate_invalid() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();
        Long surveyId = settingSurvey.getId();
        byte[] content = SurveyWordPrintUtils.buildSampleTemplate(buildSchema(), false);

        // 调用，并断言异常：扩展名、文件名长度、空文件、超过 5 MB
        assertServiceException(() -> surveyService.uploadWordTemplate(surveyId, buildWordFile("a.doc", content), OWNER_ID),
                WORD_TEMPLATE_INVALID, "只支持 .docx 格式");
        assertServiceException(() -> surveyService.uploadWordTemplate(surveyId,
                        buildWordFile(StrUtil.repeat('a', 196) + ".docx", content), OWNER_ID),
                WORD_TEMPLATE_INVALID, "文件名不能超过 200 个字符");
        assertServiceException(() -> surveyService.uploadWordTemplate(surveyId, buildWordFile("a.docx", new byte[0]), OWNER_ID),
                WORD_TEMPLATE_INVALID, "文件内容为空");
        assertServiceException(() -> surveyService.uploadWordTemplate(surveyId,
                        buildWordFile("a.docx", Arrays.copyOf(content, 5 * 1024 * 1024 + 1)), OWNER_ID),
                WORD_TEMPLATE_INVALID, "文件不能超过 5 MB");

        // 调用，并断言异常：内容不是压缩包、压缩包损坏
        assertServiceException(() -> surveyService.uploadWordTemplate(surveyId, buildWordFile("a.docx", "text".getBytes()), OWNER_ID),
                SHARE_UPLOAD_INVALID, "文件内容与类型不匹配");
        assertServiceException(() -> surveyService.uploadWordTemplate(surveyId,
                        buildWordFile("a.docx", Arrays.copyOf(content, 100)), OWNER_ID),
                WORD_TEMPLATE_INVALID, "文件已损坏，或不是有效的 Word 文档");
        // 断言：没有上传文件
        verifyNoInteractions(fileApi);
        assertNull(getSurvey().getCollect().getWordPrintTemplateUrl());
    }

    @Test
    public void testUploadWordTemplate_noPermission() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();
        byte[] content = SurveyWordPrintUtils.buildSampleTemplate(buildSchema(), false);

        // 调用，并断言异常
        assertServiceException(() -> surveyService.uploadWordTemplate(settingSurvey.getId(),
                buildWordFile("a.docx", content), OTHER_USER_ID), SURVEY_NO_PERMISSION);
        assertServiceException(() -> surveyService.getWordPrintSample(settingSurvey.getId(), OTHER_USER_ID),
                SURVEY_NO_PERMISSION);
        verifyNoInteractions(fileApi);
    }

    @Test
    public void testGetWordPrintSample() throws IOException {
        // mock 数据：尚未发布
        SurveyDO survey = buildSurvey();
        surveyMapper.insert(survey);

        // 调用，并断言：使用草稿的题目
        String text = getWordPrintSampleText(survey.getId());
        assertTrue(text.contains("{{userName}}"));
        assertTrue(text.contains("1. 是否参加\t{{q_1}}"));
        assertTrue(text.contains("{{q_2}}"));

        // mock 数据：匿名
        surveyMapper.updateById(new SurveyDO().setId(survey.getId()).setAnonymous(true));

        // 调用，并断言：不含身份类占位符
        text = getWordPrintSampleText(survey.getId());
        assertFalse(text.contains("{{userName}}"));
        assertFalse(text.contains("{{answerId}}"));
        assertTrue(text.contains("{{q_1}}"));
    }

    private String getWordPrintSampleText(Long surveyId) throws IOException {
        byte[] content = surveyService.getWordPrintSample(surveyId, OWNER_ID);
        try (XWPFWordExtractor extractor = new XWPFWordExtractor(new XWPFDocument(new ByteArrayInputStream(content)))) {
            return extractor.getText();
        }
    }

    private static MockMultipartFile buildWordFile(String name, byte[] content) {
        return new MockMultipartFile("file", name, null, content);
    }

    @Test
    public void testSaveDraft_i18n() {
        // mock 数据
        SurveyDO survey = buildSurvey();
        surveyMapper.insert(survey);
        // 准备参数
        SurveyI18nConfig i18n = new SurveyI18nConfig().setDefaultLocale("zh-CN").setLocales(Arrays.asList("zh-CN", "en-US"))
                .setTranslations(Collections.singletonMap("en-US", new SurveyLocaleTranslation().setTitle("Survey")));

        // 调用
        surveyService.saveDraft(new SurveyDraftSaveReqVO().setId(survey.getId()).setTitle(survey.getTitle())
                .setDraftRevision(survey.getDraftRevision()).setContent(buildSchema().setI18n(i18n)), OWNER_ID);
        // 断言：草稿与复制的问卷都保留多语言
        assertEquals(i18n, surveyMapper.selectById(survey.getId()).getContent().getI18n());
        Long copyId = surveyService.copySurvey(survey.getId(), OWNER_ID);
        assertEquals(i18n, surveyMapper.selectById(copyId).getContent().getI18n());
    }

    @Test
    public void testUpdateCollect_auditCheckInSwitchScreen() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();

        // 调用：不传时默认关闭，并清空切屏上限
        surveyService.updateCollect(buildCollectReqVO(new SurveyDO.Collect().setMaxSwitchScreenCount(3)), OWNER_ID);
        // 断言
        SurveyDO.Collect collect = getSurvey().getCollect();
        assertFalse(collect.getAuditEnabled());
        assertFalse(collect.getCheckInEnabled());
        assertFalse(collect.getSwitchScreenMonitorEnabled());
        assertNull(collect.getMaxSwitchScreenCount());

        // 准备参数
        SurveySettingUpdateCollectReqVO reqVO = buildCollectReqVO(new SurveyDO.Collect().setAuditEnabled(true)
                .setCheckInEnabled(true).setSwitchScreenMonitorEnabled(true).setMaxSwitchScreenCount(3));

        // 调用
        surveyService.updateCollect(reqVO, OWNER_ID);
        // 断言
        collect = getSurvey().getCollect();
        assertTrue(collect.getAuditEnabled());
        assertTrue(collect.getCheckInEnabled());
        assertTrue(collect.getSwitchScreenMonitorEnabled());
        assertEquals(3, collect.getMaxSwitchScreenCount());

        // mock 数据：匿名问卷
        surveyMapper.updateById(new SurveyDO().setId(getSurvey().getId()).setAnonymous(true));

        // 调用，并断言异常
        assertServiceException(() -> surveyService.updateCollect(reqVO, OWNER_ID),
                SETTING_ANONYMOUS_NOT_ALLOWED, "签到核销");
    }

    @Test
    public void testUpdateCollect_password() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();
        // 准备参数：没有设置密码
        SurveySettingUpdateCollectReqVO reqVO = buildCollectReqVO().setAccessMode(SurveyAccessModeEnum.PASSWORD.getMode());

        // 调用，并断言异常
        assertServiceException(() -> surveyService.updateCollect(reqVO, OWNER_ID), SETTING_PASSWORD_REQUIRED);

        // 调用：设置密码
        reqVO.getCollect().setPassword("123456");
        surveyService.updateCollect(reqVO, OWNER_ID);
        // 断言
        assertEquals("123456", getSurvey().getCollect().getPassword());

        // 调用：不传密码时保持不变
        reqVO.getCollect().setPassword(null);
        surveyService.updateCollect(reqVO, OWNER_ID);
        // 断言
        assertEquals("123456", getSurvey().getCollect().getPassword());

        // 调用，并断言异常：清除密码
        reqVO.getCollect().setPassword("");
        assertServiceException(() -> surveyService.updateCollect(reqVO, OWNER_ID), SETTING_PASSWORD_REQUIRED);
    }

    @Test
    public void testUpdateCollect_clearUnusedFields() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();
        // 准备参数：内部员工
        SurveySettingUpdateCollectReqVO reqVO = buildCollectReqVO(new SurveyDO.Collect()
                .setIpLimitPeriod(SurveyIpLimitPeriodEnum.TOTAL.getPeriod()).setIpLimitCount(1)
                .setDeviceLimitPeriod(SurveyIpLimitPeriodEnum.WEEK.getPeriod()).setDeviceLimitCount(2)
                .setCaptchaEnabled(true).setCaptchaAfterCount(3))
                .setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode()).setPerRespondentLimit(1);

        // 调用，并断言异常：没有选择填写范围
        assertServiceException(() -> surveyService.updateCollect(reqVO, OWNER_ID),
                SETTING_INVALID, "请选择内部员工的填写范围");

        // 调用
        surveyService.updateCollect(reqVO.setRespondentScope(SurveyRespondentScopeEnum.ALL.getScope()), OWNER_ID);
        // 断言：不按 IP、设备限次，不需要滑块验证
        SurveyDO dbSurvey = getSurvey();
        assertEquals(SurveyRespondentScopeEnum.ALL.getScope(), dbSurvey.getRespondentScope());
        assertEquals(1, dbSurvey.getPerRespondentLimit());
        assertNull(dbSurvey.getCollect().getIpLimitPeriod());
        assertNull(dbSurvey.getCollect().getIpLimitCount());
        assertNull(dbSurvey.getCollect().getDeviceLimitPeriod());
        assertNull(dbSurvey.getCollect().getDeviceLimitCount());
        assertNull(dbSurvey.getCollect().getCaptchaAfterCount());

        // 调用：切换为公开访问，仍提交残留的填写范围
        surveyService.updateCollect(reqVO.setAccessMode(SurveyAccessModeEnum.PUBLIC.getMode()), OWNER_ID);
        // 断言：无法识别填写人，只按 IP、设备限次
        dbSurvey = getSurvey();
        assertNull(dbSurvey.getRespondentScope());
        assertNull(dbSurvey.getPerRespondentLimit());
        assertEquals(1, dbSurvey.getCollect().getIpLimitCount());
        assertEquals(SurveyIpLimitPeriodEnum.WEEK.getPeriod(), dbSurvey.getCollect().getDeviceLimitPeriod());
        assertEquals(2, dbSurvey.getCollect().getDeviceLimitCount());
        assertEquals(3, dbSurvey.getCollect().getCaptchaAfterCount());

        // 调用：关闭滑块验证
        reqVO.getCollect().setCaptchaEnabled(false);
        surveyService.updateCollect(reqVO, OWNER_ID);
        // 断言
        assertNull(getSurvey().getCollect().getCaptchaAfterCount());
    }

    @Test
    public void testUpdateCollect_wechat() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();
        // 准备参数：只开启微信授权，文案带有首尾空格
        SurveySettingUpdateCollectReqVO reqVO = buildCollectReqVO(new SurveyDO.Collect().setWechatAuthEnabled(true)
                .setWechatLimitPeriod(SurveyIpLimitPeriodEnum.MONTH.getPeriod()).setWechatLimitCount(2)
                .setWechatShareTitle(" 邀请填写 ").setWechatShareDesc(" ").setWechatShareImage(" /share.png "));

        // 调用
        surveyService.updateCollect(reqVO, OWNER_ID);
        // 断言：同时开启仅微信内填写
        SurveySettingRespVO.Collect collect = surveyService.getSurveySetting(settingSurvey.getId(), OWNER_ID).getCollect();
        assertTrue(collect.getWechatOnly());
        assertTrue(collect.getWechatAuthEnabled());
        assertEquals(SurveyIpLimitPeriodEnum.MONTH.getPeriod(), collect.getWechatLimitPeriod());
        assertEquals(2, collect.getWechatLimitCount());
        assertEquals("邀请填写", collect.getWechatShareTitle());
        assertNull(collect.getWechatShareDesc());
        assertEquals("/share.png", collect.getWechatShareImage());

        // 调用：关闭微信授权，保留仅微信内填写
        reqVO.getCollect().setWechatOnly(true).setWechatAuthEnabled(false);
        surveyService.updateCollect(reqVO, OWNER_ID);
        // 断言：清空限次
        SurveyDO.Collect dbCollect = getSurvey().getCollect();
        assertTrue(dbCollect.getWechatOnly());
        assertFalse(dbCollect.getWechatAuthEnabled());
        assertNull(dbCollect.getWechatLimitPeriod());
        assertNull(dbCollect.getWechatLimitCount());

        // 调用：切换为内部员工
        reqVO.getCollect().setWechatAuthEnabled(true);
        surveyService.updateCollect(reqVO.setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode())
                .setRespondentScope(SurveyRespondentScopeEnum.ALL.getScope()), OWNER_ID);
        // 断言：全部清空
        dbCollect = getSurvey().getCollect();
        assertFalse(dbCollect.getWechatOnly());
        assertFalse(dbCollect.getWechatAuthEnabled());
        assertNull(dbCollect.getWechatLimitPeriod());
        assertNull(dbCollect.getWechatLimitCount());
        assertNull(dbCollect.getWechatShareTitle());
        assertNull(dbCollect.getWechatShareImage());
    }

    @Test
    public void testUpdateCollect_wechatInvalid() {
        // 调用，并断言：合法的取值
        assertCollectViolation(new SurveyDO.Collect().setWechatLimitPeriod(1).setWechatLimitCount(1000), null);

        // 调用，并断言异常：限次只填一半、超出范围，文案过长
        String limitMessage = "微信号限次的周期与次数必须同时设置";
        assertCollectViolation(new SurveyDO.Collect().setWechatLimitCount(1), limitMessage);
        assertCollectViolation(new SurveyDO.Collect().setWechatLimitPeriod(1), limitMessage);
        assertCollectViolation(new SurveyDO.Collect().setWechatLimitPeriod(1).setWechatLimitCount(0), "微信号限次次数最小值为 1");
        assertCollectViolation(new SurveyDO.Collect().setWechatLimitPeriod(1).setWechatLimitCount(1001), "微信号限次次数最大值为 1000");
        assertCollectViolation(new SurveyDO.Collect().setWechatShareTitle(StrUtil.repeat('a', 101)), "微信分享标题长度不能超过 100 个字符");
        assertCollectViolation(new SurveyDO.Collect().setWechatShareDesc(StrUtil.repeat('a', 201)), "微信分享描述长度不能超过 200 个字符");

        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();

        // 调用，并断言异常：分享图标地址不安全
        for (String image : Arrays.asList("javascript:alert(1)", "//www.iocoder.cn/a.png", "data:image/png;base64,AA")) {
            assertServiceException(() -> surveyService.updateCollect(
                            buildCollectReqVO(new SurveyDO.Collect().setWechatShareImage(image)), OWNER_ID),
                    SETTING_INVALID, "微信分享图标地址须以 http://、https:// 或 / 开头");
        }
    }

    @Test
    public void testGetSurveySetting_wechatMpConfigured() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();
        Integer userType = UserTypeEnum.MEMBER.getValue();

        // 调用，并断言：没有配置
        assertFalse(surveyService.getSurveySetting(settingSurvey.getId(), OWNER_ID).getWechatMpConfigured());

        // 调用，并断言：已配置
        when(socialClientApi.getAvailableSocialTypeList(eq(userType))).thenReturn(
                Collections.singletonList(SocialTypeEnum.WECHAT_MP.getType()));
        assertTrue(surveyService.getSurveySetting(settingSurvey.getId(), OWNER_ID).getWechatMpConfigured());

        // 调用，并断言：查询失败时按未配置处理，不影响打开设置
        when(socialClientApi.getAvailableSocialTypeList(eq(userType))).thenThrow(new IllegalStateException("连接失败"));
        assertFalse(surveyService.getSurveySetting(settingSurvey.getId(), OWNER_ID).getWechatMpConfigured());
    }

    @Test
    public void testUpdateCollect_draft() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();
        // 准备参数：开启云端暂存与自动回填
        SurveySettingUpdateCollectReqVO reqVO = buildCollectReqVO(new SurveyDO.Collect()
                .setTempSaveEnabled(true).setFillLastAnswer(true))
                .setRespondentScope(SurveyRespondentScopeEnum.ALL.getScope());

        // 调用，并断言：能识别填写人时，两个开关都生效
        surveyService.updateCollect(reqVO.setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode()), OWNER_ID);
        assertDraftSetting(true, true);
        surveyService.updateCollect(reqVO.setAccessMode(SurveyAccessModeEnum.WHITELIST.getMode()), OWNER_ID);
        assertDraftSetting(true, true);

        // 调用，并断言：公开访问无法识别填写人，两个开关都关闭
        surveyService.updateCollect(reqVO.setAccessMode(SurveyAccessModeEnum.PUBLIC.getMode()), OWNER_ID);
        assertDraftSetting(false, false);

        // 调用，并断言：密码访问同样关闭
        reqVO.getCollect().setPassword("123456");
        surveyService.updateCollect(reqVO.setAccessMode(SurveyAccessModeEnum.PASSWORD.getMode()), OWNER_ID);
        assertDraftSetting(false, false);

        // 调用，并断言：没有传入时，默认关闭
        surveyService.updateCollect(buildCollectReqVO().setAccessMode(SurveyAccessModeEnum.WHITELIST.getMode()), OWNER_ID);
        assertDraftSetting(false, false);
    }

    @Test
    public void testUpdateCollect_draftWechat() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();
        // 准备参数：公开问卷，开启微信授权、云端暂存与自动回填
        SurveySettingUpdateCollectReqVO reqVO = buildCollectReqVO(new SurveyDO.Collect()
                .setWechatAuthEnabled(true).setTempSaveEnabled(true).setFillLastAnswer(true));

        // 调用，并断言：微信授权能识别填写人，两个开关都生效
        surveyService.updateCollect(reqVO, OWNER_ID);
        assertDraftSetting(true, true);

        // mock 数据：匿名问卷
        surveyMapper.updateById(new SurveyDO().setId(settingSurvey.getId()).setAnonymous(true));

        // 调用，并断言：可以暂存，不能回填
        surveyService.updateCollect(reqVO, OWNER_ID);
        assertDraftSetting(true, false);

        // 调用，并断言：关闭微信授权后，无法识别填写人
        reqVO.getCollect().setWechatAuthEnabled(false);
        surveyService.updateCollect(reqVO, OWNER_ID);
        assertDraftSetting(false, false);
    }

    @Test
    public void testUpdateCollect_draftAnonymous() {
        // mock 数据：已发布，并已回收 5 份答卷；匿名问卷
        createSettingSurvey();
        surveyMapper.updateById(new SurveyDO().setId(settingSurvey.getId()).setAnonymous(true));
        // 准备参数
        SurveySettingUpdateCollectReqVO reqVO = buildCollectReqVO(new SurveyDO.Collect()
                .setTempSaveEnabled(true).setFillLastAnswer(true))
                .setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode())
                .setRespondentScope(SurveyRespondentScopeEnum.ALL.getScope());

        // 调用
        surveyService.updateCollect(reqVO, OWNER_ID);
        // 断言：可以暂存，不能回填
        assertDraftSetting(true, false);
    }

    @Test
    public void testUpdateCollect_period() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();
        // 准备参数：星期乱序且重复
        SurveySettingUpdateCollectReqVO reqVO = buildCollectReqVO(new SurveyDO.Collect()
                .setAnswerTimeLimit(1).setMinAnswerDuration(59).setAllowedWeekdays(Arrays.asList(5, 1, 5))
                .setDailyStartTime("09:00").setDailyEndTime("18:00"));

        // 调用
        surveyService.updateCollect(reqVO, OWNER_ID);
        // 断言：星期去重后升序
        SurveySettingRespVO.Collect collect = surveyService.getSurveySetting(settingSurvey.getId(), OWNER_ID).getCollect();
        assertEquals(1, collect.getAnswerTimeLimit());
        assertEquals(59, collect.getMinAnswerDuration());
        assertEquals(Arrays.asList(1, 5), collect.getAllowedWeekdays());
        assertEquals("09:00", collect.getDailyStartTime());
        assertEquals("18:00", collect.getDailyEndTime());

        // 调用：清空
        surveyService.updateCollect(buildCollectReqVO(new SurveyDO.Collect().setAllowedWeekdays(new ArrayList<>())), OWNER_ID);
        // 断言：恢复为不限制
        SurveyDO.Collect dbCollect = getSurvey().getCollect();
        assertNull(dbCollect.getAnswerTimeLimit());
        assertNull(dbCollect.getMinAnswerDuration());
        assertNull(dbCollect.getAllowedWeekdays());
        assertNull(dbCollect.getDailyStartTime());
        assertNull(dbCollect.getDailyEndTime());
    }

    @Test
    public void testUpdateCollect_periodInvalid() {
        // 调用，并断言：合法的取值
        assertCollectViolation(new SurveyDO.Collect(), null);
        assertCollectViolation(new SurveyDO.Collect().setAnswerTimeLimit(1440).setMinAnswerDuration(3600)
                .setAllowedWeekdays(Arrays.asList(1, 7)).setDailyStartTime("00:00").setDailyEndTime("23:59"), null);

        // 调用，并断言异常：每日时段只填一半、先后颠倒、相等、格式不正确
        String dailyTimeMessage = "每日可填时段须同时设置开始与结束时间，且开始时间早于结束时间";
        assertCollectViolation(new SurveyDO.Collect().setDailyStartTime("09:00"), dailyTimeMessage);
        assertCollectViolation(new SurveyDO.Collect().setDailyEndTime("18:00"), dailyTimeMessage);
        assertCollectViolation(new SurveyDO.Collect().setDailyStartTime("18:00").setDailyEndTime("09:00"), dailyTimeMessage);
        assertCollectViolation(new SurveyDO.Collect().setDailyStartTime("09:00").setDailyEndTime("09:00"), dailyTimeMessage);
        assertCollectViolation(new SurveyDO.Collect().setDailyStartTime("09:00").setDailyEndTime("24:00"), "每日结束时间格式不正确");

        // 调用，并断言异常：星期
        assertCollectViolation(new SurveyDO.Collect().setAllowedWeekdays(Arrays.asList(1, 8)), "星期不正确");
        assertCollectViolation(new SurveyDO.Collect().setAllowedWeekdays(Collections.singletonList(0)), "星期不正确");

        // 调用，并断言异常：答题限时与最短答题时长
        assertCollectViolation(new SurveyDO.Collect().setAnswerTimeLimit(1441), "答题限时最大值为 1440 分钟");
        assertCollectViolation(new SurveyDO.Collect().setMinAnswerDuration(3601), "最短答题时长最大值为 3600 秒");
        assertCollectViolation(new SurveyDO.Collect().setAnswerTimeLimit(1).setMinAnswerDuration(60), "最短答题时长必须小于答题限时");
    }

    @Test
    public void testUpdateCollect_limitInvalid() {
        // 调用，并断言：合法的取值
        assertCollectViolation(new SurveyDO.Collect().setDeviceLimitPeriod(SurveyIpLimitPeriodEnum.YEAR.getPeriod())
                .setDeviceLimitCount(1000).setCaptchaAfterCount(1000), null);

        // 调用，并断言异常：设备限次只填一半、超出范围
        String deviceLimitMessage = "设备限次的周期与次数必须同时设置";
        assertCollectViolation(new SurveyDO.Collect().setDeviceLimitCount(1), deviceLimitMessage);
        assertCollectViolation(new SurveyDO.Collect().setDeviceLimitPeriod(1), deviceLimitMessage);
        assertCollectViolation(new SurveyDO.Collect().setDeviceLimitPeriod(1).setDeviceLimitCount(0), "设备限次次数最小值为 1");
        assertCollectViolation(new SurveyDO.Collect().setDeviceLimitPeriod(1).setDeviceLimitCount(1001), "设备限次次数最大值为 1000");

        // 调用，并断言异常：滑块验证触发次数超出范围
        assertCollectViolation(new SurveyDO.Collect().setCaptchaAfterCount(0), "滑块验证触发次数最小值为 1");
        assertCollectViolation(new SurveyDO.Collect().setCaptchaAfterCount(1001), "滑块验证触发次数最大值为 1000");
    }

    /**
     * 断言收集设置的参数校验结果
     *
     * @param message 错误提示，为空表示校验通过
     */
    private static void assertCollectViolation(SurveyDO.Collect collect, String message) {
        collect.setCaptchaEnabled(false).setOwnerMailEnabled(false).setResultType(SurveyResultTypeEnum.THANKS.getType());
        SurveySettingUpdateCollectReqVO reqVO = new SurveySettingUpdateCollectReqVO().setSurveyId(1L)
                .setAccessMode(SurveyAccessModeEnum.PUBLIC.getMode())
                .setCollect(toBean(collect, SurveySettingUpdateCollectReqVO.Collect.class));
        if (message == null) {
            assertDoesNotThrow(() -> ValidationUtils.validate(reqVO));
            return;
        }
        ConstraintViolationException exception = assertThrows(ConstraintViolationException.class,
                () -> ValidationUtils.validate(reqVO));
        assertEquals(Collections.singleton(message),
                convertSet(exception.getConstraintViolations(), ConstraintViolation::getMessage));
    }

    @Test
    public void testGetSurveySetting_draftDefault() {
        // mock 数据：历史问卷，收集设置中没有暂存与回填
        createSettingSurvey();

        // 调用
        SurveySettingRespVO respVO = surveyService.getSurveySetting(settingSurvey.getId(), OWNER_ID);
        // 断言：返回关闭而不是空
        assertFalse(respVO.getCollect().getTempSaveEnabled());
        assertFalse(respVO.getCollect().getFillLastAnswer());
    }

    @Test
    public void testUpdateCollect_result() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();
        // mock 数据
        surveyMapper.updateById(new SurveyDO().setId(settingSurvey.getId()).setAnonymous(true));

        // 调用，并断言异常：匿名问卷不能公开投票结果
        assertServiceException(() -> surveyService.updateCollect(buildCollectReqVO(SurveyResultTypeEnum.VOTE), OWNER_ID),
                SETTING_ANONYMOUS_NOT_ALLOWED, "公开投票结果");

        // 调用，并断言异常：跳转地址不正确
        SurveySettingUpdateCollectReqVO reqVO = buildCollectReqVO(SurveyResultTypeEnum.REDIRECT);
        reqVO.getCollect().setRedirectUrl("javascript:alert(1)");
        assertServiceException(() -> surveyService.updateCollect(reqVO, OWNER_ID),
                SETTING_INVALID, "跳转地址须以 http:// 或 https:// 开头");
    }

    @Test
    public void testUpdateCollect_submitConfirm() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();

        // 调用
        surveyService.updateCollect(buildCollectReqVO(new SurveyDO.Collect().setSubmitConfirmEnabled(true)
                .setSubmitConfirmMessage("  提交后不能修改 ")), OWNER_ID);
        // 断言：去掉首尾空格
        SurveySettingRespVO.Collect collect = surveyService.getSurveySetting(settingSurvey.getId(), OWNER_ID).getCollect();
        assertTrue(collect.getSubmitConfirmEnabled());
        assertEquals("提交后不能修改", collect.getSubmitConfirmMessage());

        // 调用：没有传入开关，提示语只有空格
        surveyService.updateCollect(buildCollectReqVO(new SurveyDO.Collect().setSubmitConfirmMessage(" ")), OWNER_ID);
        // 断言：默认关闭
        SurveyDO.Collect dbCollect = getSurvey().getCollect();
        assertFalse(dbCollect.getSubmitConfirmEnabled());
        assertNull(dbCollect.getSubmitConfirmMessage());
    }

    @Test
    public void testUpdateCollect_resultMessage() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();

        // 调用：富文本
        surveyService.updateCollect(buildCollectReqVO(new SurveyDO.Collect().setResultMessage(
                "<p onclick=\"alert(1)\"><strong>感谢</strong><font color=\"#e03e2d\">参与</font></p><script>alert(1)</script>")), OWNER_ID);
        // 断言：保留排版与文字颜色，去掉脚本
        assertEquals("<p><strong>感谢</strong><font color=\"#e03e2d\">参与</font></p>",
                getSurvey().getCollect().getResultMessage());

        // 调用：纯文本
        surveyService.updateCollect(buildCollectReqVO(new SurveyDO.Collect().setResultMessage("感谢 A&B\n再见")), OWNER_ID);
        // 断言：保持原样
        assertEquals("感谢 A&B\n再见", getSurvey().getCollect().getResultMessage());
    }

    @Test
    public void testUpdateCollect_resultImageUrl() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();

        // 调用，并断言：http(s) 地址与站内路径
        for (String url : Arrays.asList("http://www.iocoder.cn/a.png", "https://www.iocoder.cn/a.png", "/images/a.png")) {
            surveyService.updateCollect(buildCollectReqVO(new SurveyDO.Collect().setResultImageUrl(url)), OWNER_ID);
            assertEquals(url, getSurvey().getCollect().getResultImageUrl());
        }

        // 调用，并断言：清空
        surveyService.updateCollect(buildCollectReqVO(new SurveyDO.Collect().setResultImageUrl("")), OWNER_ID);
        assertNull(getSurvey().getCollect().getResultImageUrl());

        // 调用，并断言异常：伪协议、协议相对地址、相对路径
        for (String url : Arrays.asList("javascript:alert(1)", "data:text/html,1", "//www.iocoder.cn/a.png", "a.png")) {
            assertServiceException(() -> surveyService.updateCollect(
                    buildCollectReqVO(new SurveyDO.Collect().setResultImageUrl(url)), OWNER_ID),
                    SETTING_INVALID, "结果页配图地址须以 http://、https:// 或 / 开头");
        }
    }

    @Test
    public void testUpdateCollect_redirectWithAnswerId() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();
        // 准备参数
        SurveySettingUpdateCollectReqVO reqVO = buildCollectReqVO(new SurveyDO.Collect()
                .setResultType(SurveyResultTypeEnum.REDIRECT.getType()).setRedirectUrl("https://www.iocoder.cn")
                .setRedirectWithAnswerId(true));

        // 调用，并断言：非匿名问卷
        surveyService.updateCollect(reqVO, OWNER_ID);
        assertTrue(getSurvey().getCollect().getRedirectWithAnswerId());

        // mock 数据：改为匿名
        surveyMapper.updateById(new SurveyDO().setId(settingSurvey.getId()).setAnonymous(true));

        // 调用，并断言：查询时视为关闭
        assertFalse(surveyService.getSurveySetting(settingSurvey.getId(), OWNER_ID).getCollect().getRedirectWithAnswerId());

        // 调用，并断言：保存时强制关闭
        surveyService.updateCollect(reqVO, OWNER_ID);
        assertFalse(getSurvey().getCollect().getRedirectWithAnswerId());
    }

    @Test
    public void testUpdateCollect_notifyEmails() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();

        // 调用
        surveyService.updateCollect(buildCollectReqVO(new SurveyDO.Collect().setNotifyEmails(
                Arrays.asList(" A@iocoder.cn ", "a@iocoder.cn", "", "b@iocoder.cn"))), OWNER_ID);
        // 断言：去空格、去重
        assertEquals(Arrays.asList("a@iocoder.cn", "b@iocoder.cn"),
                surveyService.getSurveySetting(settingSurvey.getId(), OWNER_ID).getCollect().getNotifyEmails());

        // 调用，并断言异常：格式不正确
        assertServiceException(() -> surveyService.updateCollect(buildCollectReqVO(
                new SurveyDO.Collect().setNotifyEmails(Collections.singletonList("abc"))), OWNER_ID),
                SETTING_INVALID, "通知邮箱「abc」格式不正确");

        // 调用，并断言：清空
        surveyService.updateCollect(buildCollectReqVO(new SurveyDO.Collect().setNotifyEmails(new ArrayList<>())), OWNER_ID);
        assertNull(getSurvey().getCollect().getNotifyEmails());
    }

    @Test
    public void testUpdateCollect_lengthInvalid() {
        // 调用，并断言：达到上限
        assertCollectViolation(new SurveyDO.Collect().setSubmitConfirmMessage(StrUtil.repeat('a', 200))
                .setResultMessage(StrUtil.repeat('a', 5000))
                .setNotifyEmails(Collections.nCopies(20, "a@iocoder.cn")), null);

        // 调用，并断言异常：超出上限
        assertCollectViolation(new SurveyDO.Collect().setSubmitConfirmMessage(StrUtil.repeat('a', 201)),
                "提交前确认提示语长度不能超过 200 个字符");
        assertCollectViolation(new SurveyDO.Collect().setResultMessage(StrUtil.repeat('a', 5001)),
                "感谢语长度不能超过 5000 个字符");
        assertCollectViolation(new SurveyDO.Collect().setNotifyEmails(Collections.nCopies(21, "a@iocoder.cn")),
                "额外通知邮箱不能超过 20 个");
    }

    @Test
    public void testUpdateCollect_vote() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();

        // 调用：开启公开投票结果
        surveyService.updateCollect(buildCollectReqVO(SurveyResultTypeEnum.VOTE), OWNER_ID);
        // 断言
        assertEquals(SurveyResultTypeEnum.VOTE.getType(), getSurvey().getCollect().getResultType());

        // 调用：关闭
        surveyService.updateCollect(buildCollectReqVO(SurveyResultTypeEnum.THANKS), OWNER_ID);
        // 断言
        assertEquals(SurveyResultTypeEnum.THANKS.getType(), getSurvey().getCollect().getResultType());
        // 断言：每次都只要求读写权限
        verify(permissionService, times(2)).validateSurveyWritable(settingSurvey.getId(), OWNER_ID);
    }

    @Test
    public void testUpdateCollect_maxAnswerCount() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();
        // mock 数据：已发布，已回收 5 份
        updateMaxAnswerCount(10);

        // 调用，并断言异常：小于已回收数量时返回真实数量
        assertServiceException(() -> surveyService.updateCollect(buildCollectReqVO().setMaxAnswerCount(4), OWNER_ID),
                SETTING_MAX_ANSWER_COUNT_TOO_SMALL, 5);
        // 断言：设置没有变化
        assertEquals(10, getSurvey().getMaxAnswerCount());

        // 调用：改为已回收数量
        surveyService.updateCollect(buildCollectReqVO().setMaxAnswerCount(5), OWNER_ID);
        // 断言
        assertEquals(5, getSurvey().getMaxAnswerCount());

        // 调用：改为不限；已有答卷时也允许
        surveyService.updateCollect(buildCollectReqVO().setMaxAnswerCount(0), OWNER_ID);
        // 断言
        assertEquals(0, getSurvey().getMaxAnswerCount());

        // 调用：没有传入时，同样为不限
        updateMaxAnswerCount(10);
        surveyService.updateCollect(buildCollectReqVO(), OWNER_ID);
        // 断言
        assertEquals(0, getSurvey().getMaxAnswerCount());
    }

    @Test
    public void testUpdateCollect_maxAnswerCountDraft() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();
        // mock 数据：尚未发布，没有答卷
        updateDraft();

        // 调用：设置上限
        surveyService.updateCollect(buildCollectReqVO().setMaxAnswerCount(20), OWNER_ID);
        // 断言
        assertEquals(20, getSurvey().getMaxAnswerCount());

        // 调用：清空上限
        surveyService.updateCollect(buildCollectReqVO(), OWNER_ID);
        // 断言
        assertEquals(0, getSurvey().getMaxAnswerCount());
    }

    @Test
    public void testUpdateEvaluation() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();
        // 准备参数
        SurveySettingUpdateEvaluationReqVO reqVO = new SurveySettingUpdateEvaluationReqVO().setSurveyId(settingSurvey.getId())
                .setEvaluation(new SurveyEvaluationConfig().setEnabled(false).setShowQuestionDetail(true));

        // 调用
        surveyService.updateEvaluation(reqVO, OWNER_ID);
        // 断言：写入草稿，其余内容保留
        SurveySchema content = getSurvey().getContent();
        assertFalse(content.getEvaluation().getEnabled());
        assertTrue(content.getEvaluation().getShowQuestionDetail());
        assertEquals(settingSurvey.getContent().getQuestions().size(), content.getQuestions().size());
        // 断言：修订号加 1，修改前打开的设计器不能再覆盖
        assertEquals(1, getSurvey().getDraftRevision());
        assertServiceException(() -> surveyService.saveDraft(new SurveyDraftSaveReqVO().setId(settingSurvey.getId())
                .setTitle("标题").setContent(buildSchema()).setDraftRevision(0), OWNER_ID), SURVEY_DRAFT_CONFLICT);
    }

    @Test
    public void testUpdateChannels() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();

        // 调用
        surveyService.updateChannels(buildChannelsReqVO("wechat", "微信"), OWNER_ID);
        // 断言：没有传入启用状态时，默认启用
        assertEquals(Collections.singletonList(new SurveyDO.Channel().setCode("wechat").setName("微信").setEnabled(true)),
                getSurvey().getChannels());

        // 调用：停用
        SurveySettingUpdateChannelsReqVO disableReqVO = buildChannelsReqVO("wechat", "微信");
        disableReqVO.getChannels().get(0).setEnabled(false);
        surveyService.updateChannels(disableReqVO, OWNER_ID);
        // 断言
        assertFalse(getSurvey().getChannels().get(0).getEnabled());

        // 调用，并断言异常：系统保留、重复
        assertServiceException(() -> surveyService.updateChannels(buildChannelsReqVO("mail", "邮件"), OWNER_ID),
                SETTING_INVALID, "渠道码「mail」为系统保留");
        SurveySettingUpdateChannelsReqVO.Channel channel = new SurveySettingUpdateChannelsReqVO.Channel()
                .setCode("weibo").setName("微博");
        assertServiceException(() -> surveyService.updateChannels(new SurveySettingUpdateChannelsReqVO()
                .setSurveyId(settingSurvey.getId()).setChannels(Arrays.asList(channel, channel)), OWNER_ID),
                SETTING_INVALID, "渠道码「weibo」重复");

        // 调用：清空
        surveyService.updateChannels(new SurveySettingUpdateChannelsReqVO().setSurveyId(settingSurvey.getId())
                .setChannels(Collections.emptyList()), OWNER_ID);
        // 断言
        assertTrue(getSurvey().getChannels().isEmpty());
    }

    @Test
    public void testGetSurveySetting_channels() {
        // mock 数据：wechat 没有设置过启用状态，weibo 已停用
        createSettingSurvey();
        Long surveyId = settingSurvey.getId();
        surveyMapper.updateById(new SurveyDO().setId(surveyId).setChannels(Arrays.asList(
                new SurveyDO.Channel().setCode("wechat").setName("微信"),
                new SurveyDO.Channel().setCode("weibo").setName("微博").setEnabled(false))));
        // mock 数据：wechat 有 2 份有效、1 份作废，默认渠道与其它问卷各 1 份
        answerMapper.insertBatch(Arrays.asList(
                buildAnswer(surveyId, SurveyAnswerStatusEnum.VALID).setChannelCode("wechat"),
                buildAnswer(surveyId, SurveyAnswerStatusEnum.VALID).setChannelCode("wechat"),
                buildAnswer(surveyId, SurveyAnswerStatusEnum.INVALID).setChannelCode("wechat"),
                buildAnswer(surveyId, SurveyAnswerStatusEnum.VALID),
                buildAnswer(OTHER_SURVEY_ID, SurveyAnswerStatusEnum.VALID).setChannelCode("weibo")));

        // 调用
        List<SurveySettingRespVO.Channel> channels = surveyService.getSurveySetting(surveyId, OWNER_ID).getChannels();
        // 断言：只统计本问卷的有效答卷，没有设置过启用状态时视为启用
        assertEquals(Arrays.asList(true, false), convertList(channels, SurveySettingRespVO.Channel::getEnabled));
        assertEquals(Arrays.asList(2L, 0L), convertList(channels, SurveySettingRespVO.Channel::getAnswerCount));

        // mock 数据：匿名问卷
        surveyMapper.updateById(new SurveyDO().setId(surveyId).setAnonymous(true));

        // 调用
        channels = surveyService.getSurveySetting(surveyId, OWNER_ID).getChannels();
        // 断言：不返回答卷数
        assertEquals(2, channels.size());
        channels.forEach(channel -> assertNull(channel.getAnswerCount()));
    }

    @Test
    public void testUpdateWebhooks_secret() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();
        // 准备参数
        SurveySettingUpdateWebhooksReqVO.Webhook item = buildWebhookItem();

        // 调用：新增时自动生成密钥
        surveyService.updateWebhooks(buildWebhooksReqVO(item), OWNER_ID);
        // 断言
        SurveyDO.Webhook webhook = getSurvey().getWebhooks().get(0);
        assertEquals(32, webhook.getSecret().length());
        assertEquals(URL, webhook.getUrl());

        // 调用：不传密钥，或传入过期的密钥
        surveyService.updateWebhooks(buildWebhooksReqVO(item.setId(webhook.getId())), OWNER_ID);
        assertEquals(webhook, getSurvey().getWebhooks().get(0));
        surveyService.updateWebhooks(buildWebhooksReqVO(item.setSecret("expired")), OWNER_ID);
        // 断言：沿用原密钥
        assertEquals(webhook, getSurvey().getWebhooks().get(0));

        // 调用：重置密钥，同时传入当前密钥
        surveyService.updateWebhooks(buildWebhooksReqVO(item.setSecret(webhook.getSecret()).setResetSecret(true)), OWNER_ID);
        // 断言：重新生成
        String secret = getSurvey().getWebhooks().get(0).getSecret();
        assertEquals(32, secret.length());
        assertNotEquals(webhook.getSecret(), secret);
    }

    @Test
    public void testUpdateWebhooks_robotSecret() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();
        // 准备参数
        SurveySettingUpdateWebhooksReqVO.Webhook item = buildWebhookItem()
                .setPreset(SurveyWebhookPresetEnum.DINGTALK.getPreset()).setSecret("SEC123");

        // 调用，并断言：按传入值保存
        surveyService.updateWebhooks(buildWebhooksReqVO(item), OWNER_ID);
        assertEquals("SEC123", getSurvey().getWebhooks().get(0).getSecret());

        // 调用，并断言：留空时取消加签
        item.setId(getSurvey().getWebhooks().get(0).getId()).setSecret("");
        surveyService.updateWebhooks(buildWebhooksReqVO(item), OWNER_ID);
        assertNull(getSurvey().getWebhooks().get(0).getSecret());

        // 调用，并断言：切换为通用 JSON 时，不沿用另一个平台的密钥
        surveyService.updateWebhooks(buildWebhooksReqVO(item.setSecret("SEC123")), OWNER_ID);
        item.setPreset(SurveyWebhookPresetEnum.GENERIC.getPreset()).setSecret(null);
        surveyService.updateWebhooks(buildWebhooksReqVO(item), OWNER_ID);
        assertEquals(32, getSurvey().getWebhooks().get(0).getSecret().length());
    }

    @Test
    public void testUpdateWebhooks_method() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();
        // 准备参数
        SurveySettingUpdateWebhooksReqVO.Webhook item = buildWebhookItem();

        // 调用，并断言：不传时为 POST
        surveyService.updateWebhooks(buildWebhooksReqVO(item), OWNER_ID);
        assertEquals("POST", getSurvey().getWebhooks().get(0).getMethod());

        // 调用，并断言：通用 JSON 可以改为 GET
        item.setId(getSurvey().getWebhooks().get(0).getId()).setMethod("GET");
        surveyService.updateWebhooks(buildWebhooksReqVO(item), OWNER_ID);
        assertEquals("GET", getSurvey().getWebhooks().get(0).getMethod());

        // 调用，并断言：群机器人固定为 POST
        surveyService.updateWebhooks(buildWebhooksReqVO(item.setPreset(SurveyWebhookPresetEnum.WECOM.getPreset())), OWNER_ID);
        assertEquals("POST", getSurvey().getWebhooks().get(0).getMethod());
    }

    @Test
    public void testUpdateSyncApi_success() {
        // mock 数据：已发布，并已回收 5 份答卷；已设置访问密码
        createSettingSurvey();
        surveyMapper.updateById(new SurveyDO().setId(settingSurvey.getId())
                .setCollect(new SurveyDO.Collect().setPassword("123456")));
        // 准备参数
        SurveySettingUpdateSyncApiReqVO reqVO = new SurveySettingUpdateSyncApiReqVO()
                .setSurveyId(settingSurvey.getId()).setEnabled(true);

        // 调用：首次开启
        surveyService.updateSyncApi(reqVO, OWNER_ID);
        // 断言：生成密钥，其它收集设置不变
        SurveyDO.Collect collect = getSurvey().getCollect();
        String apiKey = collect.getSyncApiKey();
        assertEquals(32, apiKey.length());
        assertTrue(collect.getSyncApiEnabled());
        assertEquals("123456", collect.getPassword());

        // 调用：关闭后再次开启
        surveyService.updateSyncApi(reqVO.setEnabled(false), OWNER_ID);
        assertFalse(getSurvey().getCollect().getSyncApiEnabled());
        surveyService.updateSyncApi(reqVO.setEnabled(true), OWNER_ID);
        // 断言：沿用原密钥
        assertTrue(getSurvey().getCollect().getSyncApiEnabled());
        assertEquals(apiKey, getSurvey().getCollect().getSyncApiKey());

        // 调用：重置密钥
        surveyService.updateSyncApi(reqVO.setResetApiKey(true), OWNER_ID);
        // 断言
        assertEquals(32, getSurvey().getCollect().getSyncApiKey().length());
        assertNotEquals(apiKey, getSurvey().getCollect().getSyncApiKey());
        verify(permissionService, times(4)).validateSurveyWritable(settingSurvey.getId(), OWNER_ID);
    }

    @Test
    public void testUpdateSyncApi_disabled() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();

        // 调用：从未开启过时关闭
        surveyService.updateSyncApi(new SurveySettingUpdateSyncApiReqVO()
                .setSurveyId(settingSurvey.getId()).setEnabled(false), OWNER_ID);
        // 断言：不生成密钥
        assertFalse(getSurvey().getCollect().getSyncApiEnabled());
        assertNull(getSurvey().getCollect().getSyncApiKey());
    }

    @Test
    public void testUpdateCollect_syncApi() {
        // mock 数据：已发布，并已回收 5 份答卷；已开启数据同步 API
        createSettingSurvey();
        surveyMapper.updateById(new SurveyDO().setId(settingSurvey.getId())
                .setCollect(new SurveyDO.Collect().setSyncApiEnabled(true).setSyncApiKey("sync-key")));

        // 调用
        surveyService.updateCollect(buildCollectReqVO(), OWNER_ID);
        // 断言：开关与密钥不被覆盖
        assertTrue(getSurvey().getCollect().getSyncApiEnabled());
        assertEquals("sync-key", getSurvey().getCollect().getSyncApiKey());
    }

    @Test
    public void testUpdateReportShare_success() {
        // mock 数据：已发布，并已回收 5 份答卷；已设置访问密码
        createSettingSurvey();
        surveyMapper.updateById(new SurveyDO().setId(settingSurvey.getId())
                .setCollect(new SurveyDO.Collect().setPassword("123456").setSyncApiKey("sync-key")));
        // 准备参数
        SurveySettingUpdateReportShareReqVO reqVO = new SurveySettingUpdateReportShareReqVO()
                .setSurveyId(settingSurvey.getId()).setEnabled(true).setPassword(" 报表 pwd ");

        // 调用：开启并设置密码
        surveyService.updateReportShare(reqVO, OWNER_ID);
        // 断言：密码原样保存，其它收集设置不变
        SurveyDO.Collect collect = getSurvey().getCollect();
        assertTrue(collect.getReportShareEnabled());
        assertEquals(" 报表 pwd ", collect.getReportSharePassword());
        assertEquals("123456", collect.getPassword());
        assertEquals("sync-key", collect.getSyncApiKey());

        for (String password : new String[]{null, "", "  "}) {
            // 调用：关闭并清空密码
            surveyService.updateReportShare(reqVO.setEnabled(false).setPassword(password), OWNER_ID);
            // 断言
            assertFalse(getSurvey().getCollect().getReportShareEnabled());
            assertNull(getSurvey().getCollect().getReportSharePassword());
        }
        verify(permissionService, times(4)).validateSurveyWritable(settingSurvey.getId(), OWNER_ID);
    }

    @Test
    public void testUpdateReportShare_noPermission() {
        // mock 数据：已发布，并已回收 5 份答卷；只读协作者
        createSettingSurvey();
        permissionMapper.insert(new SurveyPermissionDO().setSurveyId(settingSurvey.getId()).setUserId(OTHER_USER_ID)
                .setLevel(SurveyPermissionLevelEnum.READ.getLevel()));

        // 调用，并断言异常
        assertThrows(ServiceException.class, () -> surveyService.updateReportShare(
                new SurveySettingUpdateReportShareReqVO().setSurveyId(settingSurvey.getId()).setEnabled(true),
                OTHER_USER_ID));
    }

    @Test
    public void testUpdateCollect_reportShare() {
        // mock 数据：已发布，并已回收 5 份答卷；已开启公开统计报表
        createSettingSurvey();
        surveyMapper.updateById(new SurveyDO().setId(settingSurvey.getId())
                .setCollect(new SurveyDO.Collect().setReportShareEnabled(true).setReportSharePassword("report-pwd")));

        // 调用
        surveyService.updateCollect(buildCollectReqVO(), OWNER_ID);
        // 断言：开关与密码不被覆盖
        assertTrue(getSurvey().getCollect().getReportShareEnabled());
        assertEquals("report-pwd", getSurvey().getCollect().getReportSharePassword());
    }

    @Test
    public void testUpdateCollect_concurrently() throws Exception {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();

        for (int i = 0; i < 5; i++) {
            // 准备参数：三个分区都保存在 collect 中
            SurveySettingUpdateCollectReqVO collectReqVO = buildCollectReqVO(
                    new SurveyDO.Collect().setClosedMessage("安排 " + i));
            SurveySettingUpdateSyncApiReqVO syncApiReqVO = new SurveySettingUpdateSyncApiReqVO()
                    .setSurveyId(settingSurvey.getId()).setEnabled(i % 2 == 0);
            SurveySettingUpdateReportShareReqVO reportShareReqVO = new SurveySettingUpdateReportShareReqVO()
                    .setSurveyId(settingSurvey.getId()).setEnabled(true).setPassword("report-" + i);

            // 调用：同时修改
            List<Runnable> tasks = Arrays.asList(() -> surveyService.updateCollect(collectReqVO, OWNER_ID),
                    () -> surveyService.updateSyncApi(syncApiReqVO, OWNER_ID),
                    () -> surveyService.updateReportShare(reportShareReqVO, OWNER_ID));
            List<Throwable> errors = SurveySubmitTestData.runConcurrently(tasks.size(), index -> tasks.get(index).run());
            // 断言：互不覆盖
            assertTrue(errors.isEmpty(), errors::toString);
            SurveyDO.Collect collect = getSurvey().getCollect();
            assertEquals("安排 " + i, collect.getClosedMessage());
            assertEquals(i % 2 == 0, collect.getSyncApiEnabled());
            assertEquals("report-" + i, collect.getReportSharePassword());
        }
    }

    @Test
    public void testUpdateSetting_passwordTooShort() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();
        // 准备参数
        String reason = "密码长度不能少于 4 位";
        SurveySettingUpdateCollectReqVO collectReqVO = buildCollectReqVO(new SurveyDO.Collect().setPassword("123"));
        SurveySettingUpdateReportShareReqVO reportShareReqVO = new SurveySettingUpdateReportShareReqVO()
                .setSurveyId(settingSurvey.getId()).setEnabled(true).setPassword("123");
        SurveySettingUpdateShareQueriesReqVO.ShareQuery item = toShareQueryItem(
                buildShareQuery(null, "查询", "q_name", 1)).setPassword("123");

        // 调用，并断言异常：访问密码、公开报表密码、公开查询密码
        assertServiceException(() -> surveyService.updateCollect(collectReqVO, OWNER_ID), SETTING_INVALID, reason);
        assertServiceException(() -> surveyService.updateReportShare(reportShareReqVO, OWNER_ID), SETTING_INVALID, reason);
        assertServiceException(() -> surveyService.updateShareQueries(buildShareQueriesReqVO(item), OWNER_ID),
                SETTING_INVALID, reason);

        // 调用：刚好 4 位
        collectReqVO.getCollect().setPassword("1234");
        surveyService.updateCollect(collectReqVO, OWNER_ID);
        surveyService.updateReportShare(reportShareReqVO.setPassword("1234"), OWNER_ID);
        surveyService.updateShareQueries(buildShareQueriesReqVO(item.setPassword("1234")), OWNER_ID);
        // 断言
        assertEquals("1234", getSurvey().getCollect().getPassword());
        assertEquals("1234", getSurvey().getCollect().getReportSharePassword());
        assertEquals("1234", getSurvey().getShareQueries().get(0).getPassword());
    }

    @Test
    public void testUpdateReportShare_oldShortPassword() {
        // mock 数据：规则上线前保存的短密码
        createSettingSurvey();
        surveyMapper.updateById(new SurveyDO().setId(settingSurvey.getId())
                .setCollect(new SurveyDO.Collect().setReportShareEnabled(true).setReportSharePassword("123")));

        // 调用：密码不变，只关闭报表
        surveyService.updateReportShare(new SurveySettingUpdateReportShareReqVO()
                .setSurveyId(settingSurvey.getId()).setEnabled(false).setPassword("123"), OWNER_ID);
        // 断言
        assertFalse(getSurvey().getCollect().getReportShareEnabled());
        assertEquals("123", getSurvey().getCollect().getReportSharePassword());
    }

    @Test
    public void testUpdateWebhooks_privateAddress() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();
        // 准备参数
        SurveySettingUpdateWebhooksReqVO reqVO = buildWebhooksReqVO(buildWebhookItem().setUrl("http://10.0.0.8/hook"));

        // 调用，并断言异常：默认不能推送到内网
        assertServiceException(() -> surveyService.updateWebhooks(reqVO, OWNER_ID),
                WEBHOOK_URL_INVALID, "不能指向内网或本机地址");

        // mock 方法：允许推送到企业内网
        surveyProperties.setWebhookAllowPrivateAddress(true);
        try {
            // 调用，并断言
            surveyService.updateWebhooks(reqVO, OWNER_ID);
            assertEquals("http://10.0.0.8/hook", getSurvey().getWebhooks().get(0).getUrl());
            // 调用，并断言异常：云元数据地址始终禁止
            reqVO.getWebhooks().get(0).setUrl("http://169.254.169.254/latest");
            assertServiceException(() -> surveyService.updateWebhooks(reqVO, OWNER_ID),
                    WEBHOOK_URL_INVALID, "不能指向内网或本机地址");
        } finally {
            surveyProperties.setWebhookAllowPrivateAddress(false);
        }
    }

    @Test
    public void testUpdateWebhooks_invalid() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();

        // 调用，并断言异常：编号不存在、没有地址
        assertServiceException(() -> surveyService.updateWebhooks(
                buildWebhooksReqVO(buildWebhookItem().setId("not_exists")), OWNER_ID), WEBHOOK_NOT_EXISTS);
        assertServiceException(() -> surveyService.updateWebhooks(
                buildWebhooksReqVO(buildWebhookItem().setUrl(null)), OWNER_ID), WEBHOOK_URL_INVALID, "不能为空");
    }

    @Test
    public void testUpdateShareQueries_conditionUpdatable() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();
        // 准备参数：条件题设为可修改
        SurveySettingUpdateShareQueriesReqVO.ShareQuery item = toShareQueryItem(
                buildShareQuery(null, "查询", "q_name", 2));
        SurveySettingUpdateShareQueriesReqVO reqVO = buildShareQueriesReqVO(item);

        // 调用，并断言异常：启用与停用时都不能新增
        for (boolean enabled : new boolean[]{true, false}) {
            item.setEnabled(enabled);
            assertServiceException(() -> surveyService.updateShareQueries(reqVO, OWNER_ID),
                    SETTING_INVALID, "公开查询「查询」的条件题不能设为可修改");
        }

        // 调用：条件题改为只读
        item.setEnabled(true).setFields(Collections.singletonMap("q_name", 1));
        surveyService.updateShareQueries(reqVO, OWNER_ID);
        // 断言
        SurveyDO.ShareQuery shareQuery = getSurvey().getShareQueries().get(0);
        assertTrue(shareQuery.getEnabled());
        assertTrue(shareQuery.getQueryCode().startsWith(settingSurvey.getCode() + "_"));
        assertEquals(Collections.singletonMap("q_name", 1), shareQuery.getFields());
    }

    @Test
    public void testUpdateShareQueries_allowUpdate() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();
        // 准备参数：只有 1 道条件题，且没有密码
        SurveySettingUpdateShareQueriesReqVO.ShareQuery item = toShareQueryItem(
                buildShareQuery(null, "查询", "q_name", 1)).setAllowUpdate(true);
        String reason = "公开查询「查询」允许修改时，须至少设置 2 道条件题或查询密码";

        // 调用，并断言异常：密码为空、空串、空白都不算设置
        for (String password : Arrays.asList(null, "", " ")) {
            assertServiceException(() -> surveyService.updateShareQueries(
                    buildShareQueriesReqVO(item.setPassword(password)), OWNER_ID), SETTING_INVALID, reason);
        }

        // 调用，并断言：设置密码
        surveyService.updateShareQueries(buildShareQueriesReqVO(item.setPassword("123456")), OWNER_ID);
        SurveyDO.ShareQuery shareQuery = getSurvey().getShareQueries().get(0);
        assertTrue(shareQuery.getAllowUpdate());

        // 调用，并断言：沿用原密码
        item.setQueryCode(shareQuery.getQueryCode()).setPassword(null);
        surveyService.updateShareQueries(buildShareQueriesReqVO(item), OWNER_ID);
        assertEquals("123456", getSurvey().getShareQueries().get(0).getPassword());

        // 调用，并断言异常：清除密码
        assertServiceException(() -> surveyService.updateShareQueries(
                buildShareQueriesReqVO(item.setPassword("")), OWNER_ID), SETTING_INVALID, reason);

        // 调用，并断言：清除密码，同时改为 2 道条件题
        surveyService.updateShareQueries(buildShareQueriesReqVO(
                item.setConditionKeys(Arrays.asList("q_name", "q_radio"))), OWNER_ID);
        assertNull(getSurvey().getShareQueries().get(0).getPassword());
    }

    @Test
    public void testUpdateShareQueries_allowUpdateDisabled() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();
        // 准备参数：停用，只有 1 道条件题且没有密码
        SurveySettingUpdateShareQueriesReqVO.ShareQuery item = toShareQueryItem(
                buildShareQuery(null, "查询", "q_name", 1)).setAllowUpdate(true).setEnabled(false);

        // 调用，并断言：停用时可以保存
        surveyService.updateShareQueries(buildShareQueriesReqVO(item), OWNER_ID);
        SurveyDO.ShareQuery shareQuery = getSurvey().getShareQueries().get(0);
        assertTrue(shareQuery.getAllowUpdate());

        // 调用，并断言异常：启用时必须满足要求
        item.setQueryCode(shareQuery.getQueryCode()).setEnabled(true);
        assertServiceException(() -> surveyService.updateShareQueries(buildShareQueriesReqVO(item), OWNER_ID),
                SETTING_INVALID, "公开查询「查询」允许修改时，须至少设置 2 道条件题或查询密码");
    }

    @Test
    public void testUpdateShareQueries_allowUpdateRetained() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();
        // mock 数据：规则上线前保存的配置
        SurveyDO.ShareQuery shareQuery = buildShareQuery("code_1", "查询", "q_name", 1).setAllowUpdate(true);
        updateShareQueries(shareQuery);

        // 调用，并断言异常：原样保留也需要补齐
        SurveySettingUpdateShareQueriesReqVO.ShareQuery item = toShareQueryItem(shareQuery);
        assertServiceException(() -> surveyService.updateShareQueries(buildShareQueriesReqVO(item), OWNER_ID),
                SETTING_INVALID, "公开查询「查询」允许修改时，须至少设置 2 道条件题或查询密码");

        // 调用：停用
        surveyService.updateShareQueries(buildShareQueriesReqVO(item.setEnabled(false)), OWNER_ID);
        // 断言
        assertFalse(getSurvey().getShareQueries().get(0).getEnabled());
    }

    @Test
    public void testUpdateShareQueries_disableInvalid() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();
        // mock 数据：两条无效的旧配置，分别为条件题可修改、条件题已删除
        SurveyDO.ShareQuery updatableQuery = buildShareQuery("code_1", "查询一", "q_name", 2);
        SurveyDO.ShareQuery removedQuery = buildShareQuery("code_2", "查询二", "q_removed", 1);
        updateShareQueries(updatableQuery, removedQuery);
        // 准备参数
        SurveySettingUpdateShareQueriesReqVO.ShareQuery updatableItem = toShareQueryItem(updatableQuery);
        SurveySettingUpdateShareQueriesReqVO reqVO = buildShareQueriesReqVO(updatableItem, toShareQueryItem(removedQuery));

        // 调用：停用其中一条
        updatableItem.setEnabled(false);
        surveyService.updateShareQueries(reqVO, OWNER_ID);
        // 断言：不受另一条影响
        List<SurveyDO.ShareQuery> shareQueries = getSurvey().getShareQueries();
        assertFalse(shareQueries.get(0).getEnabled());
        assertTrue(shareQueries.get(1).getEnabled());

        // 调用，并断言异常：重新启用时需要完整校验
        updatableItem.setEnabled(true);
        assertServiceException(() -> surveyService.updateShareQueries(reqVO, OWNER_ID),
                SETTING_INVALID, "公开查询「查询一」的条件题不能设为可修改");

        // 调用：删除其中一条
        surveyService.updateShareQueries(buildShareQueriesReqVO(toShareQueryItem(shareQueries.get(1))), OWNER_ID);
        // 断言
        shareQueries = getSurvey().getShareQueries();
        assertEquals(1, shareQueries.size());
        assertEquals("code_2", shareQueries.get(0).getQueryCode());
    }

    @Test
    public void testUpdateShareQueries_anonymousDisableOne() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();
        // mock 数据：两个查询均启用，条件题都已删除
        updateAnonymousSurvey(buildAnonymousQuery("query_a", true), buildAnonymousQuery("query_b", true));

        // 调用：只停用第一个
        surveyService.updateShareQueries(buildShareQueriesReqVO(
                buildAnonymousQueryItem("query_a", false), buildAnonymousQueryItem("query_b", true)), OWNER_ID);
        // 断言：不被第二个拦截，其余配置沿用原值
        List<SurveyDO.ShareQuery> shareQueries = getSurvey().getShareQueries();
        assertEquals(Arrays.asList(buildAnonymousQuery("query_a", false), buildAnonymousQuery("query_b", true)),
                shareQueries);
        // 断言：校验读写权限
        verify(permissionService).validateSurveyWritable(settingSurvey.getId(), OWNER_ID);
    }

    @Test
    public void testUpdateShareQueries_anonymousRemoveOne() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();
        // mock 数据
        updateAnonymousSurvey(buildAnonymousQuery("query_a", true), buildAnonymousQuery("query_b", true));

        // 调用：只移除第一个
        surveyService.updateShareQueries(buildShareQueriesReqVO(buildAnonymousQueryItem("query_b", true)), OWNER_ID);
        // 断言
        assertEquals(Collections.singletonList(buildAnonymousQuery("query_b", true)), getSurvey().getShareQueries());
    }

    @Test
    public void testUpdateShareQueries_anonymousEnableOrCreateDenied() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();
        // mock 数据
        updateAnonymousSurvey(buildAnonymousQuery("query_a", false));

        // 调用，并断言异常：重新启用
        assertServiceException(() -> surveyService.updateShareQueries(
                buildShareQueriesReqVO(buildAnonymousQueryItem("query_a", true)), OWNER_ID),
                SETTING_ANONYMOUS_NOT_ALLOWED, "公开查询");

        // 调用，并断言异常：新增，即使未启用
        assertServiceException(() -> surveyService.updateShareQueries(
                buildShareQueriesReqVO(buildAnonymousQueryItem(null, false)), OWNER_ID),
                SETTING_ANONYMOUS_NOT_ALLOWED, "公开查询");
        // 断言：未保存，且两次都校验读写权限
        assertEquals(Collections.singletonList(buildAnonymousQuery("query_a", false)), getSurvey().getShareQueries());
        verify(permissionService, times(2))
                .validateSurveyWritable(settingSurvey.getId(), OWNER_ID);
    }

    @Test
    public void testGetSurveySetting_secret() {
        // mock 数据：已发布，并已回收 5 份答卷
        createSettingSurvey();
        // mock 数据
        surveyMapper.updateById(new SurveyDO().setId(settingSurvey.getId())
                .setCollect(new SurveyDO.Collect().setPassword("collect-pwd").setSyncApiEnabled(true).setSyncApiKey("sync-key-5678")
                        .setReportShareEnabled(true).setReportSharePassword("report-pwd-9"))
                .setWebhooks(Collections.singletonList(new SurveyDO.Webhook().setId("w_1").setName("推送")
                        .setPreset(SurveyWebhookPresetEnum.GENERIC.getPreset()).setUrl(URL).setSecret("secret-1234")))
                .setShareQueries(Collections.singletonList(
                        buildShareQuery("code_1", "查询", "q_name", 1).setPassword("query-pwd"))));

        // 调用
        SurveySettingRespVO respVO = surveyService.getSurveySetting(settingSurvey.getId(), OWNER_ID);
        // 断言：读写权限返回完整的地址与密钥，不返回密码
        String json = JsonUtils.toJsonString(respVO);
        for (String password : Arrays.asList("collect-pwd", "query-pwd")) {
            assertFalse(json.contains(password), password);
        }
        assertTrue(respVO.getCollect().getHasPassword());
        assertEquals(URL, respVO.getWebhooks().get(0).getUrl());
        assertEquals("secret-1234", respVO.getWebhooks().get(0).getSecret());
        assertEquals("POST", respVO.getWebhooks().get(0).getMethod());
        assertTrue(respVO.getSyncApi().getEnabled());
        assertEquals("sync-key-5678", respVO.getSyncApi().getApiKey());
        assertTrue(respVO.getReportShare().getEnabled());
        assertEquals("report-pwd-9", respVO.getReportShare().getPassword());
        assertTrue(respVO.getShareQueries().get(0).getHasPassword());

        // mock 数据：只读协作者
        permissionMapper.insert(new SurveyPermissionDO().setSurveyId(settingSurvey.getId()).setUserId(OTHER_USER_ID)
                .setLevel(SurveyPermissionLevelEnum.READ.getLevel()));

        // 调用
        respVO = surveyService.getSurveySetting(settingSurvey.getId(), OTHER_USER_ID);
        // 断言：不返回推送、公开查询、数据同步 API 与公开统计报表，也不包含任何地址与密钥
        String readJson = JsonUtils.toJsonString(respVO);
        for (String secret : Arrays.asList("collect-pwd", URL, "secret-1234", "query-pwd", "sync-key-5678", "report-pwd-9")) {
            assertFalse(readJson.contains(secret), secret);
        }
        assertNull(respVO.getReportShare());
        assertNull(respVO.getWebhooks());
        assertNull(respVO.getShareQueries());
        assertNull(respVO.getSyncApi());
        assertEquals(SurveyPermissionLevelEnum.READ.getLevel(), respVO.getPermissionLevel());
        assertTrue(respVO.getCollect().getHasPassword());
    }

    @Test
    public void testExportSurvey_thenImport() {
        // mock 数据
        SurveyDO survey = buildSurvey().setDescription("用时约 3 分钟")
                .setCollect(new SurveyDO.Collect().setPassword("pwd-secret"))
                .setWebhooks(Collections.singletonList(new SurveyDO.Webhook().setId("w_1").setSecret("hook-secret")));
        Long id = createSurvey(survey);
        Long groupId = createGroup("公共分组");

        // 调用：导出
        String json = JsonUtils.toJsonString(surveyService.exportSurvey(id, OWNER_ID));
        // 断言：只包含格式、标题、简介与内容
        JsonNode node = JsonUtils.parseTree(json);
        List<String> fieldNames = new ArrayList<>();
        node.fieldNames().forEachRemaining(fieldNames::add);
        assertEquals(asSet("format", "formatVersion", "title", "description", "content"), asSet(fieldNames.toArray()));
        assertEquals("yudao-survey", node.get("format").asText());
        assertEquals(3, node.get("formatVersion").asInt());

        // 调用：导入
        Long newId = surveyService.importSurvey(json, groupId, OTHER_USER_ID);
        // 断言：标题、简介与内容保留，分组使用传入值，归导入人所有
        SurveyDO newSurvey = surveyMapper.selectById(newId);
        assertEquals("满意度调查", newSurvey.getTitle());
        assertEquals("用时约 3 分钟", newSurvey.getDescription());
        assertEquals(groupId, newSurvey.getGroupId());
        assertEquals(OTHER_USER_ID, newSurvey.getOwnerId());
        assertEquals(survey.getContent(), newSurvey.getContent());
        // 断言：不带出密码与推送
        assertNull(newSurvey.getCollect().getPassword());
        assertTrue(newSurvey.getWebhooks().isEmpty());
    }

    @Test
    public void testImportSurvey_invalid() {
        // 调用，并断言异常
        assertImportFail("not json", "不是有效的问卷 JSON");
        assertImportFail("", "不是有效的问卷 JSON");
        assertImportFail("{\"format\":\"other\",\"formatVersion\":3}", "不是有效的问卷 JSON");
        assertImportFail("{\"format\":\"yudao-survey\",\"formatVersion\":2}", "不支持该格式版本");
        // 断言：没有新建问卷
        assertEquals(0, surveyMapper.selectCount());
    }

    @Test
    public void testParseQuestionExcel_template() {
        // mock 数据
        Long id = createSurvey(buildSurvey());

        // 调用：直接导入模板的示例数据
        SurveyQuestionImportRespVO respVO = surveyService.parseQuestionExcel(id,
                surveyService.getQuestionImportTemplateList(), OWNER_ID);
        // 断言
        assertTrue(respVO.getErrors().isEmpty());
        assertEquals(Arrays.asList("radio", "scale", "matrix_radio", "input_textarea"),
                convertList(respVO.getQuestions(), SurveyQuestion::getType));
        SurveyQuestion radio = respVO.getQuestions().get(0);
        assertEquals(4, radio.getOptions().size());
        assertTrue(radio.getRequired());
        assertEquals(2, respVO.getQuestions().get(2).getRows().size());
        verify(permissionService).validateSurveyWritable(id, OWNER_ID);
        // 断言：没有新建问卷
        assertEquals(1, surveyMapper.selectCount());
    }

    @Test
    public void testParseQuestionExcel_rowErrors() {
        // mock 数据
        Long id = createSurvey(buildSurvey());
        // 准备参数：第 2 行正确，第 3 行题型不存在，第 4 行必填有误，第 5 行最小值不是数字，第 6 行题型不支持导入
        List<SurveyQuestionImportExcelVO> list = Arrays.asList(
                new SurveyQuestionImportExcelVO().setTypeName("单行文本").setTitle("姓名"),
                new SurveyQuestionImportExcelVO().setTypeName("不存在").setTitle("标题"),
                new SurveyQuestionImportExcelVO().setTypeName("单行文本").setTitle("标题").setRequired("必填"),
                new SurveyQuestionImportExcelVO().setTypeName("量表").setTitle("标题").setMin("一"),
                new SurveyQuestionImportExcelVO().setTypeName(SurveyQuestionTypeEnum.BOOKING.getName()).setTitle("标题"));

        // 调用
        SurveyQuestionImportRespVO respVO = surveyService.parseQuestionExcel(id, list, OWNER_ID);
        // 断言
        assertEquals(1, respVO.getQuestions().size());
        assertEquals("3:题型不支持：不存在;4:是否必填只能为「是」或「否」;5:最小值必须是数字;6:题型不支持",
                StrUtil.join(";", convertList(respVO.getErrors(), error -> error.getRow() + ":" + error.getMessage())));
    }

    @Test
    public void testParseQuestionExcel_number() {
        // mock 数据
        Long id = createSurvey(buildSurvey());
        // 准备参数：普通十进制数字，首尾可以有空格
        SurveyQuestionImportExcelVO valid = new SurveyQuestionImportExcelVO().setTypeName("数字").setTitle("体温")
                .setMin(" -1.5 ").setMax("42");
        // 准备参数：十六进制、带类型后缀、科学计数法
        List<SurveyQuestionImportExcelVO> list = new ArrayList<>(Collections.singletonList(valid));
        for (String text : Arrays.asList("0x10", "10L", "1.5D", "1e999999999")) {
            list.add(new SurveyQuestionImportExcelVO().setTypeName("数字").setTitle("体温").setMax(text));
        }

        // 调用
        SurveyQuestionImportRespVO respVO = surveyService.parseQuestionExcel(id, list, OWNER_ID);
        // 断言：不合法的数字记录为行错误，不影响其它行
        assertEquals(1, respVO.getQuestions().size());
        assertEquals(new BigDecimal("-1.5"), respVO.getQuestions().get(0).getProps().get("min"));
        assertEquals(new BigDecimal("42"), respVO.getQuestions().get(0).getProps().get("max"));
        assertEquals(Arrays.asList(3, 4, 5, 6), convertList(respVO.getErrors(), SurveyQuestionImportRespVO.RowError::getRow));
        respVO.getErrors().forEach(error -> assertEquals("最大值必须是数字", error.getMessage()));
    }

    @Test
    public void testParseQuestionExcel_empty() {
        // mock 数据
        Long id = createSurvey(buildSurvey());

        // 调用，并断言异常
        assertServiceException(() -> surveyService.parseQuestionExcel(id, Collections.emptyList(), OWNER_ID),
                IMPORT_FILE_INVALID, "没有可导入的题目");
    }

    @Test
    public void testGenerateByAi_success() {
        // 准备参数
        SurveyAiGenerateReqVO reqVO = buildAiReqVO().setScene("满意度").setQuestionCount(2);
        // mock 方法
        mockAiConfig();
        // mock 方法：模型将 JSON 放进代码块，且标题带有脚本
        mockResult("```json\n{\"questions\":[{\"title\":\" 性别<script>alert(1)</script> \",\"type\":\"radio\",\"required\":true,"
                + "\"options\":[\"男\",\"女\"]},{\"title\":\"建议\",\"type\":\"input_textarea\"}]}\n```");

        // 调用
        SurveyAiGenerateRespVO respVO = surveyService.generateByAi(reqVO, OWNER_ID);
        // 断言：一次调用即返回完整题目
        assertEquals(2, respVO.getQuestions().size());
        SurveyQuestion radio = respVO.getQuestions().get(0);
        assertEquals(SurveyQuestionTypeEnum.RADIO.getType(), radio.getType());
        assertFalse(radio.getTitle().contains("<script"));
        assertTrue(radio.getRequired());
        assertEquals(2, radio.getOptions().size());
        assertNotEquals(radio.getOptions().get(0).getKey(), radio.getOptions().get(1).getKey());
        // 断言：只调用一次模型，并带上场景与题数
        verify(aiClient).call(any(), any(),
                eq("用户需求：\n" + reqVO.getPrompt() + "\n使用场景：满意度\n题目数量：2 道"), any());
        // 断言：不落库
        assertEquals(0L, surveyMapper.selectCount());
    }

    @Test
    public void testGenerateByAi_onlyPrompt() {
        // 准备参数
        SurveyAiGenerateReqVO reqVO = buildAiReqVO();
        // mock 方法
        mockAiConfig();
        mockResult("{\"questions\":[{\"title\":\"建议\",\"type\":\"input_textarea\"}]}");

        // 调用
        SurveyAiGenerateRespVO respVO = surveyService.generateByAi(reqVO, OWNER_ID);
        // 断言：未填写的场景与题数不进入提示词
        assertEquals(1, respVO.getQuestions().size());
        verify(aiClient).call(any(), any(), eq("用户需求：\n" + reqVO.getPrompt()), any());
    }

    @Test
    public void testGenerateByAi_notWritable() {
        // mock 数据
        Long id = createSurvey(buildSurvey());
        // 准备参数
        SurveyAiGenerateReqVO reqVO = buildAiReqVO().setId(id);
        // mock 方法
        mockAiConfig();

        // 调用，并断言异常
        assertThrows(ServiceException.class, () -> surveyService.generateByAi(reqVO, OTHER_USER_ID));
        // 断言：不访问模型
        verifyNoInteractions(aiClient);
    }

    @Test
    public void testGenerateByAi_resultInvalid() {
        // mock 方法
        mockAiConfig();

        // 调用，并断言异常：不是 JSON、没有题目
        assertAiResultInvalid("抱歉，我无法完成");
        assertAiResultInvalid(null);
        assertAiResultInvalid("{\"questions\":[]}");
        assertAiResultInvalid("{\"questions\":[null]}");

        // 调用，并断言异常：题型不支持、缺少标题、选择题缺少选项
        assertAiResultInvalid("{\"questions\":[{\"title\":\"标题\",\"type\":\"unknown\"}]}");
        assertAiResultInvalid("{\"questions\":[{\"title\":\" \",\"type\":\"input_textarea\"}]}");
        assertAiResultInvalid("{\"questions\":[{\"title\":\"性别\",\"type\":\"radio\"}]}");

        // 调用，并断言异常：超过 30 道题
        assertAiResultInvalid("{\"questions\":["
                + StrUtil.repeatAndJoin("{\"title\":\"建议\",\"type\":\"input_textarea\"}", 31, ",") + "]}");
    }

    @Test
    public void testGenerateByAi_callFail() {
        // mock 方法
        mockAiConfig();
        when(aiClient.call(any(), any(), any(), any())).thenThrow(new IllegalStateException("连接超时"));

        // 调用，并断言异常
        assertServiceException(() -> surveyService.generateByAi(buildAiReqVO(), OWNER_ID), AI_CALL_FAIL);
    }

    @Test
    public void testGenerateByAi_notConfigured() {
        // mock 方法
        mockAiConfig();

        // 调用，并断言异常：缺少密钥
        surveyProperties.getAi().setApiKey("");
        assertServiceException(() -> surveyService.generateByAi(buildAiReqVO(), OWNER_ID), AI_CONFIG_INVALID);

        // 调用，并断言异常：未启用
        surveyProperties.getAi().setEnabled(false);
        assertServiceException(() -> surveyService.generateByAi(buildAiReqVO(), OWNER_ID), AI_DISABLED);
        // 断言：不访问模型
        verifyNoInteractions(aiClient);
    }

    @Test
    public void testGenerateByAi_reqInvalid() {
        // 调用，并断言：首次生成时，需求描述不能少于 10 个字符；调整现有题目时，不限制
        assertAiReqInvalid(buildAiReqVO().setPrompt("精简到 8 道题"), "需求描述长度不能少于 10 个字符");
        assertDoesNotThrow(() -> ValidationUtils.validate(buildAiReqVO().setPrompt("精简到 8 道题")
                .setCurrentQuestions(Collections.nCopies(30, buildAiQuestion()))));

        // 调用，并断言异常：现有题目超过 30 道、缺少题型、选项过长、内容过长
        assertAiReqInvalid(buildAiReqVO().setCurrentQuestions(Collections.nCopies(31, buildAiQuestion())),
                "现有题目不能超过 30 道");
        assertAiReqInvalid(buildAiReqVO().setCurrentQuestions(Collections.singletonList(buildAiQuestion().setType(null))),
                "题型不能为空");
        assertAiReqInvalid(buildAiReqVO().setCurrentQuestions(Collections.singletonList(buildAiQuestion()
                .setOptions(Collections.singletonList(StrUtil.repeat('男', 201))))), "选项长度不能超过 200 个字符");
        assertAiReqInvalid(buildAiReqVO().setCurrentQuestions(Collections.nCopies(30, buildAiQuestion()
                        .setTitle(StrUtil.repeat('题', 500)).setDescription(StrUtil.repeat('说', 500)))),
                "现有题目的内容过长，请精简后重试");

        // 调用，并断言异常：题型不存在
        assertThrows(ConstraintViolationException.class, () -> ValidationUtils.validate(buildAiReqVO()
                .setCurrentQuestions(Collections.singletonList(buildAiQuestion().setType("unknown")))));
    }

    @Test
    public void testGenerateByAiStream_success() {
        // mock 方法：先返回思考内容，再分段返回正文，中间夹有空消息
        mockAiConfig();
        mockStream(Flux.just(buildReasoningMessage("先确定"), buildReasoningMessage("目标人群"), new AssistantMessage(""),
                new AssistantMessage("```json\n{\"questions\":[{\"title\":\"建议<script>alert(1)</script>\","),
                new AssistantMessage("\"type\":\"input_textarea\"}]}\n```")));

        // 调用
        List<CommonResult<SurveyAiGenerateStreamRespVO>> results = generateByAiStream(buildAiReqVO());
        // 断言：思考内容与正文逐段返回，空消息被跳过
        assertEquals(5, results.size());
        assertEquals("先确定", results.get(0).getCheckedData().getReasoning());
        assertNull(results.get(0).getCheckedData().getDelta());
        assertEquals("目标人群", results.get(1).getCheckedData().getReasoning());
        assertEquals("\"type\":\"input_textarea\"}]}\n```", results.get(3).getCheckedData().getDelta());
        assertNull(results.get(3).getCheckedData().getReasoning());
        assertFalse(results.get(3).getCheckedData().getFinished());
        assertNull(results.get(3).getCheckedData().getQuestions());
        // 断言：最后一段为清洗后的完整题目
        SurveyAiGenerateStreamRespVO last = results.get(4).getCheckedData();
        assertTrue(last.getFinished());
        assertEquals(1, last.getQuestions().size());
        assertEquals(SurveyQuestionTypeEnum.INPUT_TEXTAREA.getType(), last.getQuestions().get(0).getType());
        assertFalse(last.getQuestions().get(0).getTitle().contains("<script"));
        // 断言：不落库
        assertEquals(0L, surveyMapper.selectCount());
    }

    @Test
    public void testGenerateByAiStream_currentQuestions() {
        // 准备参数：调整要求少于 10 个字符
        SurveyAiGenerateReqVO reqVO = buildAiReqVO().setPrompt("精简到 1 道题")
                .setCurrentQuestions(Arrays.asList(buildAiQuestion(), buildAiQuestion().setTitle("年龄")));
        // mock 方法
        mockAiConfig();
        mockStream(Flux.just(new AssistantMessage("{\"questions\":[{\"title\":\"建议\",\"type\":\"input_textarea\"}]}")));

        // 调用
        List<CommonResult<SurveyAiGenerateStreamRespVO>> results = generateByAiStream(reqVO);
        // 断言：返回调整后的题目
        assertEquals(1, results.get(1).getCheckedData().getQuestions().size());
        // 断言：使用调整的系统提示词，并带上现有题目
        verify(aiClient).stream(any(), eq(SurveyAiUtils.QUESTIONS_REVISE_SYSTEM_PROMPT), eq("现有题目 JSON：\n"
                + "[{\"type\":\"radio\",\"title\":\"性别\",\"required\":true,\"options\":[\"男\",\"女\"]},"
                + "{\"type\":\"radio\",\"title\":\"年龄\",\"required\":true,\"options\":[\"男\",\"女\"]}]"
                + "\n调整要求：\n精简到 1 道题"), any());
    }

    @Test
    public void testGenerateByAiStream_callFail() {
        // mock 方法：返回部分内容后中断
        mockAiConfig();
        mockStream(Flux.concat(Flux.just(new AssistantMessage("{\"questions\":[")),
                Flux.error(new IllegalStateException("连接中断"))));

        // 调用
        List<CommonResult<SurveyAiGenerateStreamRespVO>> results = generateByAiStream(buildAiReqVO());
        // 断言：已返回的内容保留，最后一段为错误结果
        assertEquals(2, results.size());
        assertEquals("{\"questions\":[", results.get(0).getCheckedData().getDelta());
        assertEquals(AI_CALL_FAIL.getCode(), results.get(1).getCode());

        // mock 方法：发起调用时失败
        when(aiClient.stream(any(), any(), any(), any())).thenThrow(new IllegalStateException("连接超时"));

        // 调用
        results = generateByAiStream(buildAiReqVO());
        // 断言
        assertEquals(1, results.size());
        assertEquals(AI_CALL_FAIL.getCode(), results.get(0).getCode());
        assertEquals(AI_CALL_FAIL.getMsg(), results.get(0).getMsg());
    }

    @Test
    public void testGenerateByAiStream_resultInvalid() {
        // mock 方法
        mockAiConfig();

        // 调用，并断言：没有内容、内容被截断、题目不合法，均以错误结果结束
        for (Flux<AssistantMessage> stream : Arrays.asList(Flux.<AssistantMessage>empty(),
                Flux.just(new AssistantMessage("{\"questions\":[{\"title\":\"建议\"")),
                Flux.just(new AssistantMessage("{\"questions\":[{\"title\":\"性别\",\"type\":\"radio\"}]}")))) {
            mockStream(stream);
            List<CommonResult<SurveyAiGenerateStreamRespVO>> results = generateByAiStream(buildAiReqVO());
            assertEquals(AI_RESULT_INVALID.getCode(), results.get(results.size() - 1).getCode());
        }
    }

    @Test
    public void testGenerateByAiStream_cancel() {
        // 准备参数
        AtomicBoolean cancelled = new AtomicBoolean();
        // mock 方法：返回一段后，一直不结束
        mockAiConfig();
        mockStream(Flux.concat(Flux.just(new AssistantMessage("{")), Flux.<AssistantMessage>never())
                .doOnCancel(() -> cancelled.set(true)));

        // 调用：收到第一段后取消订阅，即浏览器断开连接
        CommonResult<SurveyAiGenerateStreamRespVO> result = surveyService.generateByAiStream(buildAiReqVO(), OWNER_ID)
                .blockFirst(Duration.ofSeconds(5));
        // 断言：取消会传递给模型的流
        assertNotNull(result);
        assertEquals("{", result.getCheckedData().getDelta());
        assertTrue(cancelled.get());
    }

    @Test
    public void testGenerateByAiStream_notAllowed() {
        // mock 数据
        Long id = createSurvey(buildSurvey());
        // mock 方法
        mockAiConfig();

        // 调用，并断言异常：没有编辑权限，未订阅即抛出
        assertThrows(ServiceException.class, () -> surveyService.generateByAiStream(buildAiReqVO().setId(id), OTHER_USER_ID));

        // 调用，并断言异常：未启用
        surveyProperties.getAi().setEnabled(false);
        assertServiceException(() -> surveyService.generateByAiStream(buildAiReqVO(), OWNER_ID), AI_DISABLED);
        // 断言：不访问模型
        verifyNoInteractions(aiClient);
    }

    @Test
    public void testGenerateFormulaByAi_success() {
        // mock 数据
        Long id = createSurvey(buildSurvey());
        // 准备参数
        SurveyAiFormulaReqVO reqVO = buildAiFormulaReqVO(id);
        // mock 方法
        mockAiConfig();
        mockResult("{\"expression\":\"{q_1} * {q_2.r_1} + SUM({q_3.c_1})\"}");

        // 调用
        String expression = surveyService.generateFormulaByAi(reqVO, OWNER_ID).getExpression();
        // 断言
        assertEquals("{q_1} * {q_2.r_1} + SUM({q_3.c_1})", expression);
        verify(aiClient).call(any(), eq(SurveyAiUtils.FORMULA_SYSTEM_PROMPT), eq("可引用内容 JSON：\n"
                + "[{\"token\":\"{q_1}\",\"label\":\"单价\",\"list\":false},"
                + "{\"token\":\"{q_2.r_1}\",\"label\":\"数量\",\"list\":false},"
                + "{\"token\":\"{q_3.c_1}\",\"label\":\"运费\",\"list\":true}]"
                + "\n计算需求：\n单价乘以数量再加运费"), any());
    }

    @Test
    public void testGenerateFormulaByAi_resultInvalid() {
        // mock 数据
        Long id = createSurvey(buildSurvey());
        // mock 方法
        mockAiConfig();

        // 调用，并断言异常：引用不在可引用范围内
        mockResult("{\"expression\":\"{q_1} * {q_9}\"}");
        assertServiceException(() -> surveyService.generateFormulaByAi(buildAiFormulaReqVO(id), OWNER_ID), AI_RESULT_INVALID);

        // 调用，并断言异常：语法错误
        mockResult("{\"expression\":\"{q_1} * \"}");
        assertServiceException(() -> surveyService.generateFormulaByAi(buildAiFormulaReqVO(id), OWNER_ID), AI_RESULT_INVALID);
    }

    @Test
    public void testGenerateFormulaByAi_callFail() {
        // mock 数据
        Long id = createSurvey(buildSurvey());
        // mock 方法
        mockAiConfig();
        when(aiClient.call(any(), any(), any(), any())).thenThrow(new IllegalStateException("连接超时"));

        // 调用，并断言异常
        assertServiceException(() -> surveyService.generateFormulaByAi(buildAiFormulaReqVO(id), OWNER_ID), AI_CALL_FAIL);
    }

    @Test
    public void testGenerateFormulaByAi_notAllowed() {
        // mock 数据
        Long id = createSurvey(buildSurvey());
        // mock 方法
        mockAiConfig();

        // 调用，并断言异常：没有编辑权限
        assertThrows(ServiceException.class, () -> surveyService.generateFormulaByAi(buildAiFormulaReqVO(id), OTHER_USER_ID));
        // 断言：不访问模型
        verifyNoInteractions(aiClient);
    }

    @Test
    public void testGenerateFormulaByAi_reqInvalid() {
        // 调用，并断言异常：没有可引用的题目
        assertAiReqInvalid(buildAiFormulaReqVO(SURVEY_ID).setReferences(Collections.emptyList()), "可引用的题目不能为空");

        // 调用，并断言异常：引用标记缺少花括号、层级过多
        assertAiReqInvalid(buildAiFormulaReqVO(SURVEY_ID)
                .setReferences(Collections.singletonList(buildAiReference("q_1", "单价", false))), "引用标记格式不正确");
        assertAiReqInvalid(buildAiFormulaReqVO(SURVEY_ID)
                .setReferences(Collections.singletonList(buildAiReference("{q.a.b.c}", "单价", false))), "引用标记格式不正确");
    }

    private static void assertAiReqInvalid(Object reqVO, String message) {
        ConstraintViolationException exception = assertThrows(ConstraintViolationException.class,
                () -> ValidationUtils.validate(reqVO));
        assertEquals(Collections.singleton(message),
                convertSet(exception.getConstraintViolations(), ConstraintViolation::getMessage));
    }

    private Long createSurvey(SurveyDO survey) {
        surveyMapper.insert(survey);
        return survey.getId();
    }

    private Long createGroup(String name) {
        SurveyGroupDO group = new SurveyGroupDO().setParentId(SurveyGroupDO.PARENT_ID_ROOT).setName(name).setSort(0);
        groupMapper.insert(group);
        return group.getId();
    }

    private void createPermission(Long surveyId, SurveyPermissionLevelEnum level) {
        permissionMapper.insert(new SurveyPermissionDO().setSurveyId(surveyId).setUserId(OTHER_USER_ID)
                .setLevel(level.getLevel()));
    }

    private void assertGroupPage(Long userId, SurveyViewTypeEnum viewType, Long groupId, Long groupedId, Long ungroupedId) {
        assertEquals(Collections.singletonList(groupedId), convertList(surveyService.getSurveyPage(
                buildPageReqVO(viewType).setGroupId(groupId), userId).getList(), SurveyDO::getId));
        assertEquals(Collections.singletonList(ungroupedId), convertList(surveyService.getSurveyPage(
                buildPageReqVO(viewType).setGroupId(SurveyPageReqVO.GROUP_ID_UNGROUPED), userId).getList(), SurveyDO::getId));
    }

    private static List<SurveyDO.ShareQuery> buildShareQueries(boolean enabled) {
        return Collections.singletonList(new SurveyDO.ShareQuery().setQueryCode("queryCode").setEnabled(enabled));
    }

    private void createQuota(Long surveyId, SurveySlot slot) {
        optionQuotaMapper.insert(new SurveyOptionQuotaDO().setSurveyId(surveyId).setQuestionKey(slot.getQuestionKey())
                .setType(slot.getType()).setItemKey(slot.getItemKey()).setLimitCount(10).setUsedCount(3)
                .setFullStrategy(SurveyQuotaFullStrategyEnum.DISABLE_OPTION.getStrategy()));
    }

    private Long createPausedSurvey() {
        Long id = createSurvey(buildSurvey().setStatus(SurveyStatusEnum.PAUSED.getStatus()));
        surveyMapper.updateById(new SurveyDO().setId(id).setVersion(createVersion(id).getVersion()));
        return id;
    }

    private SurveyVersionDO createVersion(Long surveyId) {
        SurveyVersionDO version = new SurveyVersionDO().setSurveyId(surveyId).setVersion(1).setTitle("满意度调查")
                .setDescription("").setAnonymous(false).setContent(buildSchema());
        versionMapper.insert(version);
        return version;
    }

    private Long createSurveyWithRelations() {
        Long id = createSurvey(buildSurvey());
        createVersion(id);
        createQuota(id, SurveySlotKeyUtils.option("q_1", "o_yes"));
        permissionMapper.insert(new SurveyPermissionDO().setSurveyId(id).setUserId(OTHER_USER_ID)
                .setLevel(SurveyPermissionLevelEnum.WRITE.getLevel()));
        SurveyAnswerDO answer = buildAnswer(id, SurveyAnswerStatusEnum.VALID);
        answerMapper.insert(answer);
        respondentMapper.insert(new SurveyRespondentDO().setSurveyId(id)
                .setType(SurveyRespondentTypeEnum.INTERNAL.getType())
                .setSource(SurveyRespondentSourceEnum.AUTO.getSource()).setUserId(OTHER_USER_ID).setSubmitCount(1));
        webhookLogMapper.insert(new SurveyWebhookLogDO().setSurveyId(id).setWebhookId("w_1")
                .setPreset(SurveyWebhookPresetEnum.GENERIC.getPreset())
                .setEventType(SurveyWebhookEventEnum.ANSWER_SUBMIT.getType()).setAnswerId(answer.getId())
                .setRequestUrl("http://127.0.0.1/***").setRequestBody("{\"a\":1}")
                .setStatus(SurveyWebhookLogStatusEnum.FAILED.getStatus()).setSendCount(3));
        return id;
    }

    private void assertRelationCount(Long surveyId, long expected) {
        assertEquals(expected, versionMapper.selectCount(SurveyVersionDO::getSurveyId, surveyId));
        assertEquals(expected, optionQuotaMapper.selectCount(SurveyOptionQuotaDO::getSurveyId, surveyId));
        assertEquals(expected, permissionMapper.selectCount(SurveyPermissionDO::getSurveyId, surveyId));
        assertEquals(expected, answerMapper.selectCount(SurveyAnswerDO::getSurveyId, surveyId));
        assertEquals(expected, respondentMapper.selectCount(SurveyRespondentDO::getSurveyId, surveyId));
        assertEquals(expected, webhookLogMapper.selectCount(SurveyWebhookLogDO::getSurveyId, surveyId));
    }

    /**
     * 断言问卷已彻底删除：主档与关联数据均为逻辑删除；Mapper 查询会过滤逻辑删除的记录，因此直接统计表内行数
     */
    private void assertPermanentlyDeleted(Long surveyId) {
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM survey_survey WHERE id = ? AND deleted = 1", Long.class, surveyId));
        for (String table : Arrays.asList("survey_respondent", "survey_answer", "survey_webhook_log",
                "survey_option_quota", "survey_permission", "survey_version")) {
            assertEquals(1L, jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM " + table + " WHERE survey_id = ? AND deleted = 1", Long.class, surveyId), table);
        }
        assertRelationCount(surveyId, 0);
    }

    private List<Long> getRecycleIds(Long userId) {
        return getPageIds(userId, SurveyViewTypeEnum.RECYCLE);
    }

    private List<Long> getPageIds(Long userId, SurveyViewTypeEnum viewType) {
        PageResult<SurveyDO> pageResult = surveyService.getSurveyPage(buildPageReqVO(viewType), userId);
        assertEquals(pageResult.getList().size(), pageResult.getTotal());
        return convertList(pageResult.getList(), SurveyDO::getId);
    }

    private static SurveyPageReqVO buildPageReqVO(SurveyViewTypeEnum viewType) {
        return new SurveyPageReqVO().setViewType(viewType.getType());
    }

    private static SurveyUpdateReqVO buildUpdateReqVO(Long id) {
        return new SurveyUpdateReqVO().setId(id).setTitle("满意度调查").setDescription("").setAnonymous(false);
    }

    private SurveyVersionDO getVersion(Long surveyId, Integer version) {
        return versionMapper.selectOne(SurveyVersionDO::getSurveyId, surveyId, SurveyVersionDO::getVersion, version);
    }

    /**
     * 按版本号从 1 开始写入历史版本
     */
    private void createVersions(SurveySchema... schemas) {
        for (int i = 0; i < schemas.length; i++) {
            versionMapper.insert(new SurveyVersionDO().setSurveyId(SURVEY_ID).setVersion(i + 1).setTitle("满意度调查")
                    .setDescription("").setAnonymous(false).setContent(schemas[i]));
        }
    }

    private void assertItem(SurveyDO survey, String code, String target, String message) {
        List<SurveyPublishCheckRespVO> items = surveyService.checkSurvey(survey);
        assertEquals(1, items.size(), items::toString);
        assertEquals(code, items.get(0).getCode());
        assertEquals(target, items.get(0).getTarget());
        assertEquals(message, items.get(0).getMessage());
    }

    private Long createSensitiveWord(String word, CommonStatusEnum status) {
        return sensitiveWordService.createSensitiveWord(buildSensitiveWordReqVO(word, status));
    }

    private static SurveySensitiveWordSaveReqVO buildSensitiveWordReqVO(String word, CommonStatusEnum status) {
        return new SurveySensitiveWordSaveReqVO().setWord(word).setStatus(status.getStatus());
    }

    private static SurveyDO buildCheckSurvey() {
        return buildSurvey().setId(SURVEY_ID).setAccessMode(SurveyAccessModeEnum.PUBLIC.getMode())
                .setAnonymous(false).setContent(buildSchema());
    }

    private static SurveyDO.ShareQuery buildShareQuery(String conditionKey) {
        return new SurveyDO.ShareQuery().setQueryCode("queryCode").setName("结果查询").setEnabled(true)
                .setConditionKeys(Collections.singletonList(conditionKey));
    }

    private void createExternalRespondent(Long surveyId, SurveyRespondentSourceEnum source, String extKey) {
        respondentMapper.insert(new SurveyRespondentDO().setSurveyId(surveyId).setSource(source.getSource())
                .setType(SurveyRespondentTypeEnum.EXTERNAL.getType()).setExtKey(extKey).setSubmitCount(0));
    }

    private void createInternalRespondent(Long surveyId, SurveyRespondentSourceEnum source, Long userId) {
        respondentMapper.insert(new SurveyRespondentDO().setSurveyId(surveyId).setSource(source.getSource())
                .setType(SurveyRespondentTypeEnum.INTERNAL.getType()).setUserId(userId).setSubmitCount(0));
    }

    private void createSettingSurvey() {
        settingSurvey = SurveySubmitTestData.buildSurvey(new SurveyDO.Collect()).setAnswerCount(5);
        surveyMapper.insert(settingSurvey);
        versionMapper.insert(SurveySubmitTestData.buildVersion(settingSurvey));
    }

    private SurveyDO getSurvey() {
        return surveyMapper.selectById(settingSurvey.getId());
    }

    /**
     * 断言云端暂存与自动回填的开关，保存与查询结果一致
     */
    private void assertDraftSetting(boolean tempSaveEnabled, boolean fillLastAnswer) {
        SurveyDO.Collect dbCollect = getSurvey().getCollect();
        assertEquals(tempSaveEnabled, dbCollect.getTempSaveEnabled());
        assertEquals(fillLastAnswer, dbCollect.getFillLastAnswer());
        SurveySettingRespVO.Collect collect = surveyService.getSurveySetting(settingSurvey.getId(), OWNER_ID).getCollect();
        assertEquals(tempSaveEnabled, collect.getTempSaveEnabled());
        assertEquals(fillLastAnswer, collect.getFillLastAnswer());
    }

    private void updateMaxAnswerCount(Integer maxAnswerCount) {
        surveyMapper.updateById(new SurveyDO().setId(settingSurvey.getId()).setMaxAnswerCount(maxAnswerCount));
    }

    /**
     * 改为尚未发布、没有答卷；线上版本需要显式置空
     */
    private void updateDraft() {
        surveyMapper.update(new LambdaUpdateWrapper<SurveyDO>()
                .set(SurveyDO::getStatus, SurveyStatusEnum.DRAFT.getStatus()).set(SurveyDO::getVersion, null)
                .set(SurveyDO::getAnswerCount, 0).eq(SurveyDO::getId, settingSurvey.getId()));
    }

    private void updateShareQueries(SurveyDO.ShareQuery... shareQueries) {
        surveyMapper.updateById(new SurveyDO().setId(settingSurvey.getId()).setShareQueries(Arrays.asList(shareQueries)));
    }

    /**
     * 将问卷改为匿名，并写入已有的公开查询
     */
    private void updateAnonymousSurvey(SurveyDO.ShareQuery... shareQueries) {
        surveyMapper.updateById(new SurveyDO().setId(settingSurvey.getId()).setAnonymous(true));
        updateShareQueries(shareQueries);
    }

    private SurveySettingUpdateCollectReqVO buildCollectReqVO() {
        return buildCollectReqVO(new SurveyDO.Collect());
    }

    private SurveySettingUpdateCollectReqVO buildCollectReqVO(SurveyResultTypeEnum resultType) {
        return buildCollectReqVO(new SurveyDO.Collect().setResultType(resultType.getType()));
    }

    private SurveySettingUpdateCollectReqVO buildCollectReqVO(SurveyDO.Collect collect) {
        return new SurveySettingUpdateCollectReqVO().setSurveyId(settingSurvey.getId())
                .setAccessMode(SurveyAccessModeEnum.PUBLIC.getMode())
                .setCollect(toBean(collect, SurveySettingUpdateCollectReqVO.Collect.class));
    }

    /**
     * 打开收集设置，并用查询结果构建提交
     */
    private SurveySettingUpdateCollectReqVO loadCollectReqVO() {
        SurveySettingRespVO respVO = surveyService.getSurveySetting(settingSurvey.getId(), OWNER_ID);
        return new SurveySettingUpdateCollectReqVO().setSurveyId(respVO.getSurveyId())
                .setAccessMode(respVO.getAccessMode()).setMaxAnswerCount(respVO.getMaxAnswerCount())
                .setCollect(toBean(respVO.getCollect(), SurveySettingUpdateCollectReqVO.Collect.class));
    }

    private SurveySettingUpdateChannelsReqVO buildChannelsReqVO(String code, String name) {
        return new SurveySettingUpdateChannelsReqVO().setSurveyId(settingSurvey.getId()).setChannels(
                Collections.singletonList(new SurveySettingUpdateChannelsReqVO.Channel().setCode(code).setName(name)));
    }

    private SurveySettingUpdateWebhooksReqVO buildWebhooksReqVO(SurveySettingUpdateWebhooksReqVO.Webhook... items) {
        return new SurveySettingUpdateWebhooksReqVO().setSurveyId(settingSurvey.getId()).setWebhooks(Arrays.asList(items));
    }

    private static SurveySettingUpdateWebhooksReqVO.Webhook buildWebhookItem() {
        return new SurveySettingUpdateWebhooksReqVO.Webhook().setName("推送").setEnabled(true)
                .setPreset(SurveyWebhookPresetEnum.GENERIC.getPreset())
                .setEvents(Collections.singletonList(SurveyWebhookEventEnum.ANSWER_SUBMIT.getType())).setUrl(URL);
    }

    private SurveySettingUpdateShareQueriesReqVO buildShareQueriesReqVO(
            SurveySettingUpdateShareQueriesReqVO.ShareQuery... items) {
        return new SurveySettingUpdateShareQueriesReqVO().setSurveyId(settingSurvey.getId())
                .setShareQueries(Arrays.asList(items));
    }

    private static SurveyDO.ShareQuery buildAnonymousQuery(String queryCode, boolean enabled) {
        return buildShareQuery(queryCode, queryCode, "q_removed", 1).setEnabled(enabled)
                .setPassword("123456").setFields(Collections.emptyMap());
    }

    /**
     * 构建提交项；名称与原值不同，用于确认匿名问卷沿用原配置
     */
    private static SurveySettingUpdateShareQueriesReqVO.ShareQuery buildAnonymousQueryItem(String queryCode,
                                                                                           boolean enabled) {
        return toShareQueryItem(buildAnonymousQuery(queryCode, enabled)).setName("查询");
    }

    private static SurveyDO.ShareQuery buildShareQuery(String queryCode, String name, String conditionKey,
                                                       Integer permission) {
        return new SurveyDO.ShareQuery().setQueryCode(queryCode).setName(name).setEnabled(true)
                .setConditionKeys(Collections.singletonList(conditionKey))
                .setFields(Collections.singletonMap(conditionKey, permission)).setAllowUpdate(false);
    }

    /**
     * 构建提交项；密码不回显，因此不带上
     */
    private static SurveySettingUpdateShareQueriesReqVO.ShareQuery toShareQueryItem(SurveyDO.ShareQuery shareQuery) {
        return toBean(shareQuery, SurveySettingUpdateShareQueriesReqVO.ShareQuery.class).setPassword(null);
    }

    private void assertImportFail(String json, String reason) {
        assertServiceException(() -> surveyService.importSurvey(json, null, OWNER_ID), IMPORT_FILE_INVALID, reason);
    }

    /**
     * 启用 AI 生题；配置为单例，每次都重设
     */
    private void mockAiConfig() {
        surveyProperties.getAi().setEnabled(true).setBaseUrl("http://127.0.0.1/v1").setApiKey("test").setModel("test");
    }

    private void mockResult(String text) {
        when(aiClient.call(any(), any(), any(), any())).thenReturn(text);
    }

    private void assertAiResultInvalid(String text) {
        mockResult(text);
        assertServiceException(() -> surveyService.generateByAi(buildAiReqVO(), OWNER_ID), AI_RESULT_INVALID);
    }

    private static SurveyAiGenerateReqVO buildAiReqVO() {
        return new SurveyAiGenerateReqVO().setPrompt("为餐饮门店设计一份顾客满意度问卷");
    }

    private static SurveyAiGenerateReqVO.Question buildAiQuestion() {
        return new SurveyAiGenerateReqVO.Question().setType(SurveyQuestionTypeEnum.RADIO.getType()).setTitle("性别")
                .setRequired(true).setOptions(Arrays.asList("男", "女"));
    }

    private void mockStream(Flux<AssistantMessage> stream) {
        when(aiClient.stream(any(), any(), any(), any())).thenReturn(stream);
    }

    private List<CommonResult<SurveyAiGenerateStreamRespVO>> generateByAiStream(SurveyAiGenerateReqVO reqVO) {
        return surveyService.generateByAiStream(reqVO, OWNER_ID).collectList().block(Duration.ofSeconds(5));
    }

    private static AssistantMessage buildReasoningMessage(String reasoning) {
        return AssistantMessage.builder().content("").reasoning(ReasoningPart.of(reasoning)).build();
    }

    private static SurveyAiFormulaReqVO buildAiFormulaReqVO(Long surveyId) {
        return new SurveyAiFormulaReqVO().setSurveyId(surveyId).setPrompt("单价乘以数量再加运费").setReferences(Arrays.asList(
                buildAiReference("{q_1}", "单价", false), buildAiReference("{q_2.r_1}", "数量", false),
                buildAiReference("{q_3.c_1}", "运费", true)));
    }

    private static SurveyAiFormulaReqVO.Reference buildAiReference(String token, String label, Boolean list) {
        return new SurveyAiFormulaReqVO.Reference().setToken(token).setLabel(label).setList(list);
    }

}
