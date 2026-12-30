package cn.iocoder.yudao.module.tms.controller.admin.dispatch.workbench.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 派车校验结果 Response VO")
@Data
public class TmsDispatchCheckRespVO {

    @Schema(description = "禁派原因", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<String> errors;

    @Schema(description = "需要确认的提醒", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<String> warnings;

}
