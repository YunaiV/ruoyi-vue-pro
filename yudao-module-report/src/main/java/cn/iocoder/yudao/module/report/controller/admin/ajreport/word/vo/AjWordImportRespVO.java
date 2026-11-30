package cn.iocoder.yudao.module.report.controller.admin.ajreport.word.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - AJ Word 报表导入 Response VO")
@Data
public class AjWordImportRespVO {

    @Schema(description = "文档内容：Univer 文档快照（IDocumentData）的 JSON 串，未保存", requiredMode = Schema.RequiredMode.REQUIRED)
    private String content;

    @Schema(description = "不保留、降级的元素；全部保留时为空数组", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Warning> warnings;

    @Schema(description = "导入时不保留、降级的元素")
    @Data
    public static class Warning {

        @Schema(description = "类型，同 yudao-univer 的 IDocImportWarning.code", requiredMode = Schema.RequiredMode.REQUIRED,
                example = "UNSUPPORTED_SHAPE")
        private String code;

        @Schema(description = "说明", requiredMode = Schema.RequiredMode.REQUIRED, example = "检测到 2 处矢量形状 (Shape)，导入不保留该元素")
        private String message;

        @Schema(description = "个数", example = "2")
        private Integer count;

    }

}
