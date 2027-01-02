package cn.iocoder.yudao.module.survey.controller.admin.answer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.Map;

@Schema(description = "管理后台 - OCR 识图填表 Response VO")
@Data
public class SurveyOcrRecognizeRespVO {

    @Schema(description = "识别场景，参见 SurveyOcrSceneEnum 枚举类", requiredMode = Schema.RequiredMode.REQUIRED, example = "id_card")
    private String scene;

    @Schema(description = "客户端编码，参见 SurveyOcrClientEnum 枚举类", requiredMode = Schema.RequiredMode.REQUIRED, example = "mock")
    private String client;

    @Schema(description = "原始识别文本；服务商只返回结构化字段时为空", example = "姓名 张三")
    private String rawText;

    @Schema(description = "识别出的字段，不包含未识别到的字段", requiredMode = Schema.RequiredMode.REQUIRED, example = "{\"name\": \"张三\"}")
    private Map<String, String> fields;

}
