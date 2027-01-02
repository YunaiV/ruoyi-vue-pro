package cn.iocoder.yudao.module.survey.framework.ocr.core.client.impl;

import cn.iocoder.yudao.module.survey.enums.ocr.SurveyOcrSceneEnum;
import cn.iocoder.yudao.module.survey.framework.ocr.config.SurveyOcrProperties;
import cn.iocoder.yudao.module.survey.framework.ocr.core.client.dto.SurveyOcrRequestDTO;
import cn.iocoder.yudao.module.survey.framework.ocr.core.client.dto.SurveyOcrResultDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.OCR_CONFIG_INVALID;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.OCR_RECOGNIZE_FAILED;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

/**
 * {@link DeepSeekSurveyOcrClient} 的单元测试类，不发送真实请求
 *
 * @author 芋道源码
 */
public class DeepSeekSurveyOcrClientTest {

    private static final String URL = "https://api.deepseek.com/v1/tools/ocr";

    private final SurveyOcrProperties.DeepSeekConfig config = new SurveyOcrProperties.DeepSeekConfig();

    private MockRestServiceServer server;
    private DeepSeekSurveyOcrClient client;

    @BeforeEach
    public void setUp() {
        RestTemplate restTemplate = new RestTemplate();
        server = MockRestServiceServer.bindTo(restTemplate).build();
        client = new DeepSeekSurveyOcrClient(restTemplate, config.setApiKey("test"));
    }

    @Test
    public void testRecognize_idCard() {
        // mock 方法
        server.expect(requestTo(URL)).andExpect(header("Authorization", "Bearer test"))
                .andExpect(request -> {
                    String body = ((MockClientHttpRequest) request).getBodyAsString();
                    assertTrue(request.getHeaders().getContentType().isCompatibleWith(MediaType.MULTIPART_FORM_DATA));
                    assertTrue(body.contains("name=\"purpose\"") && body.contains("text_recognition"));
                    assertTrue(body.contains("name=\"file\"; filename=\"image.jpeg\"") && body.contains("image-content"));
                })
                .andRespond(withSuccess("{\"object\":\"ocr.result\",\"pages\":[{\"index\":0,\"text\":\"姓名 张三\\n性别 男 民族 汉\\n"
                        + "出生 1990年1月1日\\n住址 北京市朝阳区\\n公民身份号码 110101199001011234\",\"finish_reason\":\"stop\"}]}",
                        MediaType.APPLICATION_JSON));

        // 调用
        SurveyOcrResultDTO result = recognize(SurveyOcrSceneEnum.ID_CARD);
        // 断言：从文本中提取字段
        assertEquals("{name=张三, idNumber=110101199001011234, gender=男, nation=汉, birthDate=1990-01-01, address=北京市朝阳区}",
                result.getFields().toString());
        assertTrue(result.getRawText().startsWith("姓名 张三"));
        server.verify();
    }

    @Test
    public void testRecognize_generalText() {
        // mock 方法
        server.expect(requestTo(URL)).andRespond(withSuccess("{\"pages\":[{\"text\":\"第一页\"},{\"text\":\"第二页\"}]}",
                MediaType.APPLICATION_JSON));

        // 调用，并断言
        assertEquals("第一页\n第二页", recognize(SurveyOcrSceneEnum.GENERAL_TEXT).getFields().get("text"));
    }

    @Test
    public void testRecognize_error() {
        // mock 方法
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.UNAUTHORIZED).contentType(MediaType.APPLICATION_JSON)
                .body("{\"error\":{\"message\":\"Authentication Fails\"}}"));
        server.expect(requestTo(URL)).andRespond(withException(new IOException("timeout")));

        // 调用，并断言异常：密钥无效、网络异常
        assertServiceException(() -> recognize(SurveyOcrSceneEnum.ID_CARD), OCR_RECOGNIZE_FAILED, "Authentication Fails");
        assertServiceException(() -> recognize(SurveyOcrSceneEnum.ID_CARD), OCR_RECOGNIZE_FAILED, "DeepSeek OCR 调用异常");

        // 调用，并断言异常：没有配置
        config.setApiKey(null);
        assertServiceException(() -> recognize(SurveyOcrSceneEnum.ID_CARD), OCR_CONFIG_INVALID, "DeepSeek OCR");
    }

    private SurveyOcrResultDTO recognize(SurveyOcrSceneEnum scene) {
        return client.recognize(new SurveyOcrRequestDTO().setScene(scene).setMimeType("image/jpeg")
                .setImageBytes("image-content".getBytes(StandardCharsets.UTF_8)));
    }

}
