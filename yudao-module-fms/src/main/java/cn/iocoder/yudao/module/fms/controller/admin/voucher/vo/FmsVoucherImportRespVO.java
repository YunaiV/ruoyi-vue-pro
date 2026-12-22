package cn.iocoder.yudao.module.fms.controller.admin.voucher.vo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - FMS 凭证导入结果 Response VO")
@Data
public class FmsVoucherImportRespVO {

    @Schema(description = "总分录数", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer totalRowCount;

    @Schema(description = "成功分录数", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer successRowCount;

    @Schema(description = "失败分录数", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer failureRowCount;

    @Schema(description = "总凭证数", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer totalVoucherCount;

    @Schema(description = "成功凭证数", requiredMode = Schema.RequiredMode.REQUIRED, example = "9")
    private Integer successVoucherCount;

    @Schema(description = "失败凭证数", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer failureVoucherCount;

    @Schema(description = "错误数据文件地址", example = "https://www.iocoder.cn/fms/voucher-import-error.xlsx")
    private String errorFileUrl;

    /**
     * 错误数据数组
     *
     * 仅用于生成错误数据文件，不直接返回前端
     */
    @JsonIgnore
    private List<FmsVoucherImportExcelVO> errorRows;

}
