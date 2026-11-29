package cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - AJ 数据集导入 Response VO")
@Data
public class AjDataSetImportRespVO {

    @Schema(description = "新建的数据集编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "[\"order_list\"]")
    private List<String> createCodes;

    @Schema(description = "已存在、跳过的数据集编码（同 AJ-Report，不覆盖）", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "[\"order_detail\"]")
    private List<String> existCodes;

}
