package cn.iocoder.yudao.module.survey.controller.admin.answer.vo.fill;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

// TODO @AI：为什么独立 fill 包噢？
@Schema(description = "管理后台 - 问卷填报名额 Response VO")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SurveyFormQuotaRespVO {

    @Schema(description = "线上版本号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer version;

    @Schema(description = "服务端时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime serverTime;

    @Schema(description = "名额余量", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<SurveyQuotaRespVO> quotas;

}
