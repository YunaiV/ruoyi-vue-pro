package cn.iocoder.yudao.module.survey.framework.ocr.core.client.impl;

import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.module.survey.enums.ocr.SurveyOcrSceneEnum;
import cn.iocoder.yudao.module.survey.framework.ocr.config.SurveyOcrProperties;
import cn.iocoder.yudao.module.survey.framework.ocr.core.client.dto.SurveyOcrRequestDTO;
import cn.iocoder.yudao.module.survey.framework.ocr.core.client.dto.SurveyOcrResultDTO;
import cn.iocoder.yudao.module.survey.framework.ocr.core.enums.SurveyOcrClientEnum;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.OCR_CONFIG_INVALID;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.OCR_RECOGNIZE_FAILED;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

/**
 * {@link BaiduSurveyOcrClient} 的单元测试类，不发送真实请求
 *
 * @author 芋道源码
 */
public class BaiduSurveyOcrClientTest {

    private static final String URL = "https://aip.baidubce.com/rest/2.0/ocr/v1/";

    private final SurveyOcrProperties.BaiduConfig config = new SurveyOcrProperties.BaiduConfig();

    private MockRestServiceServer server;
    private BaiduSurveyOcrClient client;

    @BeforeEach
    public void setUp() {
        RestTemplate restTemplate = new RestTemplate();
        server = MockRestServiceServer.bindTo(restTemplate).build();
        client = new BaiduSurveyOcrClient(restTemplate, config.setApiKey("bce-v3/test"));
    }

    @Test
    public void testRecognize_bearer() {
        // mock 方法
        server.expect(requestTo(URL + "idcard")).andExpect(header("Authorization", "Bearer bce-v3/test"))
                .andExpect(content().formDataContains(MapUtil.builder("image", "aW1n+/==").put("id_card_side", "front").build()))
                .andRespond(withSuccess("{\"words_result\":{\"姓名\":{\"words\":\"张三\"},\"公民身份号码\":{\"words\":\"110101199001011234\"},"
                        + "\"性别\":{\"words\":\"男\"},\"民族\":{\"words\":\"汉\"},\"出生\":{\"words\":\"19900101\"},"
                        + "\"住址\":{\"words\":\"北京市朝阳区\"}}}", MediaType.APPLICATION_JSON));

        // 调用
        SurveyOcrResultDTO result = recognize(SurveyOcrSceneEnum.ID_CARD);
        // 断言
        assertEquals(SurveyOcrClientEnum.BAIDU, result.getClient());
        assertEquals("{name=张三, idNumber=110101199001011234, gender=男, nation=汉, birthDate=1990-01-01, address=北京市朝阳区}",
                result.getFields().toString());
        server.verify();
    }

    @Test
    public void testRecognize_accessToken() {
        // mock 方法：access_token 只获取一次
        config.setApiKey("id").setSecretKey("a+b");
        server.expect(ExpectedCount.once(), requestTo("https://aip.baidubce.com/oauth/2.0/token"
                        + "?grant_type=client_credentials&client_id=id&client_secret=a%2Bb"))
                .andRespond(withSuccess("{\"access_token\":\"token\",\"expires_in\":2592000}", MediaType.APPLICATION_JSON));
        server.expect(ExpectedCount.twice(), requestTo(URL + "bankcard?access_token=token"))
                .andExpect(headerDoesNotExist("Authorization"))
                .andRespond(withSuccess("{\"result\":{\"bank_card_number\":\"6222 0212 3456 7890 123\","
                        + "\"bank_name\":\"工商银行\",\"bank_card_type\":1}}", MediaType.APPLICATION_JSON));

        // 调用
        recognize(SurveyOcrSceneEnum.BANK_CARD);
        SurveyOcrResultDTO result = recognize(SurveyOcrSceneEnum.BANK_CARD);
        // 断言
        assertEquals("{bankCardNo=6222021234567890123, bankName=工商银行, cardType=借记卡}", result.getFields().toString());
        server.verify();
    }

    @Test
    public void testRecognize_businessLicense() {
        // mock 方法：没有识别到的字段返回「无」
        server.expect(requestTo(URL + "business_license"))
                .andRespond(withSuccess("{\"words_result\":{\"单位名称\":{\"words\":\"示例公司\"},\"社会信用代码\":{\"words\":\"91110105MA01ABCD2X\"},"
                        + "\"法人\":{\"words\":\"无\"},\"地址\":{\"words\":\"北京市\"},\"成立日期\":{\"words\":\"2018年06月01日\"}}}",
                        MediaType.APPLICATION_JSON));

        // 调用，并断言
        assertEquals("{companyName=示例公司, creditCode=91110105MA01ABCD2X, address=北京市, registerDate=2018-06-01}",
                recognize(SurveyOcrSceneEnum.BUSINESS_LICENSE).getFields().toString());
    }

    @Test
    public void testRecognize_generalText() {
        // mock 方法
        server.expect(requestTo(URL + "accurate_basic"))
                .andRespond(withSuccess("{\"words_result\":[{\"words\":\"第一行\"},{\"words\":\"第二行\"}]}", MediaType.APPLICATION_JSON));

        // 调用
        SurveyOcrResultDTO result = recognize(SurveyOcrSceneEnum.GENERAL_TEXT);
        // 断言
        assertEquals("第一行\n第二行", result.getRawText());
        assertEquals("第一行\n第二行", result.getFields().get("text"));
    }

    @Test
    public void testRecognize_error() {
        // mock 方法
        server.expect(requestTo(URL + "idcard"))
                .andRespond(withSuccess("{\"error_code\":17,\"error_msg\":\"Open api daily request limit reached\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(URL + "idcard")).andRespond(withStatus(HttpStatus.BAD_GATEWAY).body("<html></html>"));
        server.expect(requestTo(URL + "idcard")).andRespond(withSuccess());

        // 调用，并断言异常：业务错误、网关错误、内容为空
        assertServiceException(() -> recognize(SurveyOcrSceneEnum.ID_CARD), OCR_RECOGNIZE_FAILED, "Open api daily request limit reached");
        assertServiceException(() -> recognize(SurveyOcrSceneEnum.ID_CARD), OCR_RECOGNIZE_FAILED, "百度智能云 OCR 调用异常");
        assertServiceException(() -> recognize(SurveyOcrSceneEnum.ID_CARD), OCR_RECOGNIZE_FAILED, "百度智能云 OCR 返回内容为空");
    }

    @Test
    public void testRecognize_configInvalid() {
        // 调用，并断言异常：没有 API Key
        config.setApiKey(null);
        assertServiceException(() -> recognize(SurveyOcrSceneEnum.ID_CARD), OCR_CONFIG_INVALID, "百度智能云 OCR");

        // 调用，并断言异常：旧版应用缺少 Secret Key
        config.setApiKey("id");
        assertServiceException(() -> recognize(SurveyOcrSceneEnum.ID_CARD), OCR_CONFIG_INVALID, "百度智能云 OCR");
    }

    private SurveyOcrResultDTO recognize(SurveyOcrSceneEnum scene) {
        return client.recognize(new SurveyOcrRequestDTO().setScene(scene).setImageBase64("aW1n+/=="));
    }

}
