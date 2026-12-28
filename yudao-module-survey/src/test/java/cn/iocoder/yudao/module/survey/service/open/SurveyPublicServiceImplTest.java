package cn.iocoder.yudao.module.survey.service.open;

import cn.iocoder.yudao.framework.common.biz.system.tenant.TenantCommonApi;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyFormRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyPublicGateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyPublicRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyPublicSubmitReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyPublicUploadReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyTargetDO;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyMapper;
import cn.iocoder.yudao.module.survey.dal.redis.open.SurveyPublicFailRedisDAO;
import cn.iocoder.yudao.module.survey.enums.open.SurveyPublicStateEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyTargetSourceEnum;
import cn.iocoder.yudao.module.survey.framework.config.SurveyProperties;
import cn.iocoder.yudao.module.survey.service.answer.SurveySubmitService;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveySubmitReqBO;
import cn.iocoder.yudao.module.survey.service.survey.SurveyOptionQuotaService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyTargetService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyTestData;
import cn.iocoder.yudao.module.survey.service.survey.SurveyVersionService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicReference;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.survey.service.answer.SurveySubmitTestData.*;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.OTHER_TENANT_ID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link SurveyPublicServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({SurveyPublicServiceImpl.class, SurveyPublicTenantExecutor.class, SurveyFormServiceImpl.class,
        SurveyPublicFailRedisDAO.class, SurveyProperties.class, SurveyTestData.TenantConfiguration.class})
@TestPropertySource(properties = "spring.servlet.multipart.max-file-size=16MB")
public class SurveyPublicServiceImplTest extends BaseDbAndRedisUnitTest {

    @Resource
    private SurveyPublicServiceImpl publicService;

    @Resource
    private SurveyMapper surveyMapper;

    @MockitoBean
    private TenantCommonApi tenantCommonApi;
    @MockitoBean
    private SurveyVersionService versionService;
    @MockitoBean
    private SurveyTargetService targetService;
    @MockitoBean
    private SurveyOptionQuotaService optionQuotaService;
    @MockitoBean
    private SurveyUploadService uploadService;
    @MockitoBean
    private SurveySubmitService submitService;
    @MockitoBean
    private SurveyCaptchaValidator captchaValidator;

    /**
     * 查询线上版本时的租户编号
     */
    private final AtomicReference<Long> tenantId = new AtomicReference<>();
    private final String ip = randomIp();

    @BeforeEach
    public void setUp() {
        when(versionService.getSchema(any(), any())).thenAnswer(invocation -> {
            tenantId.set(TenantContextHolder.getTenantId());
            return buildSchema();
        });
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
        verify(uploadService).uploadFile(any(), eq(VERSION), eq("q_upload"), any());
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
        verifyNoInteractions(submitService);

        // 调用
        reqVO.setPassword("123456");
        publicService.submit(reqVO, ip, "agent");
        // 断言
        ArgumentCaptor<SurveySubmitReqBO> captor = ArgumentCaptor.forClass(SurveySubmitReqBO.class);
        verify(submitService).submit(captor.capture());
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
        when(submitService.submit(any())).thenThrow(exception(PUBLIC_LIMIT_EXCEEDED));

        // 调用，并断言异常：切换租户后保持原错误码
        assertServiceException(() -> publicService.submit(reqVO, ip, ""), PUBLIC_LIMIT_EXCEEDED);
    }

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

}
