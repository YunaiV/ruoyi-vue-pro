package cn.iocoder.yudao.module.survey.service.open;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.biz.system.tenant.TenantCommonApi;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.framework.web.config.WebProperties;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyFormQuotaRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyFormRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyPublicGateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyPublicQueryAnswerDetailRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyPublicQueryAnswerReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyPublicQueryAnswerRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyPublicQueryReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyPublicQueryRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyPublicQueryUpdateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyPublicRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyPublicSubmitReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyPublicUploadReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.my.SurveyMyAnswerDetailRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.my.SurveyMyRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.my.SurveyMySubmitReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.my.SurveyMyUploadReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyOptionQuotaDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyTargetDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyVersionDO;
import cn.iocoder.yudao.module.survey.dal.mysql.answer.SurveyAnswerMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyOptionQuotaMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyTargetMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyVersionMapper;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyIpLimitRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.open.SurveyPublicFailRedisDAO;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.open.SurveyPublicStateEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyTargetScopeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyTargetSourceEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyTargetTypeEnum;
import cn.iocoder.yudao.module.survey.framework.ai.core.SurveyAiClient;
import cn.iocoder.yudao.module.survey.framework.config.SurveyProperties;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlotKeyUtils;
import cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerServiceImpl;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveySubmitReqBO;
import cn.iocoder.yudao.module.survey.service.group.SurveyGroupService;
import cn.iocoder.yudao.module.survey.service.statistics.SurveyStatisticsService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyOptionQuotaServiceImpl;
import cn.iocoder.yudao.module.survey.service.survey.SurveyPermissionService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyServiceImpl;
import cn.iocoder.yudao.module.survey.service.survey.SurveyTargetService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyTestData;
import cn.iocoder.yudao.module.survey.service.survey.SurveyVersionService;
import cn.iocoder.yudao.module.survey.service.template.SurveyTemplateService;
import cn.iocoder.yudao.module.survey.service.webhook.SurveyWebhookLogService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.mail.MailSendApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.survey.service.answer.SurveySubmitTestData.*;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.OTHER_TENANT_ID;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.TENANT_ID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link SurveyPublicServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({SurveyPublicServiceImpl.class, SurveyServiceImpl.class, SurveyAnswerServiceImpl.class,
        SurveyOptionQuotaServiceImpl.class, SurveyPublicFailRedisDAO.class, SurveyIpLimitRedisDAO.class,
        SurveyProperties.class, SurveyTestData.TenantConfiguration.class})
@ImportAutoConfiguration(MybatisPlusJoinAutoConfiguration.class) // 基类未引入，连表查询按返回类型映射时需要
@MockitoBean(types = {SurveyPermissionService.class, SurveyWebhookLogService.class, SurveyStatisticsService.class,
        SurveyGroupService.class, SurveyTemplateService.class, SurveyAiClient.class, AdminUserApi.class,
        DeptApi.class, FileApi.class, MailSendApi.class, WebProperties.class})
@TestPropertySource(properties = "spring.servlet.multipart.max-file-size=16MB")
public class SurveyPublicServiceImplTest extends BaseDbAndRedisUnitTest {

    private static final Long USER_ID = 200L;
    /**
     * 历史版本号
     */
    private static final Integer OLD_VERSION = 999;

    @Resource
    private SurveyPublicServiceImpl publicService;
    @MockitoSpyBean
    private SurveyAnswerServiceImpl answerService;

    @Resource
    private SurveyMapper surveyMapper;
    @Resource
    private SurveyVersionMapper versionMapper;
    @Resource
    private SurveyTargetMapper targetMapper;
    @Resource
    private SurveyAnswerMapper answerMapper;
    @Resource
    private SurveyOptionQuotaMapper optionQuotaMapper;

    @MockitoBean
    private SurveyVersionService versionService;
    @MockitoBean
    private SurveyTargetService targetService;
    @MockitoBean
    private TenantCommonApi tenantCommonApi;
    @MockitoBean
    private CaptchaService captchaService;

    /**
     * 查询线上版本时的租户编号
     */
    private final AtomicReference<Long> tenantId = new AtomicReference<>();
    private final String ip = randomIp();

    /**
     * 公开查询所在的问卷、名额与答卷；由 {@link #createPublicQuery()} 准备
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
        // 提交答卷、上传附件由 SurveyAnswerServiceImplTest 单独验证
        doReturn(null).when(answerService).submit(any());
        doReturn(null).when(answerService).uploadFile(any(), any(), any(), any());
    }

    @AfterEach
    public void tearDown() {
        TenantContextHolder.clear();
    }

    // ========== 公开填答 ==========

    @Test
    public void testGetSurvey_success() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));

        // 调用：请求没有租户上下文
        SurveyPublicRespVO respVO = publicService.getSurvey(survey.getCode());
        // 断言
        assertEquals(SurveyPublicStateEnum.OPEN.getState(), respVO.getState());
        assertEquals(SurveyAccessModeEnum.PUBLIC.getMode(), respVO.getAccessMode());
        assertNull(respVO.getSurveyId());
        assertEquals(OTHER_TENANT_ID, tenantId.get());
        assertNull(TenantContextHolder.getTenantId());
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
        assertServiceException(() -> publicService.getSurvey("notExists"), PUBLIC_CODE_INVALID);
        assertServiceException(() -> publicService.getSurvey(draft.getCode()), PUBLIC_CODE_INVALID);
        assertServiceException(() -> publicService.getSurvey(deleted.getCode()), PUBLIC_CODE_INVALID);
        assertServiceException(() -> publicService.getSurvey(recycled.getCode()), PUBLIC_CODE_INVALID);

        // mock 数据：租户停用
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        doThrow(new ServiceException(1, "租户已停用")).when(tenantCommonApi).validateTenant(eq(OTHER_TENANT_ID));

        // 调用，并断言异常
        assertServiceException(() -> publicService.getSurvey(survey.getCode()), PUBLIC_CODE_INVALID);
    }

    @Test
    public void testGetSurvey_internal() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect())
                .setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode()));

        // 调用
        SurveyPublicRespVO respVO = publicService.getSurvey(survey.getCode());
        // 断言
        assertEquals(SurveyPublicStateEnum.NEED_LOGIN.getState(), respVO.getState());
        assertEquals(survey.getId(), respVO.getSurveyId());

        // 调用，并断言异常：不能绕过登录
        assertServiceException(() -> publicService.getForm(buildGateReqVO(survey), ip), PUBLIC_CODE_INVALID);
    }

    @Test
    public void testGetForm_password() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()
                .setPassword("123456"))
                .setAccessMode(SurveyAccessModeEnum.PASSWORD.getMode()));
        SurveyPublicGateReqVO reqVO = buildGateReqVO(survey);

        // 调用，并断言异常
        reqVO.setPassword("000000");
        assertServiceException(() -> publicService.getForm(reqVO, ip), PUBLIC_PASSWORD_ERROR);

        // 调用：密码正确
        reqVO.setPassword("123456");
        SurveyFormRespVO respVO = publicService.getForm(reqVO, ip);
        // 断言：不含计分规则
        assertNull(respVO.getSchema().getEvaluation());
        assertEquals(VERSION, respVO.getVersion());
        assertEquals(10, respVO.getMaxUploadMb());

        // 调用，并断言异常：连续错误后锁定，此时正确的密码也不放行
        reqVO.setPassword("000000");
        for (int i = 0; i < 9; i++) {
            assertServiceException(() -> publicService.getForm(reqVO, ip), PUBLIC_PASSWORD_ERROR);
        }
        reqVO.setPassword("123456");
        assertServiceException(() -> publicService.getForm(reqVO, ip), PUBLIC_RATE_LIMITED);
    }

    @Test
    public void testGetForm_whitelist() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect())
                .setAccessMode(SurveyAccessModeEnum.WHITELIST.getMode()).setPerTargetLimit(1));
        // mock 方法
        SurveyTargetDO target = new SurveyTargetDO().setId(1L).setExtName("张三").setSubmitCount(0)
                .setSource(SurveyTargetSourceEnum.ASSIGNED.getSource());
        when(targetService.getTargetByExtKey(eq(survey.getId()), eq("1001"))).thenReturn(target);
        when(targetService.getTargetByExtKey(eq(survey.getId()), eq("1002"))).thenReturn(
                new SurveyTargetDO().setId(2L).setSubmitCount(0).setSource(SurveyTargetSourceEnum.AUTO.getSource()));

        // 调用，并断言异常：未携带凭证、不在名单、已移出名单，提示相同
        for (String extKey : Arrays.asList(null, "1003", "1002")) {
            assertServiceException(() -> publicService.getForm(buildGateReqVO(survey).setExtKey(extKey), ip),
                    PUBLIC_IDENTITY_INVALID);
        }

        // 调用，并断言：手工填写凭证时去除首尾空格
        assertEquals(VERSION, publicService.getForm(buildGateReqVO(survey).setExtKey(" 1001 "), ip).getVersion());

        // 调用，并断言：专属链接中的凭证优先
        SurveyPublicGateReqVO linkReqVO = buildGateReqVO(survey).setExtKey("1003");
        linkReqVO.setK("1001");
        assertEquals(VERSION, publicService.getForm(linkReqVO, ip).getVersion());

        // 调用，并断言异常：已达限填次数
        target.setSubmitCount(1);
        assertServiceException(() -> publicService.getForm(linkReqVO, ip), PUBLIC_LIMIT_EXCEEDED);
    }

    @Test
    public void testUploadFile_version() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        // 准备参数
        SurveyPublicUploadReqVO reqVO = new SurveyPublicUploadReqVO();
        reqVO.setCode(survey.getCode());
        reqVO.setVersion(VERSION);
        reqVO.setQuestionKey("q_upload");

        // 调用
        publicService.uploadFile(reqVO, ip);
        // 断言：按打开表单时的版本校验附件
        verify(answerService).uploadFile(any(), eq(VERSION), eq("q_upload"), any());
    }

    @Test
    public void testSubmit() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setPassword("123456"))
                .setAccessMode(SurveyAccessModeEnum.PASSWORD.getMode()));
        // 准备参数
        SurveyPublicSubmitReqVO reqVO = new SurveyPublicSubmitReqVO();
        reqVO.setCode(survey.getCode());
        reqVO.setVersion(VERSION);
        reqVO.setClientAnswerId("client-1");
        reqVO.setPassword("000000");

        // 调用，并断言异常：打开表单后密码被修改
        assertServiceException(() -> publicService.submit(reqVO, ip, "agent"), PUBLIC_PASSWORD_CHANGED);
        verify(answerService, never()).submit(any());

        // 调用
        reqVO.setPassword("123456");
        publicService.submit(reqVO, ip, "agent");
        // 断言
        ArgumentCaptor<SurveySubmitReqBO> captor = ArgumentCaptor.forClass(SurveySubmitReqBO.class);
        verify(answerService).submit(captor.capture());
        assertEquals(survey.getId(), captor.getValue().getSurvey().getId());
        assertEquals("client-1", captor.getValue().getClientAnswerId());
        assertEquals(VERSION, captor.getValue().getVersion());
        assertEquals(ip, captor.getValue().getUserIp());
        assertNull(captor.getValue().getUserId());
    }

    @Test
    public void testSubmit_serviceException() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        // 准备参数
        SurveyPublicSubmitReqVO reqVO = new SurveyPublicSubmitReqVO();
        reqVO.setCode(survey.getCode());
        // mock 方法
        doThrow(exception(PUBLIC_LIMIT_EXCEEDED)).when(answerService).submit(any());

        // 调用，并断言异常：切换租户后保持原错误码
        assertServiceException(() -> publicService.submit(reqVO, ip, ""), PUBLIC_LIMIT_EXCEEDED);
    }

    @Test
    public void testValidateCaptcha() {
        // 准备参数
        ResponseModel fail = new ResponseModel();
        fail.setRepCode("6111");
        // mock 方法
        when(captchaService.verification(any())).thenReturn(fail, new ResponseModel());

        // 调用，并断言异常：没有完成验证
        assertServiceException(() -> publicService.validateCaptcha(""), PUBLIC_CAPTCHA_ERROR);
        verifyNoInteractions(captchaService);

        // 调用，并断言异常：验证不通过
        assertServiceException(() -> publicService.validateCaptcha("token"), PUBLIC_CAPTCHA_ERROR);

        // 调用：验证通过
        publicService.validateCaptcha("token");
        // 断言
        verify(captchaService, times(2)).verification(any());
    }

    // ========== 公开查询 ==========

    @Test
    public void testGetPublicQuery() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createPublicQuery();
        // mock 方法
        when(versionService.getPublishedTitle(any())).thenReturn("发布版标题");

        // 调用
        SurveyPublicQueryRespVO respVO = publicService.getPublicQuery(queryCode);
        // 断言
        assertEquals("发布版标题", respVO.getSurveyTitle());
        assertTrue(respVO.getHasPassword());
        assertTrue(respVO.getAllowUpdate());
        assertEquals(Collections.singletonList("q_name"),
                convertList(respVO.getConditions(), SurveyPublicQueryRespVO.Condition::getQuestionKey));
    }

    @Test
    public void testGetPublicQueryAnswerList_success() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createPublicQuery();

        // 调用
        List<SurveyPublicQueryAnswerRespVO> answerList = publicService.getPublicQueryAnswerList(buildQueryReqVO("芋艿"), ip);
        // 断言：只返回可见题目
        assertEquals(1, answerList.size());
        SurveyPublicQueryAnswerRespVO result = answerList.get(0);
        assertEquals(queryAnswer.getId(), result.getAnswerId());
        assertEquals(new HashSet<>(Arrays.asList("q_radio", "q_name")), result.getAnswers().keySet());
        assertEquals(Arrays.asList("q_radio", "q_name"), convertList(result.getSchema().getQuestions(), SurveyQuestion::getKey));
        assertNull(result.getSchema().getEvaluation());
        assertTrue(result.getSchema().getLogicRules().isEmpty());
    }

    @Test
    public void testGetPublicQueryAnswerList_updateForbidden() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createPublicQuery();
        // mock 数据：不允许自助修改
        updatePublicQuery(false, map2("q_name", 1, "q_radio", 2), "q_name");

        // 调用，并断言：不影响查看
        assertEquals(1, publicService.getPublicQueryAnswerList(buildQueryReqVO("芋艿"), ip).size());
    }

    @Test
    public void testGetPublicQueryAnswerList_anonymous() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createPublicQuery();
        // mock 数据
        TenantUtils.execute(TENANT_ID, () -> {
            answerMapper.updateById(new SurveyAnswerDO().setId(queryAnswer.getId()).setAnonymous(true));
        });

        // 调用，并断言：匿名答卷查不到
        assertTrue(publicService.getPublicQueryAnswerList(buildQueryReqVO("芋艿"), ip).isEmpty());
    }

    @Test
    public void testGetPublicQueryAnswerList_invalid() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createPublicQuery();
        // 调用，并断言异常：条件未填、查询码不存在
        assertServiceException(() -> publicService.getPublicQueryAnswerList(buildQueryReqVO(""), ip),
                PUBLIC_QUERY_CONDITION_REQUIRED);
        assertServiceException(() -> publicService.getPublicQueryAnswerList(
                buildQueryReqVO("芋艿").setQueryCode(querySurvey.getCode() + "_x"), ip), PUBLIC_QUERY_INVALID);
        assertServiceException(() -> publicService.getPublicQueryAnswerList(
                buildQueryReqVO("芋艿").setQueryCode("none_x"), ip), PUBLIC_QUERY_INVALID);

        // 调用，并断言：密码不正确与没有匹配的答卷一起计数
        assertTrue(publicService.getPublicQueryAnswerList(buildQueryReqVO("芋艿").setPassword("0"), ip)
                .isEmpty());
        for (int i = 0; i < 4; i++) {
            assertTrue(publicService.getPublicQueryAnswerList(buildQueryReqVO("芋"), ip).isEmpty());
        }

        // 调用，并断言异常：连续 5 次后锁定
        assertServiceException(() -> publicService.getPublicQueryAnswerList(buildQueryReqVO("芋艿"), ip), PUBLIC_RATE_LIMITED);

        // 调用，并断言：其它 IP 不受影响
        assertEquals(1, publicService.getPublicQueryAnswerList(buildQueryReqVO("芋艿"), randomIp()).size());
    }

    @Test
    public void testGetPublicQueryAnswerList_passwordErrorSameAsEmpty() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createPublicQuery();
        // 调用
        List<SurveyPublicQueryAnswerRespVO> passwordErrorList = publicService.getPublicQueryAnswerList(
                buildQueryReqVO("芋艿").setPassword("0"), ip);
        List<SurveyPublicQueryAnswerRespVO> emptyList = publicService.getPublicQueryAnswerList(buildQueryReqVO("芋"), ip);
        // 断言：都返回空列表
        assertEquals(Collections.emptyList(), passwordErrorList);
        assertEquals(Collections.emptyList(), emptyList);
    }

    @Test
    public void testGetPublicQueryAnswerList_versionSchema() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createPublicQuery();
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
        List<SurveyPublicQueryAnswerRespVO> answerList = publicService.getPublicQueryAnswerList(buildQueryReqVO("芋艿"), ip);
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
    public void testGetPublicQueryAnswerList_longText() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createPublicQuery();
        // mock 数据：目标答卷之后，还有超过一批的其它超长答案
        String name = StrUtil.repeat("A", 129);
        createAnswer(queryAnswer.getVersion(), "q_radio", choice("a"), "q_name", name);
        for (int i = 0; i < 101; i++) {
            createAnswer(queryAnswer.getVersion(), "q_radio", choice("a"), "q_name", name + i);
        }

        // 调用，并断言：完整原文命中
        List<SurveyPublicQueryAnswerRespVO> answerList = publicService.getPublicQueryAnswerList(
                buildQueryReqVO(name), randomIp());
        assertEquals(1, answerList.size());
        assertEquals(name, answerList.get(0).getAnswers().get("q_name"));

        // 调用，并断言：尾随空格、大小写不同、通配符均不命中
        for (String value : Arrays.asList(name + " ", name.toLowerCase(), name + "%")) {
            assertTrue(publicService.getPublicQueryAnswerList(buildQueryReqVO(value), randomIp()).isEmpty());
        }
    }

    @Test
    public void testGetPublicQueryAnswerList_multipleConditions() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createPublicQuery();
        // mock 数据：同名但选项不同
        createAnswer(queryAnswer.getVersion(), "q_radio", choice("a"), "q_name", "芋艿");
        updatePublicQuery(true, map2("q_name", 1, "q_radio", 2, "q_secret", 0), "q_name", "q_radio");

        // 调用
        List<SurveyPublicQueryAnswerRespVO> answerList = publicService.getPublicQueryAnswerList(
                buildQueryReqVO("芋艿").setConditions(map("q_name", "芋艿", "q_radio", "a")), ip);
        // 断言：同时满足全部条件
        assertEquals(1, answerList.size());
        assertTrue(JsonUtils.toJsonString(answerList.get(0).getAnswers().get("q_radio")).contains("\"a\""));
    }

    @Test
    public void testGetPublicQueryAnswerList_typeChanged() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createPublicQuery();
        // mock 方法（历史版本中为多选题）
        when(versionService.getSchema(any(), eq(OLD_VERSION))).thenAnswer(invocation -> {
            SurveySchema schema = buildSchema();
            getQuestion(schema, "q_radio").setType("checkbox");
            return schema;
        });
        // mock 数据：历史答卷同时选中甲、乙
        createAnswer(OLD_VERSION, "q_radio", Collections.singletonMap("keys", Arrays.asList("a", "b")),
                "q_name", "历史答卷");
        updatePublicQuery(true, map2("q_name", 1, "q_radio", 2, "q_secret", 0), "q_radio");

        // 调用
        List<SurveyPublicQueryAnswerRespVO> answerList = publicService.getPublicQueryAnswerList(
                buildQueryReqVO("").setConditions(map("q_radio", "b")), ip);
        // 断言：只命中单选答卷
        assertEquals(1, answerList.size());
        assertEquals("芋艿", answerList.get(0).getAnswers().get("q_name"));
    }

    @Test
    public void testGetPublicQueryAnswer_success() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createPublicQuery();

        // 调用
        SurveyPublicQueryAnswerDetailRespVO respVO = publicService.getPublicQueryAnswer(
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
    public void testGetPublicQueryAnswer_versionSchema() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createPublicQuery();
        // mock 方法（历史版本）
        when(versionService.getSchema(any(), eq(OLD_VERSION))).thenAnswer(invocation -> {
            SurveySchema schema = buildSchema();
            getQuestion(schema, "q_name").setTitle("旧标题");
            return schema;
        });
        // mock 数据：历史版本的答卷
        Long answerId = createAnswer(OLD_VERSION, "q_radio", choice("a"), "q_name", "芋艿");

        // 调用
        SurveyPublicQueryAnswerDetailRespVO respVO = publicService.getPublicQueryAnswer(buildAnswerReqVO(answerId), ip);
        // 断言：使用答卷所属版本
        assertEquals(answerId, respVO.getAnswerId());
        assertEquals("旧标题", getQuestion(respVO.getSchema(), "q_name").getTitle());
    }

    @Test
    public void testGetPublicQueryAnswer_notAllowed() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createPublicQuery();
        // mock 数据：不允许自助修改
        updatePublicQuery(false, map2("q_name", 1, "q_radio", 2), "q_name");

        // 调用，并断言异常
        assertServiceException(() -> publicService.getPublicQueryAnswer(buildAnswerReqVO(queryAnswer.getId()), ip),
                PUBLIC_QUERY_UPDATE_FORBIDDEN);
    }

    @Test
    public void testGetPublicQueryAnswer_notMatched() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createPublicQuery();
        // mock 数据：其它人的答卷
        Long otherId = createAnswer(queryAnswer.getVersion(), "q_radio", choice("b"), "q_name", "李四");

        // 调用，并断言异常：密码、条件、答卷编号任一不符，提示相同
        SurveyPublicQueryAnswerReqVO passwordReqVO = buildAnswerReqVO(queryAnswer.getId());
        passwordReqVO.setPassword("0");
        SurveyPublicQueryAnswerReqVO conditionReqVO = buildAnswerReqVO(queryAnswer.getId());
        conditionReqVO.setConditions(map("q_name", "芋"));
        for (SurveyPublicQueryAnswerReqVO reqVO : Arrays.asList(passwordReqVO, conditionReqVO,
                buildAnswerReqVO(otherId), buildAnswerReqVO(-1L), buildAnswerReqVO(-1L))) {
            assertServiceException(() -> publicService.getPublicQueryAnswer(reqVO, ip), ANSWER_NOT_EXISTS);
        }

        // 调用，并断言异常：连续 5 次后锁定，与列表查询一起计数
        assertServiceException(() -> publicService.getPublicQueryAnswer(buildAnswerReqVO(queryAnswer.getId()), ip),
                PUBLIC_RATE_LIMITED);
        assertServiceException(() -> publicService.getPublicQueryAnswerList(buildQueryReqVO("芋艿"), ip), PUBLIC_RATE_LIMITED);
    }

    @Test
    public void testUpdatePublicQueryAnswer_conditionReadonly() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createPublicQuery();
        // mock 数据：旧配置将条件题设为可修改
        updatePublicQuery(true, map2("q_name", 2, "q_radio", 2, "q_secret", 0), "q_name");

        // 调用，并断言：条件题按只读返回，其它题目的权限不变
        assertEquals(map2("q_name", 1, "q_radio", 2), publicService.getPublicQueryAnswer(
                buildAnswerReqVO(queryAnswer.getId()), ip).getFields());

        // 调用，并断言异常：条件题不能修改
        assertServiceException(() -> publicService.updatePublicQueryAnswer(buildUpdateReqVO("q_name", "李四"), ip),
                PUBLIC_QUERY_FIELD_FORBIDDEN);
        // 断言：答卷没有被修改
        assertAnswerNotUpdated();

        // 调用：修改其它题目
        publicService.updatePublicQueryAnswer(buildUpdateReqVO("q_radio", choice("a")), ip);
        // 断言：条件题的答案保留
        assertEquals("芋艿", getAnswer().getAnswers().get("q_name"));
        assertEquals(1, getUsedCount(quotaA));
    }

    @Test
    public void testUpdatePublicQueryAnswer_success() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createPublicQuery();

        // 调用
        publicService.updatePublicQueryAnswer(buildUpdateReqVO("q_radio", choice("a")), ip);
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
    public void testUpdatePublicQueryAnswer_notMatched() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createPublicQuery();
        // mock 数据：其它人的答卷
        Long otherId = createAnswer(queryAnswer.getVersion(), "q_radio", choice("b"), "q_name", "李四");

        // 调用，并断言异常：密码、条件、答卷编号任一不符，提示相同
        SurveyPublicQueryUpdateReqVO passwordReqVO = buildUpdateReqVO("q_radio", choice("a"));
        passwordReqVO.setPassword("0");
        assertUpdateNotExists(passwordReqVO);
        SurveyPublicQueryUpdateReqVO conditionReqVO = buildUpdateReqVO("q_radio", choice("a"));
        conditionReqVO.setConditions(map("q_name", "芋"));
        assertUpdateNotExists(conditionReqVO);
        SurveyPublicQueryUpdateReqVO otherReqVO = buildUpdateReqVO("q_radio", choice("a"));
        otherReqVO.setAnswerId(otherId);
        assertUpdateNotExists(otherReqVO);
        SurveyPublicQueryUpdateReqVO notExistsReqVO = buildUpdateReqVO("q_radio", choice("a"));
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
    public void testUpdatePublicQueryAnswer_attemptLocked() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createPublicQuery();
        // 准备参数：条件不匹配
        SurveyPublicQueryUpdateReqVO reqVO = buildUpdateReqVO("q_radio", choice("a"));
        reqVO.setConditions(map("q_name", "芋"));

        // 调用，并断言：查询与修改的失败一起计数
        for (int i = 0; i < 3; i++) {
            assertServiceException(() -> publicService.updatePublicQueryAnswer(reqVO, ip), ANSWER_NOT_EXISTS);
        }
        for (int i = 0; i < 2; i++) {
            assertTrue(publicService.getPublicQueryAnswerList(buildQueryReqVO("芋"), ip).isEmpty());
        }

        // 调用，并断言异常：连续 5 次后锁定
        assertServiceException(() -> publicService.updatePublicQueryAnswer(buildUpdateReqVO("q_radio", choice("a")), ip),
                PUBLIC_RATE_LIMITED);
    }

    @Test
    public void testUpdatePublicQueryAnswer_notAllowed() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createPublicQuery();
        // mock 数据：不允许自助修改
        updatePublicQuery(false, map2("q_name", 1, "q_radio", 2), "q_name");

        // 调用，并断言异常
        assertServiceException(() -> publicService.updatePublicQueryAnswer(buildUpdateReqVO("q_radio", choice("a")), ip),
                PUBLIC_QUERY_UPDATE_FORBIDDEN);
        // 断言：答卷没有被修改
        assertAnswerNotUpdated();
    }

    @Test
    public void testUpdatePublicQueryAnswer_forbidden() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createPublicQuery();
        // 调用，并断言异常：只读、不可见的题目
        assertServiceException(() -> publicService.updatePublicQueryAnswer(buildUpdateReqVO("q_name", "李四"), ip),
                PUBLIC_QUERY_FIELD_FORBIDDEN);
        assertServiceException(() -> publicService.updatePublicQueryAnswer(buildUpdateReqVO("q_secret", "1"), ip),
                PUBLIC_QUERY_FIELD_FORBIDDEN);

        // 调用，并断言异常：触发甄别
        assertServiceException(() -> publicService.updatePublicQueryAnswer(buildUpdateReqVO("q_radio", choice("c")), ip),
                PUBLIC_QUERY_VERSION_CHANGED);
        // 断言：答卷没有被修改
        assertAnswerNotUpdated();
    }

    @Test
    public void testUpdatePublicQueryAnswer_hideOtherAnswer() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createPublicQuery();
        // mock 数据：选甲后填写了补充说明，补充说明不可见
        TenantUtils.execute(TENANT_ID, () -> {
            answerMapper.updateById(new SurveyAnswerDO().setId(queryAnswer.getId())
                    .setAnswers(
                    map("q_radio", choice("a"), "q_name", "芋艿", "q_extra", "补充")));
        });

        // 调用，并断言异常：改选乙会隐藏并清空补充说明
        assertServiceException(() -> publicService.updatePublicQueryAnswer(buildUpdateReqVO("q_radio", choice("b")), ip),
                PUBLIC_QUERY_VERSION_CHANGED);
        // 断言：原有的补充说明保留
        assertEquals("补充", getAnswer().getAnswers().get("q_extra"));
    }

    @Test
    public void testUpdatePublicQueryAnswer_errorWithoutHiddenAnswer() {
        // mock 数据：已配置公开查询，并有 1 份可查询的答卷
        createPublicQuery();
        // mock 方法（标题引用了不可见题目）
        when(versionService.getSchema(any(), any())).thenAnswer(invocation -> {
            SurveySchema schema = buildSchema();
            getQuestion(schema, "q_radio").setTitle("请选择{{q_secret}}");
            return schema;
        });

        // 调用，并断言异常：选项不存在
        ServiceException exception = assertThrows(ServiceException.class, () -> publicService.updatePublicQueryAnswer(
                buildUpdateReqVO("q_radio", choice("not_exists")), ip));
        // 断言：提示中没有不可见题目的答案
        assertEquals(ANSWER_INVALID.getCode(), exception.getCode());
        assertFalse(exception.getMessage().contains("机密"));
        assertAnswerNotUpdated();
    }

    // ========== 内部填答 ==========

    @Test
    public void testGetMyTodoPage() {
        // 内部填答沿用登录用户的租户
        TenantContextHolder.setTenantId(TENANT_ID);
        // mock 数据：全员问卷
        SurveyDO all = createMySurvey(SurveyTargetScopeEnum.ALL, null);
        // mock 数据：指定成员且在名单中，临期
        SurveyDO specified = createMySurvey(SurveyTargetScopeEnum.SPECIFIED, LocalDateTime.now().plusDays(1));
        createTarget(specified, SurveyTargetSourceEnum.ASSIGNED, 0);
        // mock 数据：不在名单、已从名单移除、已达填写上限、已截止、已满额
        createMySurvey(SurveyTargetScopeEnum.SPECIFIED, null);
        createTarget(createMySurvey(SurveyTargetScopeEnum.SPECIFIED, null), SurveyTargetSourceEnum.AUTO, 0);
        createTarget(createMySurvey(SurveyTargetScopeEnum.ALL, null), SurveyTargetSourceEnum.AUTO, 1);
        createMySurvey(SurveyTargetScopeEnum.ALL, LocalDateTime.now().minusMinutes(1));
        SurveyDO full = createMySurvey(SurveyTargetScopeEnum.ALL, null);
        surveyMapper.updateById(new SurveyDO().setId(full.getId()).setMaxAnswerCount(5).setAnswerCount(5));
        // mock 数据：其它租户
        TenantContextHolder.setTenantId(OTHER_TENANT_ID);
        createMySurvey(SurveyTargetScopeEnum.ALL, null);
        TenantContextHolder.setTenantId(TENANT_ID);

        // 调用
        PageResult<SurveyMyRespVO> pageResult = publicService.getMyTodoPage(new PageParam(), USER_ID);
        // 断言：临期优先
        assertEquals(2, pageResult.getTotal());
        assertEquals(Arrays.asList(specified.getId(), all.getId()),
                convertList(pageResult.getList(), SurveyMyRespVO::getSurveyId));
    }

    @Test
    public void testGetMyDonePage() {
        // 内部填答沿用登录用户的租户
        TenantContextHolder.setTenantId(TENANT_ID);
        // mock 数据：实名与匿名各一份，另有一份未填
        SurveyDO named = createMySurvey(SurveyTargetScopeEnum.ALL, null);
        createTarget(named, SurveyTargetSourceEnum.AUTO, 1);
        SurveyDO anonymous = createMySurvey(SurveyTargetScopeEnum.ALL, null);
        surveyMapper.updateById(new SurveyDO().setId(anonymous.getId()).setAnonymous(true));
        createTarget(anonymous, SurveyTargetSourceEnum.AUTO, 1);
        createTarget(createMySurvey(SurveyTargetScopeEnum.ALL, null), SurveyTargetSourceEnum.ASSIGNED, 0);

        // 调用
        PageResult<SurveyMyRespVO> pageResult = publicService.getMyDonePage(new PageParam(), USER_ID);
        // 断言
        assertEquals(Arrays.asList(anonymous.getId(), named.getId()),
                convertList(pageResult.getList(), SurveyMyRespVO::getSurveyId));
        assertNull(pageResult.getList().get(0).getLastSubmitTime());
        assertNotNull(pageResult.getList().get(1).getLastSubmitTime());
        assertFalse(pageResult.getList().get(1).getCanSubmit());
    }

    @Test
    public void testGetMyPage_publishedTitle() {
        // 内部填答沿用登录用户的租户
        TenantContextHolder.setTenantId(TENANT_ID);
        // mock 数据：待填、已填各一份，发布后都修改了草稿标题
        SurveyDO todo = createMySurvey(SurveyTargetScopeEnum.ALL, null);
        publishSurvey(todo, "发布版待填");
        SurveyDO done = createMySurvey(SurveyTargetScopeEnum.ALL, null);
        publishSurvey(done, "发布版已填");
        createTarget(done, SurveyTargetSourceEnum.AUTO, 1);
        // mock 数据：旧问卷缺少版本记录
        SurveyDO legacy = createMySurvey(SurveyTargetScopeEnum.ALL, null);
        surveyMapper.updateById(new SurveyDO().setId(legacy.getId()).setVersion(-1)
                .setTitle("旧问卷"));

        // 调用
        PageResult<SurveyMyRespVO> todoPage = publicService.getMyTodoPage(new PageParam(), USER_ID);
        PageResult<SurveyMyRespVO> donePage = publicService.getMyDonePage(new PageParam(), USER_ID);
        // 断言：不展示草稿标题，旧问卷保留在列表中
        assertEquals(2, todoPage.getTotal());
        assertEquals(Arrays.asList("旧问卷", "发布版待填"),
                convertList(todoPage.getList(), SurveyMyRespVO::getTitle));
        assertEquals(1, donePage.getTotal());
        assertEquals(Collections.singletonList("发布版已填"),
                convertList(donePage.getList(), SurveyMyRespVO::getTitle));
    }

    @Test
    public void testGetMyQuota_success() {
        // 内部填答沿用登录用户的租户
        TenantContextHolder.setTenantId(TENANT_ID);
        // mock 数据
        SurveyDO survey = createMySurvey(SurveyTargetScopeEnum.ALL, null);
        optionQuotaMapper.insert(buildQuota(survey.getId(), SurveySlotKeyUtils.option("q_radio", "a"), 1, 1));
        Integer viewCount = surveyMapper.selectById(survey.getId()).getViewCount();

        // 调用
        SurveyFormQuotaRespVO respVO = publicService.getMyQuota(survey.getId(), USER_ID);
        // 断言：返回线上版本号与最新名额
        assertEquals(survey.getVersion(), respVO.getVersion());
        assertNotNull(respVO.getServerTime());
        assertEquals(1, respVO.getQuotas().size());
        assertTrue(respVO.getQuotas().get(0).getFull());
        // 断言：不累计浏览数
        assertEquals(viewCount, surveyMapper.selectById(survey.getId()).getViewCount());
    }

    @Test
    public void testGetMyQuota_forbidden() {
        // 内部填答沿用登录用户的租户
        TenantContextHolder.setTenantId(TENANT_ID);
        // mock 数据
        SurveyDO survey = createMySurvey(SurveyTargetScopeEnum.SPECIFIED, null);

        // 调用，并断言异常：不在名单
        assertServiceException(() -> publicService.getMyQuota(survey.getId(), USER_ID), INTERNAL_NOT_TARGET);

        // mock 数据：公开问卷不能走内部填报
        surveyMapper.updateById(new SurveyDO().setId(survey.getId())
                .setAccessMode(SurveyAccessModeEnum.PUBLIC.getMode()));

        // 调用，并断言异常
        assertServiceException(() -> publicService.getMyQuota(survey.getId(), USER_ID), PUBLIC_CODE_INVALID);
    }

    @Test
    public void testSubmitMyAnswer_notTarget() {
        // 内部填答沿用登录用户的租户
        TenantContextHolder.setTenantId(TENANT_ID);
        // mock 数据
        SurveyDO survey = createMySurvey(SurveyTargetScopeEnum.SPECIFIED, null);
        SurveyMySubmitReqVO reqVO = new SurveyMySubmitReqVO().setSurveyId(survey.getId());

        // 调用，并断言异常：不在名单、已从名单移除
        assertServiceException(() -> publicService.submitMyAnswer(reqVO, "127.0.0.1", "", USER_ID), INTERNAL_NOT_TARGET);
        when(targetService.getTargetByUserId(survey.getId(), USER_ID)).thenReturn(
                new SurveyTargetDO().setSource(SurveyTargetSourceEnum.AUTO.getSource()));
        assertServiceException(() -> publicService.submitMyAnswer(reqVO, "127.0.0.1", "", USER_ID), INTERNAL_NOT_TARGET);

        // mock 数据：公开问卷不能走内部填报
        surveyMapper.updateById(new SurveyDO().setId(survey.getId())
                .setAccessMode(SurveyAccessModeEnum.PUBLIC.getMode()));

        // 调用，并断言异常
        assertServiceException(() -> publicService.submitMyAnswer(reqVO, "127.0.0.1", "", USER_ID), PUBLIC_CODE_INVALID);
        // 断言：没有进入提交
        verify(answerService, never()).submit(any());
    }

    @Test
    public void testSubmitMyAnswer_success() {
        // 内部填答沿用登录用户的租户
        TenantContextHolder.setTenantId(TENANT_ID);
        // mock 数据
        SurveyDO survey = createMySurvey(SurveyTargetScopeEnum.SPECIFIED, null);
        SurveyTargetDO target = new SurveyTargetDO().setSource(SurveyTargetSourceEnum.ASSIGNED.getSource());
        when(targetService.getTargetByUserId(survey.getId(), USER_ID)).thenReturn(target);

        // 调用
        publicService.submitMyAnswer(new SurveyMySubmitReqVO().setSurveyId(survey.getId()).setVersion(1)
                .setClientAnswerId("client-1"), "127.0.0.1", "agent", USER_ID);
        // 断言：填写人与填报对象由后端确定
        ArgumentCaptor<SurveySubmitReqBO> captor = ArgumentCaptor.forClass(SurveySubmitReqBO.class);
        verify(answerService).submit(captor.capture());
        assertEquals(USER_ID, captor.getValue().getUserId());
        assertSame(target, captor.getValue().getTarget());
        assertEquals(1, captor.getValue().getVersion());
        assertEquals("client-1", captor.getValue().getClientAnswerId());
    }

    @Test
    public void testUploadMyFile() {
        // 内部填答沿用登录用户的租户
        TenantContextHolder.setTenantId(TENANT_ID);
        // mock 数据
        SurveyDO survey = createMySurvey(SurveyTargetScopeEnum.ALL, null);
        // 准备参数
        SurveyMyUploadReqVO reqVO = new SurveyMyUploadReqVO();
        reqVO.setSurveyId(survey.getId());
        reqVO.setVersion(10);
        reqVO.setQuestionKey("q_upload");

        // 调用
        publicService.uploadMyFile(reqVO, USER_ID);
        // 断言：按打开表单时的版本校验附件
        verify(answerService).uploadFile(any(), eq(10), eq("q_upload"), any());

        // mock 方法：已达填写上限
        when(targetService.getTargetByUserId(survey.getId(), USER_ID)).thenReturn(
                new SurveyTargetDO().setSubmitCount(1));

        // 调用，并断言异常
        assertServiceException(() -> publicService.uploadMyFile(reqVO, USER_ID), PUBLIC_LIMIT_EXCEEDED);
        // 断言：没有再次上传
        verify(answerService).uploadFile(any(), any(), any(), any());
    }

    @Test
    public void testGetMyAnswer_other() {
        // 内部填答沿用登录用户的租户
        TenantContextHolder.setTenantId(TENANT_ID);
        // mock 数据：其他人的答卷
        SurveyDO survey = createMySurvey(SurveyTargetScopeEnum.ALL, null);
        SurveyAnswerDO answer = buildAnswer(survey.getId(), "q_name", "张三").setUserId(USER_ID + 1);
        answerMapper.insert(answer);

        // 调用，并断言异常：不能查看其他人的答卷
        assertServiceException(() -> publicService.getMyAnswer(survey.getId(), answer.getClientAnswerId(), USER_ID),
                ANSWER_NOT_EXISTS);

        // 调用，并断言：列表中也没有其他人的答卷
        assertEquals(Collections.emptyList(), publicService.getMyAnswerList(survey.getId(), USER_ID));
    }

    @Test
    public void testGetMyAnswer_own() {
        // 内部填答沿用登录用户的租户
        TenantContextHolder.setTenantId(TENANT_ID);
        // mock 数据
        SurveyDO survey = createMySurvey(SurveyTargetScopeEnum.ALL, null);
        SurveyAnswerDO answer = buildAnswer(survey.getId(), "q_name", "张三").setUserId(USER_ID);
        answerMapper.insert(answer);
        // mock 方法
        when(versionService.getSchema(survey.getId(), answer.getVersion())).thenReturn(buildSchema());

        // 调用
        SurveyMyAnswerDetailRespVO result = publicService.getMyAnswer(survey.getId(), answer.getClientAnswerId(), USER_ID);
        // 断言：没有开启测评结果时，不返回得分
        assertEquals("张三", result.getAnswers().get("q_name"));
        assertNull(result.getEvaluation());

        // mock 数据：问卷移入回收站
        surveyMapper.updateById(new SurveyDO().setId(survey.getId()).setStatus(SurveyStatusEnum.RECYCLED.getStatus()));

        // 调用，并断言异常：看不到答卷详情
        assertServiceException(() -> publicService.getMyAnswer(survey.getId(), answer.getClientAnswerId(), USER_ID),
                ANSWER_NOT_EXISTS);

        // 调用，并断言：答卷列表为空
        assertEquals(Collections.emptyList(), publicService.getMyAnswerList(survey.getId(), USER_ID));

        // mock 数据：恢复问卷，改为匿名答卷
        surveyMapper.updateById(new SurveyDO().setId(survey.getId()).setStatus(SurveyStatusEnum.PAUSED.getStatus()));
        answerMapper.updateById(new SurveyAnswerDO().setId(answer.getId()).setAnonymous(true));

        // 调用，并断言异常
        assertServiceException(() -> publicService.getMyAnswer(survey.getId(), answer.getClientAnswerId(), USER_ID),
                ANSWER_NOT_EXISTS);
    }

    // ========== 辅助方法 ==========

    private SurveyDO createSurvey(SurveyDO survey) {
        TenantUtils.execute(OTHER_TENANT_ID, () -> {
            surveyMapper.insert(survey);
        });
        when(versionService.getVersion(survey.getId(), VERSION)).thenReturn(buildVersion(survey));
        return survey;
    }

    private static SurveyPublicGateReqVO buildGateReqVO(SurveyDO survey) {
        return new SurveyPublicGateReqVO().setCode(survey.getCode());
    }

    /**
     * 准备公开查询：按姓名查询；q_name 可见，q_radio 可修改，q_extra 与 q_secret 不可见
     */
    private void createPublicQuery() {
        querySurvey = buildSurvey(new SurveyDO.Collect()).setAnswerCount(1);
        queryCode = querySurvey.getCode() + "_a1b2c3d4e5";
        savePublicQuery(true, map2("q_name", 1, "q_radio", 2, "q_secret", 0), "q_name");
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

    private void assertUpdateNotExists(SurveyPublicQueryUpdateReqVO reqVO) {
        // 每次更换 IP，避免触发锁定
        assertServiceException(() -> publicService.updatePublicQueryAnswer(reqVO, randomIp()), ANSWER_NOT_EXISTS);
    }

    /**
     * 断言答案与名额都没有变化
     */
    private void assertAnswerNotUpdated() {
        assertEquals(JsonUtils.toJsonString(queryAnswer.getAnswers()), JsonUtils.toJsonString(getAnswer().getAnswers()));
        assertEquals(0, getUsedCount(quotaA));
        assertEquals(1, getUsedCount(quotaB));
    }

    private void savePublicQuery(boolean allowUpdate, Map<String, Integer> fields, String... conditionKeys) {
        querySurvey.setPublicQueries(Collections.singletonList(new SurveyDO.PublicQuery().setQueryCode(queryCode).setName("查询")
                .setEnabled(true).setPassword("123456").setConditionKeys(Arrays.asList(conditionKeys))
                .setFields(fields).setAllowUpdate(allowUpdate)));
    }

    private void updatePublicQuery(boolean allowUpdate, Map<String, Integer> fields, String... conditionKeys) {
        savePublicQuery(allowUpdate, fields, conditionKeys);
        TenantUtils.execute(TENANT_ID, () -> {
            surveyMapper.updateById(new SurveyDO().setId(querySurvey.getId()).setPublicQueries(querySurvey.getPublicQueries()));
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

    private SurveyPublicQueryReqVO buildQueryReqVO(String name) {
        return new SurveyPublicQueryReqVO().setQueryCode(queryCode).setPassword("123456").setConditions(map("q_name", name));
    }

    private SurveyPublicQueryAnswerReqVO buildAnswerReqVO(Long answerId) {
        SurveyPublicQueryAnswerReqVO reqVO = new SurveyPublicQueryAnswerReqVO().setAnswerId(answerId);
        reqVO.setQueryCode(queryCode).setPassword("123456").setConditions(map("q_name", "芋艿"));
        return reqVO;
    }

    private SurveyPublicQueryUpdateReqVO buildUpdateReqVO(Object... answers) {
        SurveyPublicQueryUpdateReqVO reqVO = new SurveyPublicQueryUpdateReqVO().setAnswers(map(answers));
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

    private SurveyDO createMySurvey(SurveyTargetScopeEnum targetScope, LocalDateTime endTime) {
        SurveyDO survey = buildSurvey(new SurveyDO.Collect()).setTargetScope(targetScope.getScope())
                .setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode()).setPerTargetLimit(1).setEndTime(endTime);
        survey.setCreator("");
        surveyMapper.insert(survey);
        return survey;
    }

    /**
     * 发布问卷，再把主档标题改为未发布的草稿标题
     */
    private void publishSurvey(SurveyDO survey, String title) {
        SurveyVersionDO version = new SurveyVersionDO().setSurveyId(survey.getId()).setVersion(1).setTitle(title)
                .setDescription("").setAnonymous(false).setContent(new SurveySchema());
        version.setCreator("");
        versionMapper.insert(version);
        surveyMapper.updateById(new SurveyDO().setId(survey.getId()).setVersion(version.getVersion())
                .setTitle("未发布的草稿标题"));
    }

    private void createTarget(SurveyDO survey, SurveyTargetSourceEnum source, int submitCount) {
        SurveyTargetDO target = new SurveyTargetDO().setSurveyId(survey.getId()).setUserId(USER_ID)
                .setTargetType(SurveyTargetTypeEnum.INTERNAL.getType()).setSource(source.getSource())
                .setSubmitCount(submitCount).setLastSubmitTime(submitCount > 0 ? LocalDateTime.now() : null);
        target.setCreator("");
        targetMapper.insert(target);
    }

}
