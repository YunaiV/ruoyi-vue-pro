package cn.iocoder.yudao.module.survey.framework.ocr.core.client.impl;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.survey.enums.ocr.SurveyOcrFieldConstants;
import cn.iocoder.yudao.module.survey.enums.ocr.SurveyOcrSceneEnum;
import cn.iocoder.yudao.module.survey.framework.ocr.config.SurveyOcrProperties;
import cn.iocoder.yudao.module.survey.framework.ocr.core.client.SurveyOcrClient;
import cn.iocoder.yudao.module.survey.framework.ocr.core.client.dto.SurveyOcrRequestDTO;
import cn.iocoder.yudao.module.survey.framework.ocr.core.client.dto.SurveyOcrResultDTO;
import cn.iocoder.yudao.module.survey.framework.ocr.core.client.util.SurveyOcrTextExtractor;
import cn.iocoder.yudao.module.survey.framework.ocr.core.enums.SurveyOcrClientEnum;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestTemplate;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * 阿里云市场的 {@link SurveyOcrClient} 实现类，各场景对应不同的商品接口，共用 AppCode 鉴权
 *
 * @author 芋道源码
 */
public class AliyunSurveyOcrClient extends AbstractSurveyOcrClient {

    private final SurveyOcrProperties.AliyunConfig config;

    public AliyunSurveyOcrClient(RestTemplate restTemplate, SurveyOcrProperties.AliyunConfig config) {
        super(restTemplate, SurveyOcrClientEnum.ALIYUN);
        this.config = config;
    }

    @Override
    protected boolean isConfigured() {
        return StrUtil.isNotBlank(config.getAppCode());
    }

    @Override
    protected void doRecognize(SurveyOcrRequestDTO reqDTO, SurveyOcrResultDTO result) {
        // 1. 构建请求；通用文字与证照接口的图片参数名不同
        Map<String, Object> body = new HashMap<>();
        body.put(reqDTO.getScene() == SurveyOcrSceneEnum.GENERAL_TEXT ? "img" : "image", reqDTO.getImageBase64());
        if (reqDTO.getScene() == SurveyOcrSceneEnum.ID_CARD) {
            body.put("configure", Collections.singletonMap("side", "face"));
        }

        // 2. 调用，并解析结果
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set(HttpHeaders.AUTHORIZATION, "APPCODE " + config.getAppCode());
        JsonNode root = execute(getUrl(reqDTO.getScene()), headers, JsonUtils.toJsonByte(body));
        if (root.has("error_code") || !root.path("success").asBoolean(true)) {
            throw buildException(getErrorMessage(root));
        }
        parseResult(root, result);
    }

    @Override
    protected String getErrorMessage(JsonNode root) {
        return getText(root, "error_msg", "message", "msg");
    }

    private String getUrl(SurveyOcrSceneEnum scene) {
        switch (scene) {
            case ID_CARD:
                return config.getIdCardUrl();
            case BUSINESS_LICENSE:
                return config.getBusinessLicenseUrl();
            case BANK_CARD:
                return config.getBankCardUrl();
            case GENERAL_TEXT:
            default:
                return config.getGeneralTextUrl();
        }
    }

    private static void parseResult(JsonNode root, SurveyOcrResultDTO result) {
        switch (result.getScene()) {
            case ID_CARD:
                result.addField(SurveyOcrFieldConstants.NAME, getText(root, "name"))
                        .addField(SurveyOcrFieldConstants.ID_NUMBER, getText(root, "num"))
                        .addField(SurveyOcrFieldConstants.GENDER, getText(root, "sex"))
                        .addField(SurveyOcrFieldConstants.NATION, getText(root, "nationality"))
                        .addField(SurveyOcrFieldConstants.BIRTH_DATE,
                                SurveyOcrTextExtractor.normalizeDate(getText(root, "birth")))
                        .addField(SurveyOcrFieldConstants.ADDRESS, getText(root, "address"));
                break;
            case BUSINESS_LICENSE:
                result.addField(SurveyOcrFieldConstants.COMPANY_NAME, getText(root, "name"))
                        .addField(SurveyOcrFieldConstants.CREDIT_CODE, getText(root, "reg_num"))
                        .addField(SurveyOcrFieldConstants.LEGAL_PERSON, getText(root, "person"))
                        .addField(SurveyOcrFieldConstants.ADDRESS, getText(root, "address"))
                        .addField(SurveyOcrFieldConstants.REGISTER_DATE,
                                SurveyOcrTextExtractor.normalizeDate(getText(root, "establish_date")));
                break;
            case BANK_CARD:
                result.addField(SurveyOcrFieldConstants.BANK_CARD_NO, StrUtil.cleanBlank(getText(root, "card_num")))
                        .addField(SurveyOcrFieldConstants.BANK_NAME, getText(root, "bank_name"))
                        .addField(SurveyOcrFieldConstants.CARD_TYPE, getText(root, "card_type"));
                break;
            case GENERAL_TEXT:
            default:
                fillText(result, Collections.singletonList(root.path("content").asText("")));
        }
    }

}
