package cn.iocoder.yudao.module.survey.framework.ocr.core.client.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import cn.hutool.crypto.digest.DigestUtil;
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

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 腾讯云的 {@link SurveyOcrClient} 实现类，使用 TC3-HMAC-SHA256 签名
 *
 * @author 芋道源码
 */
public class TencentSurveyOcrClient extends AbstractSurveyOcrClient {

    private static final String SERVICE = "ocr";
    private static final String VERSION = "2018-11-19";
    private static final String ALGORITHM = "TC3-HMAC-SHA256";
    private static final String SIGNED_HEADERS = "content-type;host";

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneOffset.UTC);

    private final SurveyOcrProperties.TencentConfig config;

    public TencentSurveyOcrClient(RestTemplate restTemplate, SurveyOcrProperties.TencentConfig config) {
        super(restTemplate, SurveyOcrClientEnum.TENCENT);
        this.config = config;
    }

    @Override
    protected boolean isConfigured() {
        return StrUtil.isAllNotBlank(config.getSecretId(), config.getSecretKey());
    }

    @Override
    protected void doRecognize(SurveyOcrRequestDTO reqDTO, SurveyOcrResultDTO result) {
        // 1. 构建请求
        Map<String, Object> body = new HashMap<>();
        body.put("ImageBase64", reqDTO.getImageBase64());
        if (reqDTO.getScene() == SurveyOcrSceneEnum.ID_CARD) {
            body.put("CardSide", "FRONT");
        }
        String payload = JsonUtils.toJsonString(body);
        long timestamp = Instant.now().getEpochSecond();

        // 2. 调用，并解析结果；按字节发送，保证与签名的内容、Content-Type 一致
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-TC-Action", getAction(reqDTO.getScene()));
        headers.set("X-TC-Version", VERSION);
        headers.set("X-TC-Timestamp", String.valueOf(timestamp));
        headers.set("X-TC-Region", config.getRegion());
        headers.set(HttpHeaders.AUTHORIZATION, buildAuthorization(payload, timestamp));
        JsonNode root = execute("https://" + config.getEndpoint(), headers, payload.getBytes(StandardCharsets.UTF_8));
        JsonNode response = root.path("Response");
        if (response.has("Error")) {
            throw buildException(getErrorMessage(root));
        }
        parseResult(response, result);
    }

    @Override
    protected String getErrorMessage(JsonNode root) {
        return getText(root.path("Response").path("Error"), "Message");
    }

    /**
     * 构建 Authorization 请求头
     *
     * @param payload 请求内容
     * @param timestamp 请求时间，单位：秒
     * @return 请求头
     */
    String buildAuthorization(String payload, long timestamp) {
        // 1. 拼接规范请求串
        String canonicalRequest = "POST\n/\n\n"
                + "content-type:" + MediaType.APPLICATION_JSON_VALUE + "\nhost:" + config.getEndpoint().toLowerCase() + "\n\n"
                + SIGNED_HEADERS + "\n" + DigestUtil.sha256Hex(payload);

        // 2. 拼接待签名字符串
        String date = DATE_FORMATTER.format(Instant.ofEpochSecond(timestamp));
        String credentialScope = date + "/" + SERVICE + "/tc3_request";
        String stringToSign = ALGORITHM + "\n" + timestamp + "\n" + credentialScope + "\n"
                + DigestUtil.sha256Hex(canonicalRequest);

        // 3. 计算签名
        byte[] key = ("TC3" + config.getSecretKey()).getBytes(StandardCharsets.UTF_8);
        key = SecureUtil.hmacSha256(key).digest(date);
        key = SecureUtil.hmacSha256(key).digest(SERVICE);
        key = SecureUtil.hmacSha256(key).digest("tc3_request");
        String signature = SecureUtil.hmacSha256(key).digestHex(stringToSign);
        return ALGORITHM + " Credential=" + config.getSecretId() + "/" + credentialScope
                + ", SignedHeaders=" + SIGNED_HEADERS + ", Signature=" + signature;
    }

    private static String getAction(SurveyOcrSceneEnum scene) {
        switch (scene) {
            case ID_CARD:
                return "IDCardOCR";
            case BUSINESS_LICENSE:
                return "BizLicenseOCR";
            case BANK_CARD:
                return "BankCardOCR";
            case GENERAL_TEXT:
            default:
                return "GeneralBasicOCR";
        }
    }

    private static void parseResult(JsonNode response, SurveyOcrResultDTO result) {
        switch (result.getScene()) {
            case ID_CARD:
                result.addField(SurveyOcrFieldConstants.NAME, getText(response, "Name"))
                        .addField(SurveyOcrFieldConstants.ID_NUMBER, getText(response, "IdNum"))
                        .addField(SurveyOcrFieldConstants.GENDER, getText(response, "Sex"))
                        .addField(SurveyOcrFieldConstants.NATION, getText(response, "Nation"))
                        .addField(SurveyOcrFieldConstants.BIRTH_DATE,
                                SurveyOcrTextExtractor.normalizeDate(getText(response, "Birth")))
                        .addField(SurveyOcrFieldConstants.ADDRESS, getText(response, "Address"));
                break;
            case BUSINESS_LICENSE:
                result.addField(SurveyOcrFieldConstants.COMPANY_NAME, getText(response, "Name"))
                        .addField(SurveyOcrFieldConstants.CREDIT_CODE, getText(response, "RegNum"))
                        .addField(SurveyOcrFieldConstants.LEGAL_PERSON, getText(response, "Person"))
                        .addField(SurveyOcrFieldConstants.ADDRESS, getText(response, "Address"))
                        .addField(SurveyOcrFieldConstants.REGISTER_DATE,
                                SurveyOcrTextExtractor.normalizeDate(getText(response, "RegistrationDate", "SetDate")));
                break;
            case BANK_CARD:
                result.addField(SurveyOcrFieldConstants.BANK_CARD_NO, StrUtil.cleanBlank(getText(response, "CardNo")))
                        .addField(SurveyOcrFieldConstants.BANK_NAME, getText(response, "BankInfo"))
                        .addField(SurveyOcrFieldConstants.CARD_TYPE, getText(response, "CardType"));
                break;
            case GENERAL_TEXT:
            default:
                List<String> lines = new ArrayList<>();
                response.path("TextDetections").forEach(item -> lines.add(item.path("DetectedText").asText("")));
                fillText(result, lines);
        }
    }

}
