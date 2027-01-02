package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Schema(description = "管理后台 - 问卷 Word 套打模板 Response VO")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SurveyWordTemplateRespVO {

    @Schema(description = "模板地址", requiredMode = Schema.RequiredMode.REQUIRED, example = "https://www.iocoder.cn/print.docx")
    private String url;

    @Schema(description = "模板的原文件名", requiredMode = Schema.RequiredMode.REQUIRED, example = "报名表.docx")
    private String name;

}
