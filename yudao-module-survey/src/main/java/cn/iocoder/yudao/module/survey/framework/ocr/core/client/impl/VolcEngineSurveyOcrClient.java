package cn.iocoder.yudao.module.survey.framework.ocr.core.client.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.core.util.URLUtil;
import cn.hutool.crypto.SecureUtil;
import cn.hutool.crypto.digest.DigestUtil;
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
import java.util.List;

/**
 * 火山引擎的 {@link SurveyOcrClient} 实现类，使用 HMAC-SHA256 签名
 *
 * @author 芋道源码
 */
public class VolcEngineSurveyOcrClient extends AbstractSurveyOcrClient {

    private static final String SERVICE = "cv";
    private static final String VERSION = "2020-08-26";
    private static final String ALGORITHM = "HMAC-SHA256";
    private static final String SIGNED_HEADERS = "content-type;host;x-content-sha256;x-date";

    /**
     * 成功的状态码
     */
    private static final int CODE_SUCCESS = 10000;

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
            .withZone(ZoneOffset.UTC);

    private final SurveyOcrProperties.VolcEngineConfig config;

    public VolcEngineSurveyOcrClient(RestTemplate restTemplate, SurveyOcrProperties.VolcEngineConfig config) {
        super(restTemplate, SurveyOcrClientEnum.VOLCENGINE);
        this.config = config;
    }

    @Override
    protected boolean isConfigured() {
        return StrUtil.isAllNotBlank(config.getAccessKeyId(), config.getSecretAccessKey());
    }

    @Override
    protected void doRecognize(SurveyOcrRequestDTO reqDTO, SurveyOcrResultDTO result) {
        // 1. 构建请求；Base64 中的 + / = 需要编码
        String query = "Action=" + getAction(reqDTO.getScene()) + "&Version=" + VERSION;
        String payload = "image_base64=" + URLUtil.encodeAll(reqDTO.getImageBase64());
        String requestDate = DATE_FORMATTER.format(Instant.now());

        // 2. 调用，并解析结果；按字节发送，保证与签名的内容、Content-Type 一致
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        headers.set("X-Date", requestDate);
        headers.set("X-Content-Sha256", DigestUtil.sha256Hex(payload));
        headers.set(HttpHeaders.AUTHORIZATION, buildAuthorization(query, payload, requestDate));
        JsonNode root = execute("https://" + config.getEndpoint() + "/?" + query, headers,
                payload.getBytes(StandardCharsets.UTF_8));
        if (root.path("code").asInt() != CODE_SUCCESS) {
            throw buildException(getErrorMessage(root));
        }
        parseResult(root.path("data"), result);
    }

    @Override
    protected String getErrorMessage(JsonNode root) {
        // 业务错误在 message；签名等网关错误在 ResponseMetadata
        String message = getText(root, "message");
        return message != null ? message : getText(root.path("ResponseMetadata").path("Error"), "Message");
    }

    /**
     * 构建 Authorization 请求头
     *
     * @param query 查询参数，需按参数名排序
     * @param payload 请求内容
     * @param requestDate 请求时间，格式为 yyyyMMdd'T'HHmmss'Z'
     * @return 请求头
     */
    String buildAuthorization(String query, String payload, String requestDate) {
        // 1. 拼接规范请求串
        String payloadHash = DigestUtil.sha256Hex(payload);
        String canonicalRequest = "POST\n/\n" + query + "\n"
                + "content-type:" + MediaType.APPLICATION_FORM_URLENCODED_VALUE + "\nhost:" + config.getEndpoint() + "\n"
                + "x-content-sha256:" + payloadHash + "\nx-date:" + requestDate + "\n\n"
                + SIGNED_HEADERS + "\n" + payloadHash;

        // 2. 拼接待签名字符串
        String date = StrUtil.subPre(requestDate, 8);
        String credentialScope = date + "/" + config.getRegion() + "/" + SERVICE + "/request";
        String stringToSign = ALGORITHM + "\n" + requestDate + "\n" + credentialScope + "\n"
                + DigestUtil.sha256Hex(canonicalRequest);

        // 3. 计算签名
        byte[] key = config.getSecretAccessKey().getBytes(StandardCharsets.UTF_8);
        key = SecureUtil.hmacSha256(key).digest(date);
        key = SecureUtil.hmacSha256(key).digest(config.getRegion());
        key = SecureUtil.hmacSha256(key).digest(SERVICE);
        key = SecureUtil.hmacSha256(key).digest("request");
        String signature = SecureUtil.hmacSha256(key).digestHex(stringToSign);
        return ALGORITHM + " Credential=" + config.getAccessKeyId() + "/" + credentialScope
                + ", SignedHeaders=" + SIGNED_HEADERS + ", Signature=" + signature;
    }

    private static String getAction(SurveyOcrSceneEnum scene) {
        switch (scene) {
            case ID_CARD:
                return "IDCard";
            case BUSINESS_LICENSE:
                return "License";
            case BANK_CARD:
                return "BankCard";
            case GENERAL_TEXT:
            default:
                return "OCRNormal";
        }
    }

    private static void parseResult(JsonNode data, SurveyOcrResultDTO result) {
        switch (result.getScene()) {
            case ID_CARD:
                JsonNode front = data.path("card_front");
                result.addField(SurveyOcrFieldConstants.NAME, getText(front, "name"))
                        .addField(SurveyOcrFieldConstants.ID_NUMBER, getText(front, "id_number"))
                        .addField(SurveyOcrFieldConstants.GENDER, getText(front, "gender", "sex"))
                        .addField(SurveyOcrFieldConstants.NATION, getText(front, "ethnicity", "nation"))
                        .addField(SurveyOcrFieldConstants.BIRTH_DATE,
                                SurveyOcrTextExtractor.normalizeDate(getText(front, "birth", "date_of_birth")))
                        .addField(SurveyOcrFieldConstants.ADDRESS, getText(front, "address", "domicile"));
                break;
            case BUSINESS_LICENSE:
                result.addField(SurveyOcrFieldConstants.COMPANY_NAME, getText(data, "name"))
                        .addField(SurveyOcrFieldConstants.CREDIT_CODE, getText(data, "credit_code"))
                        .addField(SurveyOcrFieldConstants.LEGAL_PERSON, getText(data, "legal_person"))
                        .addField(SurveyOcrFieldConstants.ADDRESS, getText(data, "address"))
                        .addField(SurveyOcrFieldConstants.REGISTER_DATE,
                                SurveyOcrTextExtractor.normalizeDate(getText(data, "establish_date", "register_date")));
                break;
            case BANK_CARD:
                result.addField(SurveyOcrFieldConstants.BANK_CARD_NO, StrUtil.cleanBlank(getText(data, "number")))
                        .addField(SurveyOcrFieldConstants.BANK_NAME, getText(data, "bank_name"))
                        .addField(SurveyOcrFieldConstants.CARD_TYPE, getText(data, "card_type"));
                break;
            case GENERAL_TEXT:
            default:
                List<String> lines = new ArrayList<>();
                data.path("line_texts").forEach(item -> lines.add(item.asText("")));
                fillText(result, lines);
        }
    }

}
