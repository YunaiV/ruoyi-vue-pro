package cn.iocoder.yudao.module.survey.framework.ocr.core.client.impl;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.survey.framework.ocr.config.SurveyOcrProperties;
import cn.iocoder.yudao.module.survey.framework.ocr.core.client.SurveyOcrClient;
import cn.iocoder.yudao.module.survey.framework.ocr.core.client.dto.SurveyOcrRequestDTO;
import cn.iocoder.yudao.module.survey.framework.ocr.core.client.dto.SurveyOcrResultDTO;
import cn.iocoder.yudao.module.survey.framework.ocr.core.client.util.SurveyOcrTextExtractor;
import cn.iocoder.yudao.module.survey.framework.ocr.core.enums.SurveyOcrClientEnum;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * DeepSeek 的 {@link SurveyOcrClient} 实现类，接口只返回文本，由 {@link SurveyOcrTextExtractor} 提取证照字段
 *
 * 文档：<a href="https://api-docs.deepseek.com/api/ocr/">OCR</a>
 *
 * @author 芋道源码
 */
public class DeepSeekSurveyOcrClient extends AbstractSurveyOcrClient {

    private static final String PATH = "/v1/tools/ocr";

    private final SurveyOcrProperties.DeepSeekConfig config;

    public DeepSeekSurveyOcrClient(RestTemplate restTemplate, SurveyOcrProperties.DeepSeekConfig config) {
        super(restTemplate, SurveyOcrClientEnum.DEEPSEEK);
        this.config = config;
    }

    @Override
    protected boolean isConfigured() {
        return StrUtil.isNotBlank(config.getApiKey());
    }

    @Override
    protected void doRecognize(SurveyOcrRequestDTO reqDTO, SurveyOcrResultDTO result) {
        // 1. 构建请求；接口只接受 purpose、file 两个参数，且文件需要带文件名
        HttpHeaders fileHeaders = new HttpHeaders();
        fileHeaders.setContentType(MediaType.parseMediaType(reqDTO.getMimeType()));
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("purpose", config.getPurpose());
        form.add("file", new HttpEntity<>(new ByteArrayResource(reqDTO.getImageBytes()) {

            @Override
            public String getFilename() {
                return "image." + StrUtil.subAfter(reqDTO.getMimeType(), '/', true);
            }

        }, fileHeaders));

        // 2. 调用，并解析结果
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        headers.setBearerAuth(config.getApiKey());
        JsonNode root = execute(StrUtil.removeSuffix(config.getBaseUrl(), "/") + PATH, headers, form);
        if (root.hasNonNull("error")) {
            throw buildException(getErrorMessage(root));
        }
        List<String> texts = new ArrayList<>();
        root.path("pages").forEach(page -> texts.add(page.path("text").asText("")));
        String text = String.join("\n", texts);
        result.setRawText(text);
        SurveyOcrTextExtractor.extract(result.getScene(), text).forEach(result::addField);
    }

    @Override
    protected String getErrorMessage(JsonNode root) {
        return getText(root.path("error"), "message");
    }

}
