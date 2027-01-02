package cn.iocoder.yudao.module.survey.framework.ocr.core.client.impl;

import cn.iocoder.yudao.module.survey.enums.ocr.SurveyOcrSceneEnum;
import cn.iocoder.yudao.module.survey.framework.ocr.config.SurveyOcrProperties;
import cn.iocoder.yudao.module.survey.framework.ocr.core.client.dto.SurveyOcrRequestDTO;
import cn.iocoder.yudao.module.survey.framework.ocr.core.client.dto.SurveyOcrResultDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.OCR_CONFIG_INVALID;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.OCR_RECOGNIZE_FAILED;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * {@link TencentSurveyOcrClient} 的单元测试类，不发送真实请求
 *
 * @author 芋道源码
 */
public class TencentSurveyOcrClientTest {

    private static final String URL = "https://ocr.tencentcloudapi.com";

    private final SurveyOcrProperties.TencentConfig config = new SurveyOcrProperties.TencentConfig();

    private MockRestServiceServer server;
    private TencentSurveyOcrClient client;

    @BeforeEach
    public void setUp() {
        RestTemplate restTemplate = new RestTemplate();
        server = MockRestServiceServer.bindTo(restTemplate).build();
        client = new TencentSurveyOcrClient(restTemplate, config.setSecretId("testId").setSecretKey("testKey"));
    }

    @Test
    public void testBuildAuthorization() {
        // 调用，并断言：签名由独立脚本按官方算法计算
        assertEquals("TC3-HMAC-SHA256 Credential=testId/2026-01-01/ocr/tc3_request, SignedHeaders=content-type;host, "
                        + "Signature=f69cbc3cade7f1177b270dcaf26daf5800794aebcfeea08f4fe3faa071fd081a",
                client.buildAuthorization("{\"ImageBase64\":\"aW1n\"}", 1767225600L));
    }

    @Test
    public void testRecognize_idCard() {
        // mock 方法
        server.expect(requestTo(URL)).andExpect(header("X-TC-Action", "IDCardOCR"))
                .andExpect(header("X-TC-Version", "2018-11-19")).andExpect(header("X-TC-Region", "ap-guangzhou"))
                .andExpect(header("Content-Type", "application/json")) // 参与签名，不能附加编码
                .andExpect(content().json("{\"ImageBase64\":\"aW1n\",\"CardSide\":\"FRONT\"}"))
                .andExpect(request -> {
                    // 签名与实际发送的内容、时间一致
                    long timestamp = Long.parseLong(request.getHeaders().getFirst("X-TC-Timestamp"));
                    String body = ((MockClientHttpRequest) request).getBodyAsString();
                    assertEquals(client.buildAuthorization(body, timestamp), request.getHeaders().getFirst("Authorization"));
                })
                .andRespond(withSuccess("{\"Response\":{\"Name\":\"张三\",\"IdNum\":\"110101199001011234\",\"Sex\":\"男\","
                        + "\"Nation\":\"汉\",\"Birth\":\"1990/1/1\",\"Address\":\"北京市朝阳区\"}}", MediaType.APPLICATION_JSON));

        // 调用，并断言
        assertEquals("{name=张三, idNumber=110101199001011234, gender=男, nation=汉, birthDate=1990-01-01, address=北京市朝阳区}",
                recognize(SurveyOcrSceneEnum.ID_CARD).getFields().toString());
        server.verify();
    }

    @Test
    public void testRecognize_otherScene() {
        // mock 方法
        server.expect(requestTo(URL)).andExpect(header("X-TC-Action", "BizLicenseOCR"))
                .andRespond(withSuccess("{\"Response\":{\"Name\":\"示例公司\",\"RegNum\":\"91110105MA01ABCD2X\",\"Person\":\"李四\","
                        + "\"Address\":\"北京市\",\"RegistrationDate\":\"\",\"SetDate\":\"2018年06月01日\"}}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(URL)).andExpect(header("X-TC-Action", "BankCardOCR"))
                .andRespond(withSuccess("{\"Response\":{\"CardNo\":\"6222021234567890\",\"BankInfo\":\"工商银行(01020000)\","
                        + "\"CardType\":\"借记卡\"}}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(URL)).andExpect(header("X-TC-Action", "GeneralBasicOCR"))
                .andRespond(withSuccess("{\"Response\":{\"TextDetections\":[{\"DetectedText\":\"第一行\"},{\"DetectedText\":\"第二行\"}]}}",
                        MediaType.APPLICATION_JSON));

        // 调用，并断言
        assertEquals("{companyName=示例公司, creditCode=91110105MA01ABCD2X, legalPerson=李四, address=北京市, registerDate=2018-06-01}",
                recognize(SurveyOcrSceneEnum.BUSINESS_LICENSE).getFields().toString());
        assertEquals("{bankCardNo=6222021234567890, bankName=工商银行(01020000), cardType=借记卡}",
                recognize(SurveyOcrSceneEnum.BANK_CARD).getFields().toString());
        assertEquals("第一行\n第二行", recognize(SurveyOcrSceneEnum.GENERAL_TEXT).getRawText());
        server.verify();
    }

    @Test
    public void testRecognize_error() {
        // mock 方法
        server.expect(requestTo(URL)).andRespond(withSuccess(
                "{\"Response\":{\"Error\":{\"Code\":\"FailedOperation.ImageBlur\",\"Message\":\"图片模糊。\"}}}", MediaType.APPLICATION_JSON));

        // 调用，并断言异常：识别失败
        assertServiceException(() -> recognize(SurveyOcrSceneEnum.ID_CARD), OCR_RECOGNIZE_FAILED, "图片模糊。");

        // 调用，并断言异常：没有配置
        config.setSecretKey(null);
        assertServiceException(() -> recognize(SurveyOcrSceneEnum.ID_CARD), OCR_CONFIG_INVALID, "腾讯云 OCR");
    }

    private SurveyOcrResultDTO recognize(SurveyOcrSceneEnum scene) {
        return client.recognize(new SurveyOcrRequestDTO().setScene(scene).setImageBase64("aW1n"));
    }

}
