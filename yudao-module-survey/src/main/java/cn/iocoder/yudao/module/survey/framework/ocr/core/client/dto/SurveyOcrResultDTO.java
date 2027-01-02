package cn.iocoder.yudao.module.survey.framework.ocr.core.client.dto;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.survey.enums.ocr.SurveyOcrFieldConstants;
import cn.iocoder.yudao.module.survey.enums.ocr.SurveyOcrSceneEnum;
import cn.iocoder.yudao.module.survey.framework.ocr.core.enums.SurveyOcrClientEnum;
import lombok.Data;
import lombok.ToString;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 问卷 OCR 识别 Response DTO
 *
 * @author 芋道源码
 */
@Data
public class SurveyOcrResultDTO {

    /**
     * 识别场景
     */
    private SurveyOcrSceneEnum scene;
    /**
     * 识别使用的客户端
     */
    private SurveyOcrClientEnum client;

    /**
     * 原始识别文本；服务商只返回结构化字段时为空
     */
    @ToString.Exclude // 避免打印日志时，泄露证照信息
    private String rawText;
    /**
     * 识别出的字段，不包含未识别到的字段
     *
     * Key 参见 {@link SurveyOcrFieldConstants}
     */
    @ToString.Exclude // 避免打印日志时，泄露证照信息
    private Map<String, String> fields = new LinkedHashMap<>();

    /**
     * 添加识别出的字段，内容为空时忽略
     *
     * @param field 字段
     * @param value 内容
     * @return this
     */
    public SurveyOcrResultDTO addField(String field, String value) {
        if (StrUtil.isNotBlank(value)) {
            fields.put(field, value.trim());
        }
        return this;
    }

}
