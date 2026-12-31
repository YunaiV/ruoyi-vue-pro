package cn.iocoder.yudao.module.survey.controller.admin.share.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.Map;

@Schema(description = "匿名访问 - 公开查询 Request VO")
@Data
public class SurveyShareQueryReqVO {

    @Schema(description = "条件值，键为题目 Key", requiredMode = Schema.RequiredMode.REQUIRED, example = "{\"q1\":\"张三\"}")
    @NotNull(message = "查询条件不能为空")
    private Map<String, Object> conditions;

}
