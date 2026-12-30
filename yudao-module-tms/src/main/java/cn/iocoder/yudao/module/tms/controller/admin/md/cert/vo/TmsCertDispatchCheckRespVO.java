package cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 运力合规检查 Response VO")
@Data
public class TmsCertDispatchCheckRespVO {

    @Schema(description = "是否可派", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean pass;

    @Schema(description = "禁派原因", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<String> blocks;

    @Schema(description = "提醒事项", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<String> warns;

}
