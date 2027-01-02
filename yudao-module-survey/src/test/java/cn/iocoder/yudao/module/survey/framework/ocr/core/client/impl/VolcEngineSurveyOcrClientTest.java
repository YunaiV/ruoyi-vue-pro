package cn.iocoder.yudao.module.survey.framework.ocr.core.client.impl;

import cn.hutool.crypto.digest.DigestUtil;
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

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.OCR_CONFIG_INVALID;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.OCR_RECOGNIZE_FAILED;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * {@link VolcEngineSurveyOcrClient} 的单元测试类，不发送真实请求
 *
 * @author 芋道源码
 */
public class VolcEngineSurveyOcrClientTest {

    private final SurveyOcrProperties.VolcEngineConfig config = new SurveyOcrProperties.VolcEngineConfig();

    private MockRestServiceServer server;
    private VolcEngineSurveyOcrClient client;

    @BeforeEach
    public void setUp() {
        RestTemplate restTemplate = new RestTemplate();
        server = MockRestServiceServer.bindTo(restTemplate).build();
        client = new VolcEngineSurveyOcrClient(restTemplate, config.setAccessKeyId("testId").setSecretAccessKey("testKey"));
    }

    @Test
    public void testBuildAuthorization() {
        // 调用，并断言：签名由独立脚本按官方算法计算
        assertEquals("HMAC-SHA256 Credential=testId/20260101/cn-north-1/cv/request, "
                        + "SignedHeaders=content-type;host;x-content-sha256;x-date, "
                        + "Signature=9d882aec370ac30f36840cb62ae07923660e789f878b0ea84fce931bf0505831",
                client.buildAuthorization("Action=IDCard&Version=2020-08-26", "image_base64=aW1n", "20260101T000000Z"));
    }

    @Test
    public void testRecognize_idCard() {
        // mock 方法
        server.expect(requestTo(buildUrl("IDCard")))
                .andExpect(header("Content-Type", "application/x-www-form-urlencoded")) // 参与签名，不能附加编码
                .andExpect(content().string("image_base64=aW1n%2B%2F%3D%3D"))
                .andExpect(request -> {
                    // 签名与实际发送的内容、时间一致
                    String body = ((MockClientHttpRequest) request).getBodyAsString();
                    assertEquals(DigestUtil.sha256Hex(body), request.getHeaders().getFirst("X-Content-Sha256"));
                    assertEquals(client.buildAuthorization("Action=IDCard&Version=2020-08-26", body,
                            request.getHeaders().getFirst("X-Date")), request.getHeaders().getFirst("Authorization"));
                })
                .andRespond(withSuccess("{\"code\":10000,\"data\":{\"card_front\":{\"name\":\"张三\",\"id_number\":\"110101199001011234\","
                        + "\"gender\":\"男\",\"ethnicity\":\"汉\",\"birth\":\"1990年1月1日\",\"address\":\"北京市朝阳区\"}}}",
                        MediaType.APPLICATION_JSON));

        // 调用，并断言
        assertEquals("{name=张三, idNumber=110101199001011234, gender=男, nation=汉, birthDate=1990-01-01, address=北京市朝阳区}",
                recognize(SurveyOcrSceneEnum.ID_CARD).getFields().toString());
        server.verify();
    }

    @Test
    public void testRecognize_otherScene() {
        // mock 方法
        server.expect(requestTo(buildUrl("License"))).andRespond(withSuccess("{\"code\":10000,\"data\":{\"name\":\"示例公司\","
                + "\"credit_code\":\"91110105MA01ABCD2X\",\"legal_person\":\"李四\",\"address\":\"北京市\","
                + "\"establish_date\":\"2018-06-01\"}}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(buildUrl("BankCard"))).andRespond(withSuccess("{\"code\":10000,\"data\":{"
                + "\"number\":\"6222 0212 3456 7890\",\"bank_name\":\"工商银行\",\"card_type\":\"借记卡\"}}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(buildUrl("OCRNormal"))).andRespond(withSuccess(
                "{\"code\":10000,\"data\":{\"line_texts\":[\"第一行\",\"第二行\"]}}", MediaType.APPLICATION_JSON));

        // 调用，并断言
        assertEquals("{companyName=示例公司, creditCode=91110105MA01ABCD2X, legalPerson=李四, address=北京市, registerDate=2018-06-01}",
                recognize(SurveyOcrSceneEnum.BUSINESS_LICENSE).getFields().toString());
        assertEquals("{bankCardNo=6222021234567890, bankName=工商银行, cardType=借记卡}",
                recognize(SurveyOcrSceneEnum.BANK_CARD).getFields().toString());
        assertEquals("第一行\n第二行", recognize(SurveyOcrSceneEnum.GENERAL_TEXT).getRawText());
        server.verify();
    }

    @Test
    public void testRecognize_error() {
        // mock 方法
        server.expect(requestTo(buildUrl("IDCard")))
                .andRespond(withSuccess("{\"code\":50200,\"message\":\"Request Limit\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(buildUrl("IDCard"))).andRespond(withStatus(HttpStatus.UNAUTHORIZED)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"ResponseMetadata\":{\"Error\":{\"Code\":\"SignatureDoesNotMatch\",\"Message\":\"signature mismatch\"}}}"));

        // 调用，并断言异常：业务错误、签名错误
        assertServiceException(() -> recognize(SurveyOcrSceneEnum.ID_CARD), OCR_RECOGNIZE_FAILED, "Request Limit");
        assertServiceException(() -> recognize(SurveyOcrSceneEnum.ID_CARD), OCR_RECOGNIZE_FAILED, "signature mismatch");

        // 调用，并断言异常：没有配置
        config.setAccessKeyId(null);
        assertServiceException(() -> recognize(SurveyOcrSceneEnum.ID_CARD), OCR_CONFIG_INVALID, "火山引擎 OCR");
    }

    private SurveyOcrResultDTO recognize(SurveyOcrSceneEnum scene) {
        return client.recognize(new SurveyOcrRequestDTO().setScene(scene).setImageBase64("aW1n+/=="));
    }

    private static String buildUrl(String action) {
        return "https://visual.volcengineapi.com/?Action=" + action + "&Version=2020-08-26";
    }

}
