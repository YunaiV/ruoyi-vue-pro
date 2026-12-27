package cn.iocoder.yudao.module.survey.service.survey;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.ratelimiter.core.redis.RateLimiterRedisDAO;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyAiGenerateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyAiGenerateRespVO;
import cn.iocoder.yudao.module.survey.framework.ai.core.SurveyAiClient;
import cn.iocoder.yudao.module.survey.framework.config.SurveyProperties;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;

import java.util.Collections;

import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.TOO_MANY_REQUESTS;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.*;

/**
 * {@link SurveyAiServiceImpl} 的单元测试类，不访问真实模型
 *
 * @author 芋道源码
 */
public class SurveyAiServiceImplTest extends BaseMockitoUnitTest {

    private static final Long USER_ID = 100L;

    @InjectMocks
    private SurveyAiServiceImpl aiService;

    @Mock
    private SurveyPermissionService permissionService;
    @Mock
    private SurveyAiClient aiClient;
    @Mock
    private RateLimiterRedisDAO rateLimiterRedisDAO;
    @Spy
    private SurveyProperties surveyProperties = new SurveyProperties();

    @BeforeEach
    public void setUp() {
        surveyProperties.getAi().setEnabled(true).setBaseUrl("http://127.0.0.1/v1").setApiKey("test").setModel("test");
        lenient().when(rateLimiterRedisDAO.tryAcquire(anyString(), anyInt(), anyInt(), any())).thenReturn(true);
    }

    @Test
    public void testGenerate_outline() {
        // mock 方法：模型将 JSON 放进代码块
        mockResult("```json\n{\"questions\":[{\"title\":\" 您的年龄段？ \",\"type\":\"radio\"}]}\n```");

        // 调用，并断言
        SurveyAiGenerateRespVO respVO = aiService.generate(USER_ID, buildOutlineReqVO());
        assertEquals(1, respVO.getOutlines().size());
        assertEquals("您的年龄段？", respVO.getOutlines().get(0).getTitle());
        assertNull(respVO.getQuestions());
    }

    @Test
    public void testGenerate_questions() {
        // mock 方法：标题与选项带有脚本
        mockResult("{\"questions\":[{\"title\":\"性别<script>alert(1)</script>\",\"type\":\"radio\",\"required\":true,"
                + "\"options\":[\"男\",\"女\"]},{\"title\":\"建议\",\"type\":\"input_textarea\"}]}");

        // 调用
        SurveyAiGenerateRespVO respVO = aiService.generate(USER_ID, buildQuestionsReqVO());
        // 断言
        assertEquals(2, respVO.getQuestions().size());
        SurveyQuestion radio = respVO.getQuestions().get(0);
        assertFalse(radio.getTitle().contains("<script"));
        assertTrue(radio.getRequired());
        assertEquals(2, radio.getOptions().size());
        assertNotEquals(radio.getOptions().get(0).getKey(), radio.getOptions().get(1).getKey());
    }

    @Test
    public void testGenerate_resultInvalid() {
        // 调用，并断言异常：不是 JSON、没有题目、题型不支持
        assertOutlineInvalid("抱歉，我无法完成");
        assertOutlineInvalid(null);
        assertOutlineInvalid("{\"questions\":[]}");
        assertOutlineInvalid("{\"questions\":[null]}");
        assertOutlineInvalid("{\"questions\":[{\"title\":\"标题\",\"type\":\"unknown\"}]}");

        // mock 方法：选择题缺少选项
        mockResult("{\"questions\":[{\"title\":\"性别\",\"type\":\"radio\"}]}");

        // 调用，并断言异常
        assertServiceException(() -> aiService.generate(USER_ID, buildQuestionsReqVO()), AI_RESULT_INVALID);
    }

    @Test
    public void testGenerate_callFail() {
        when(aiClient.call(any(), any(), any(), any())).thenThrow(new IllegalStateException("连接超时"));
        assertServiceException(() -> aiService.generate(USER_ID, buildOutlineReqVO()), AI_CALL_FAIL);
    }

    @Test
    public void testGenerate_notConfigured() {
        // 调用，并断言异常：缺少密钥
        surveyProperties.getAi().setApiKey("");
        assertServiceException(() -> aiService.generate(USER_ID, buildOutlineReqVO()), AI_CONFIG_INVALID);

        // 调用，并断言异常：未启用
        surveyProperties.getAi().setEnabled(false);
        assertServiceException(() -> aiService.generate(USER_ID, buildOutlineReqVO()), AI_DISABLED);
        // 断言：不消耗次数，也不访问模型
        verifyNoInteractions(aiClient, rateLimiterRedisDAO);
    }

    @Test
    public void testGenerate_rateLimit() {
        when(rateLimiterRedisDAO.tryAcquire(startsWith("survey_ai_tenant:"), anyInt(), anyInt(), any())).thenReturn(false);
        assertServiceException(() -> aiService.generate(USER_ID, buildOutlineReqVO()), AI_DAILY_LIMIT);
        when(rateLimiterRedisDAO.tryAcquire(startsWith("survey_ai_user:"), anyInt(), anyInt(), any())).thenReturn(false);
        assertServiceException(() -> aiService.generate(USER_ID, buildOutlineReqVO()), TOO_MANY_REQUESTS);
        verifyNoInteractions(aiClient);
    }

    @Test
    public void testGenerate_outlineTypeInvalid() {
        SurveyAiGenerateReqVO reqVO = buildQuestionsReqVO();
        reqVO.getOutlines().get(0).setType("unknown");
        assertThrows(ServiceException.class, () -> aiService.generate(USER_ID, reqVO));
        verifyNoInteractions(aiClient);
    }

    private void mockResult(String text) {
        when(aiClient.call(any(), any(), any(), any())).thenReturn(text);
    }

    private void assertOutlineInvalid(String text) {
        mockResult(text);
        assertServiceException(() -> aiService.generate(USER_ID, buildOutlineReqVO()), AI_RESULT_INVALID);
    }

    private static SurveyAiGenerateReqVO buildOutlineReqVO() {
        return new SurveyAiGenerateReqVO().setStage("OUTLINE").setPrompt("客户满意度");
    }

    private static SurveyAiGenerateReqVO buildQuestionsReqVO() {
        return new SurveyAiGenerateReqVO().setStage("QUESTIONS").setPrompt("客户满意度")
                .setOutlines(Collections.singletonList(new SurveyAiGenerateReqVO.OutlineItem().setTitle("性别").setType("radio")));
    }

}
