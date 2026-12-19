package cn.iocoder.yudao.module.mes.controller.admin.wm.barcode.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - MES 条码清单 Response VO")
@Data
@ExcelIgnoreUnannotated
public class MesWmBarcodeRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @ExcelProperty("编号")
    private Long id;

    @Schema(description = "条码配置编号", example = "1")
    private Long configId;

    @Schema(description = "条码格式，参见 BarcodeFormatEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @ExcelProperty("条码格式")
    private Integer format;

    @Schema(description = "业务类型，参见 BarcodeBizTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "102")
    @ExcelProperty("业务类型")
    private Integer bizType;

    @Schema(description = "条码内容", requiredMode = Schema.RequiredMode.REQUIRED, example = "WH-WH001")
    @ExcelProperty("条码内容")
    private String content;

    @Schema(description = "业务编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long bizId;

    @Schema(description = "业务编码", example = "WH001")
    @ExcelProperty("业务编码")
    private String bizCode;

    @Schema(description = "业务名称", example = "原料仓")
    @ExcelProperty("业务名称")
    private String bizName;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    @ExcelProperty("状态")
    private Integer status;

    @Schema(description = "备注", example = "备注")
    @ExcelProperty("备注")
    private String remark;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

    @Schema(description = "打印模板编码（同业务类型、已启用的条码配置所绑定的默认打印模板；为空时使用原条码打印）", example = "template1")
    private String printTemplateCode;

}
