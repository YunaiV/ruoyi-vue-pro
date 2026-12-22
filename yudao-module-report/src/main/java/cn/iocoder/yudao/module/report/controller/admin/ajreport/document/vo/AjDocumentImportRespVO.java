package cn.iocoder.yudao.module.report.controller.admin.ajreport.document.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - AJ 数据报表导入文件 Response VO")
@Data
public class AjDocumentImportRespVO {

    @Schema(description = "转换出的设计内容：目标报表类型对应的 Univer 快照的 JSON 串，未保存", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "{\"id\":\"w\",\"sheetOrder\":[\"a\"],\"styles\":{},"
                    + "\"custom\":{\"ajFormat\":{\"type\":\"univer\",\"version\":1}},"
                    + "\"sheets\":{\"a\":{\"id\":\"a\",\"name\":\"A\","
                    + "\"cellData\":{\"0\":{\"0\":{\"v\":\"x\",\"t\":1},"
                    + "\"1\":{\"v\":\"y\",\"t\":1,\"s\":{\"vt\":2}}}}}}}")
    private String content;

    @Schema(description = "文件名，仅 PDF 返回", example = "invoice.pdf")
    private String fileName;

    @Schema(description = "页数，仅 PDF 返回", example = "2")
    private Integer pageCount;

    @Schema(description = "不保留、降级、去掉的内容；没有时为空数组", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Warning> warnings;

    @Schema(description = "导入时不保留、降级、去掉的内容")
    @Data
    public static class Warning {

        @Schema(description = "类型，Word 同 yudao-univer 的 IDocImportWarning.code", requiredMode = Schema.RequiredMode.REQUIRED,
                example = "UNSUPPORTED_SHAPE")
        private String code;

        @Schema(description = "说明", requiredMode = Schema.RequiredMode.REQUIRED, example = "检测到 2 处矢量形状 (Shape)，导入不保留该元素")
        private String message;

        @Schema(description = "个数", example = "2")
        private Integer count;

    }

}
