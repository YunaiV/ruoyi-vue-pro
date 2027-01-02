package cn.iocoder.yudao.module.survey.framework.ocr.core.client.impl;

import cn.iocoder.yudao.module.survey.enums.ocr.SurveyOcrSceneEnum;
import cn.iocoder.yudao.module.survey.framework.ocr.config.SurveyOcrProperties;
import cn.iocoder.yudao.module.survey.framework.ocr.core.client.dto.SurveyOcrRequestDTO;
import cn.iocoder.yudao.module.survey.framework.ocr.core.client.dto.SurveyOcrResultDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.OCR_CONFIG_INVALID;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.OCR_RECOGNIZE_FAILED;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * {@link AliyunSurveyOcrClient} 的单元测试类，不发送真实请求
 *
 * @author 芋道源码
 */
public class AliyunSurveyOcrClientTest {

    private final SurveyOcrProperties.AliyunConfig config = new SurveyOcrProperties.AliyunConfig();

    private MockRestServiceServer server;
    private AliyunSurveyOcrClient client;

    @BeforeEach
    public void setUp() {
        RestTemplate restTemplate = new RestTemplate();
        server = MockRestServiceServer.bindTo(restTemplate).build();
        client = new AliyunSurveyOcrClient(restTemplate, config.setAppCode("test"));
    }

    @Test
    public void testRecognize_idCard() {
        // mock 方法：响应没有声明编码
        server.expect(requestTo(config.getIdCardUrl())).andExpect(header("Authorization", "APPCODE test"))
                .andExpect(content().json("{\"image\":\"aW1n\",\"configure\":{\"side\":\"face\"}}"))
                .andRespond(withSuccess(("{\"name\":\"张三\",\"num\":\"110101199001011234\",\"sex\":\"男\",\"nationality\":\"汉\","
                        + "\"birth\":\"19900101\",\"address\":\"北京市朝阳区\",\"success\":true}").getBytes(StandardCharsets.UTF_8),
                        MediaType.TEXT_PLAIN));

        // 调用，并断言
        assertEquals("{name=张三, idNumber=110101199001011234, gender=男, nation=汉, birthDate=1990-01-01, address=北京市朝阳区}",
                recognize(SurveyOcrSceneEnum.ID_CARD).getFields().toString());
        server.verify();
    }

    @Test
    public void testRecognize_otherScene() {
        // mock 方法
        server.expect(requestTo(config.getBusinessLicenseUrl())).andExpect(content().json("{\"image\":\"aW1n\"}"))
                .andRespond(withSuccess("{\"name\":\"示例公司\",\"reg_num\":\"91110105MA01ABCD2X\",\"person\":\"李四\","
                        + "\"address\":\"北京市\",\"establish_date\":\"20180601\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(config.getBankCardUrl())).andExpect(content().json("{\"image\":\"aW1n\"}"))
                .andRespond(withSuccess("{\"card_num\":\"6222 0212 3456 7890\",\"bank_name\":\"工商银行\",\"card_type\":\"借记卡\"}",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo(config.getGeneralTextUrl())).andExpect(content().json("{\"img\":\"aW1n\"}"))
                .andRespond(withSuccess("{\"content\":\"第一行\\n第二行\"}", MediaType.APPLICATION_JSON));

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
        server.expect(requestTo(config.getIdCardUrl()))
                .andRespond(withSuccess("{\"success\":false,\"message\":\"图片模糊\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(config.getIdCardUrl())).andRespond(withStatus(HttpStatus.FORBIDDEN));

        // 调用，并断言异常：识别失败、AppCode 无效
        assertServiceException(() -> recognize(SurveyOcrSceneEnum.ID_CARD), OCR_RECOGNIZE_FAILED, "图片模糊");
        assertServiceException(() -> recognize(SurveyOcrSceneEnum.ID_CARD), OCR_RECOGNIZE_FAILED, "阿里云市场 OCR 调用异常");

        // 调用，并断言异常：没有配置
        config.setAppCode("");
        assertServiceException(() -> recognize(SurveyOcrSceneEnum.ID_CARD), OCR_CONFIG_INVALID, "阿里云市场 OCR");
    }

    private SurveyOcrResultDTO recognize(SurveyOcrSceneEnum scene) {
        return client.recognize(new SurveyOcrRequestDTO().setScene(scene).setImageBase64("aW1n"));
    }

}
