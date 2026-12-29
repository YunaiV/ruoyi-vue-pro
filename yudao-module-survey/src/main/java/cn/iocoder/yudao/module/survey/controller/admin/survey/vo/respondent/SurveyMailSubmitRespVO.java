package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.respondent;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Schema(description = "管理后台 - 问卷消息提交发送 Response VO")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SurveyMailSubmitRespVO {

    @Schema(description = "已提交发送的人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "30")
    private Integer submitted;

    @Schema(description = "跳过的人数，即没有邮箱的人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Integer skipped;

}
