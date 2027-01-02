package cn.iocoder.yudao.module.survey.framework.ocr.core.client.impl;

import cn.hutool.core.util.StrUtil;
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
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * 百度智能云的 {@link SurveyOcrClient} 实现类
 *
 * 新版 API Key 直接放在请求头；旧版应用需要先换取 access_token，并在过期前复用
 *
 * @author 芋道源码
 */
public class BaiduSurveyOcrClient extends AbstractSurveyOcrClient {

    /**
     * 新版 API Key 的前缀
     */
    private static final String BEARER_KEY_PREFIX = "bce-v3/";
    /**
     * access_token 的默认有效期，单位：秒
     */
    private static final long DEFAULT_TOKEN_EXPIRES_IN = 2592000L;
    /**
     * access_token 提前刷新的时间，单位：秒
     */
    private static final long TOKEN_REFRESH_AHEAD = 300L;
    /**
     * access_token 的最短缓存时间，单位：秒
     */
    private static final long TOKEN_MIN_CACHE = 60L;

    private final SurveyOcrProperties.BaiduConfig config;

    private String accessToken;
    private Instant accessTokenExpireTime;

    public BaiduSurveyOcrClient(RestTemplate restTemplate, SurveyOcrProperties.BaiduConfig config) {
        super(restTemplate, SurveyOcrClientEnum.BAIDU);
        this.config = config;
    }

    @Override
    protected boolean isConfigured() {
        return StrUtil.isNotBlank(config.getApiKey()) && (isBearerKey() || StrUtil.isNotBlank(config.getSecretKey()));
    }

    @Override
    protected void doRecognize(SurveyOcrRequestDTO reqDTO, SurveyOcrResultDTO result) {
        // 1. 构建请求
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("image", reqDTO.getImageBase64());
        if (reqDTO.getScene() == SurveyOcrSceneEnum.ID_CARD) {
            form.add("id_card_side", "front");
        }
        String baseUrl = StrUtil.removeSuffix(config.getBaseUrl(), "/");
        String url = baseUrl + getPath(reqDTO.getScene());
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

        // 2. 调用，并解析结果
        JsonNode root;
        if (isBearerKey()) {
            headers.setBearerAuth(config.getApiKey());
            root = execute(url, headers, form);
        } else {
            root = execute(url + "?access_token={accessToken}", headers, form, getAccessToken(baseUrl));
        }
        if (root.has("error_code")) {
            throw buildException(getErrorMessage(root));
        }
        parseResult(root, result);
    }

    @Override
    protected String getErrorMessage(JsonNode root) {
        return getText(root, "error_msg", "error_description");
    }

    private boolean isBearerKey() {
        return StrUtil.startWith(config.getApiKey(), BEARER_KEY_PREFIX);
    }

    private synchronized String getAccessToken(String baseUrl) {
        if (accessToken != null && Instant.now().isBefore(accessTokenExpireTime)) {
            return accessToken;
        }
        JsonNode root = execute(baseUrl + "/oauth/2.0/token?grant_type=client_credentials"
                + "&client_id={apiKey}&client_secret={secretKey}", new HttpHeaders(), null, config.getApiKey(), config.getSecretKey());
        String token = getText(root, "access_token");
        if (token == null) {
            throw buildException(getErrorMessage(root));
        }
        long expiresIn = root.path("expires_in").asLong(DEFAULT_TOKEN_EXPIRES_IN);
        accessToken = token;
        accessTokenExpireTime = Instant.now().plusSeconds(Math.max(TOKEN_MIN_CACHE, expiresIn - TOKEN_REFRESH_AHEAD));
        return token;
    }

    private static String getPath(SurveyOcrSceneEnum scene) {
        switch (scene) {
            case ID_CARD:
                return "/rest/2.0/ocr/v1/idcard";
            case BUSINESS_LICENSE:
                return "/rest/2.0/ocr/v1/business_license";
            case BANK_CARD:
                return "/rest/2.0/ocr/v1/bankcard";
            case GENERAL_TEXT:
            default:
                return "/rest/2.0/ocr/v1/accurate_basic";
        }
    }

    private static void parseResult(JsonNode root, SurveyOcrResultDTO result) {
        JsonNode words = root.path("words_result");
        switch (result.getScene()) {
            case ID_CARD:
                result.addField(SurveyOcrFieldConstants.NAME, getWords(words, "姓名"))
                        .addField(SurveyOcrFieldConstants.ID_NUMBER, getWords(words, "公民身份号码"))
                        .addField(SurveyOcrFieldConstants.GENDER, getWords(words, "性别"))
                        .addField(SurveyOcrFieldConstants.NATION, getWords(words, "民族"))
                        .addField(SurveyOcrFieldConstants.BIRTH_DATE,
                                SurveyOcrTextExtractor.normalizeDate(getWords(words, "出生")))
                        .addField(SurveyOcrFieldConstants.ADDRESS, getWords(words, "住址"));
                break;
            case BUSINESS_LICENSE:
                result.addField(SurveyOcrFieldConstants.COMPANY_NAME, getWords(words, "单位名称"))
                        .addField(SurveyOcrFieldConstants.CREDIT_CODE, getWords(words, "社会信用代码"))
                        .addField(SurveyOcrFieldConstants.LEGAL_PERSON, getWords(words, "法人"))
                        .addField(SurveyOcrFieldConstants.ADDRESS, getWords(words, "地址"))
                        .addField(SurveyOcrFieldConstants.REGISTER_DATE,
                                SurveyOcrTextExtractor.normalizeDate(getWords(words, "成立日期")));
                break;
            case BANK_CARD:
                JsonNode card = root.path("result");
                result.addField(SurveyOcrFieldConstants.BANK_CARD_NO, StrUtil.cleanBlank(getText(card, "bank_card_number")))
                        .addField(SurveyOcrFieldConstants.BANK_NAME, getText(card, "bank_name"))
                        .addField(SurveyOcrFieldConstants.CARD_TYPE, getCardTypeName(card.path("bank_card_type").asInt()));
                break;
            case GENERAL_TEXT:
            default:
                List<String> lines = new ArrayList<>();
                words.forEach(item -> lines.add(item.path("words").asText("")));
                fillText(result, lines);
        }
    }

    /**
     * 获得证照字段的内容；百度对未识别到的字段返回「无」
     */
    private static String getWords(JsonNode words, String name) {
        String text = getText(words.path(name), "words");
        return "无".equals(text) ? null : text;
    }

    private static String getCardTypeName(int type) {
        switch (type) {
            case 1:
                return "借记卡";
            case 2:
                return "贷记卡";
            case 3:
                return "准贷记卡";
            case 4:
                return "预付费卡";
            default:
                return null; // 0 为不能识别
        }
    }

}
