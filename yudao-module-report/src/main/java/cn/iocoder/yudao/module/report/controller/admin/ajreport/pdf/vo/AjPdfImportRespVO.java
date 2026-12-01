package cn.iocoder.yudao.module.report.controller.admin.ajreport.pdf.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - AJ PDF 报表导入 Response VO")
@Data
public class AjPdfImportRespVO {

    @Schema(description = "PDF 内容：Univer PDF 快照（IPdfUnitData）的 JSON 串，原 PDF 作为底图，未保存", requiredMode = Schema.RequiredMode.REQUIRED)
    private String content;

    @Schema(description = "文件名", requiredMode = Schema.RequiredMode.REQUIRED, example = "invoice.pdf")
    private String fileName;

    @Schema(description = "页数", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Integer pageCount;

    @Schema(description = "去掉、改动的内容（如 JavaScript、表单域）；没有时为空数组", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Warning> warnings;

    @Schema(description = "导入时去掉、改动的内容")
    @Data
    public static class Warning {

        @Schema(description = "类型", requiredMode = Schema.RequiredMode.REQUIRED, example = "REMOVED_JAVASCRIPT")
        private String code;

        @Schema(description = "说明", requiredMode = Schema.RequiredMode.REQUIRED, example = "去掉了 1 处 JavaScript 脚本")
        private String message;

        @Schema(description = "个数", example = "1")
        private Integer count;

    }

}
