package cn.iocoder.yudao.module.survey.controller.admin.answer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Schema(description = "管理后台 - 问卷填报文件上传 Response VO")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SurveyUploadRespVO {

    @Schema(description = "文件名，匿名问卷不保留原名", requiredMode = Schema.RequiredMode.REQUIRED, example = "简历.pdf")
    private String name;

    @Schema(description = "文件地址", requiredMode = Schema.RequiredMode.REQUIRED, example = "https://www.iocoder.cn/survey/1/1024/a.pdf")
    private String url;

    @Schema(description = "文件大小，单位：字节", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    private Long size;

}
