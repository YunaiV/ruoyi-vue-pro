package cn.iocoder.yudao.module.survey.service.answer;

import cn.hutool.core.util.RandomUtil;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.framework.web.config.WebProperties;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyMapper;
import cn.iocoder.yudao.module.survey.service.survey.SurveyTestData;
import cn.iocoder.yudao.module.survey.service.survey.SurveyUrlBuilder;
import cn.iocoder.yudao.module.system.api.mail.MailSendApi;
import cn.iocoder.yudao.module.system.api.mail.dto.MailSendSingleToUserReqDTO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.OWNER_ID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * {@link SurveyOwnerMailServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({SurveyOwnerMailServiceImpl.class, SurveyUrlBuilder.class,
        SurveyTestData.TenantConfiguration.class})
public class SurveyOwnerMailServiceImplTest extends BaseDbUnitTest {

    @Resource
    private SurveyOwnerMailServiceImpl ownerMailService;

    @Resource
    private SurveyMapper surveyMapper;

    @MockitoBean
    private MailSendApi mailSendApi;
    @MockitoBean
    private WebProperties webProperties;

    @BeforeEach
    public void setUp() {
        TenantContextHolder.setTenantId(SurveyTestData.TENANT_ID);
        WebProperties.Ui ui = new WebProperties.Ui();
        ui.setUrl("https://www.iocoder.cn");
        when(webProperties.getAdminUi()).thenReturn(ui);
    }

    @AfterEach
    public void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    public void testSendOwnerMailAsync_success() {
        // mock 数据
        SurveyDO survey = createSurvey();

        // 调用
        ownerMailService.sendOwnerMailAsync(survey.getId());
        // 断言
        ArgumentCaptor<MailSendSingleToUserReqDTO> captor = ArgumentCaptor.forClass(MailSendSingleToUserReqDTO.class);
        verify(mailSendApi).sendSingleMailToAdmin(captor.capture());
        MailSendSingleToUserReqDTO reqDTO = captor.getValue();
        assertEquals(OWNER_ID, reqDTO.getUserId());
        assertEquals("survey_owner_new_response", reqDTO.getTemplateCode());
        assertEquals("满意度调查", reqDTO.getTemplateParams().get("title"));
        assertEquals(6, reqDTO.getTemplateParams().get("total"));
        assertEquals("https://www.iocoder.cn/survey/workspace/" + survey.getId() + "?tab=data",
                reqDTO.getTemplateParams().get("url"));
    }

    @Test
    public void testSendOwnerMailAsync_surveyDeleted() {
        // 调用
        ownerMailService.sendOwnerMailAsync(-1L);
        // 断言：不发送
        verifyNoInteractions(mailSendApi);
    }

    @Test
    public void testSendOwnerMailAsync_failure() {
        // mock 数据
        SurveyDO survey = createSurvey();
        // mock 方法
        when(mailSendApi.sendSingleMailToAdmin(any())).thenThrow(new IllegalStateException("提交失败"));

        // 调用，并断言：只记录日志，不抛出异常
        assertDoesNotThrow(() -> ownerMailService.sendOwnerMailAsync(survey.getId()));
    }

    private SurveyDO createSurvey() {
        SurveyDO survey = SurveyTestData.buildSurvey().setId(RandomUtil.randomLong(1, Long.MAX_VALUE)).setAnswerCount(6);
        survey.setCreator("");
        surveyMapper.insert(survey);
        return survey;
    }

}
