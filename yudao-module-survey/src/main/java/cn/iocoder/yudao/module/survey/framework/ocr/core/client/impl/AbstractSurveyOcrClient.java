package cn.iocoder.yudao.module.survey.framework.ocr.core.client.impl;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.survey.enums.ocr.SurveyOcrFieldConstants;
import cn.iocoder.yudao.module.survey.framework.ocr.core.client.SurveyOcrClient;
import cn.iocoder.yudao.module.survey.framework.ocr.core.client.dto.SurveyOcrRequestDTO;
import cn.iocoder.yudao.module.survey.framework.ocr.core.client.dto.SurveyOcrResultDTO;
import cn.iocoder.yudao.module.survey.framework.ocr.core.enums.SurveyOcrClientEnum;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.OCR_CONFIG_INVALID;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.OCR_RECOGNIZE_FAILED;

/**
 * 云服务商 {@link SurveyOcrClient} 的抽象类，统一处理密钥校验与调用异常
 *
 * @author 芋道源码
 */
@Slf4j
@RequiredArgsConstructor
public abstract class AbstractSurveyOcrClient implements SurveyOcrClient {

    private final RestTemplate restTemplate;
    private final SurveyOcrClientEnum client;

    @Override
    public SurveyOcrResultDTO recognize(SurveyOcrRequestDTO reqDTO) {
        // 1. 校验密钥
        if (!isConfigured()) {
            throw exception(OCR_CONFIG_INVALID, client.getName());
        }

        // 2. 调用服务商；日志只记录异常类型与状态码，避免泄露密钥与证照信息
        try {
            SurveyOcrResultDTO result = new SurveyOcrResultDTO().setScene(reqDTO.getScene()).setClient(client);
            doRecognize(reqDTO, result);
            return result;
        } catch (ServiceException ex) {
            log.warn("[recognize][client({}) scene({}) 识别失败，原因({})]", client, reqDTO.getScene(), ex.getMessage());
            throw ex;
        } catch (RestClientResponseException ex) {
            log.warn("[recognize][client({}) scene({}) 返回状态码({})]", client, reqDTO.getScene(), getStatus(ex));
            String message = parseErrorMessage(ex.getResponseBodyAsByteArray());
            throw exception(OCR_RECOGNIZE_FAILED, StrUtil.blankToDefault(message, client.getName() + " 调用异常"));
        } catch (RuntimeException ex) {
            log.warn("[recognize][client({}) scene({}) 调用异常({})]", client, reqDTO.getScene(), ex.getClass().getName());
            throw exception(OCR_RECOGNIZE_FAILED, client.getName() + " 调用异常");
        }
    }

    /**
     * 密钥是否配置完整
     */
    protected abstract boolean isConfigured();

    /**
     * 调用服务商识别
     *
     * @param reqDTO 识别请求
     * @param result 识别结果，由实现类填充文本与字段
     */
    protected abstract void doRecognize(SurveyOcrRequestDTO reqDTO, SurveyOcrResultDTO result);

    /**
     * 从失败的响应中，解析服务商的错误信息
     *
     * @param root 响应内容
     * @return 错误信息，没有时返回空
     */
    protected abstract String getErrorMessage(JsonNode root);

    private String parseErrorMessage(byte[] body) {
        try {
            return getErrorMessage(JsonUtils.parseTree(body));
        } catch (RuntimeException ex) {
            return null; // 响应不是 JSON，例如网关返回的 HTML
        }
    }

    /**
     * 获得响应的状态码；非标准的状态码没有对应的枚举，使用响应的状态描述
     */
    private static Object getStatus(RestClientResponseException ex) {
        return ex instanceof HttpStatusCodeException ? ((HttpStatusCodeException) ex).getStatusCode().value() : ex.getStatusText();
    }

    /**
     * 发送 POST 请求，并将响应解析为 JSON
     *
     * 按字节读取，避免响应没有声明编码时中文乱码
     *
     * @param url 请求地址，可以包含 {name} 占位符
     * @param headers 请求头
     * @param requestBody 请求内容，可为空
     * @param uriVariables 占位符的值，会对 + / = 等特殊字符编码
     * @return 响应内容
     */
    protected JsonNode execute(String url, HttpHeaders headers, Object requestBody, Object... uriVariables) {
        // RestTemplate 默认不编码占位符中的 +，因此自行构建地址
        URI uri = UriComponentsBuilder.fromUriString(url).encode().buildAndExpand(uriVariables).toUri();
        byte[] body = restTemplate.exchange(uri, HttpMethod.POST, new HttpEntity<>(requestBody, headers), byte[].class).getBody();
        if (body == null || body.length == 0) {
            throw exception(OCR_RECOGNIZE_FAILED, client.getName() + " 返回内容为空");
        }
        return JsonUtils.parseTree(body);
    }

    /**
     * 抛出服务商返回的错误
     *
     * @param message 错误信息
     */
    protected RuntimeException buildException(String message) {
        return exception(OCR_RECOGNIZE_FAILED, StrUtil.blankToDefault(message, client.getName() + " 返回错误"));
    }

    /**
     * 填充通用文字的识别结果
     *
     * @param result 识别结果
     * @param lines 各行文字
     */
    protected static void fillText(SurveyOcrResultDTO result, List<String> lines) {
        String text = String.join("\n", lines);
        result.setRawText(text).addField(SurveyOcrFieldConstants.TEXT, text);
    }

    /**
     * 获得文本，依次读取各字段，返回首个非空内容
     *
     * @param node 节点
     * @param names 字段名
     * @return 文本，都为空时返回空
     */
    protected static String getText(JsonNode node, String... names) {
        for (String name : names) {
            String text = node.path(name).asText("");
            if (StrUtil.isNotBlank(text)) {
                return text;
            }
        }
        return null;
    }

}
