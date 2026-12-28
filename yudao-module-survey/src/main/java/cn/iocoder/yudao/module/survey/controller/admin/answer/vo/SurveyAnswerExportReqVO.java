package cn.iocoder.yudao.module.survey.controller.admin.answer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 答卷导出 Request VO")
@Data
public class SurveyAnswerExportReqVO extends SurveyAnswerPageReqVO {

    @Schema(description = "多选题是否按选项展开为 0、1 列，默认否", example = "false")
    private Boolean expandMultiple;

}
