package cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "匿名访问 - AJ 打印模板 Response VO：只读预览用，不含数据集编码、编号、版本号、审计字段")
@Data
public class AjSharePrintRespVO {

    @Schema(description = "模板名称", example = "条码标签")
    private String reportName;

    @Schema(description = "报表类型，固定为 print", example = "print")
    private String reportType;

    @Schema(description = "模板内容 JSON：paper 纸张、template HiPrint 模板",
            example = "{\"paper\":{\"width\":210,\"height\":297},"
                    + "\"template\":{\"panels\":[{\"printElements\":[{\"printElementType\":{\"type\":\"text\"},\"options\":{\"field\":\"order.orderNo\"}}]}]}}")
    private String content;

    @Schema(description = "模板是否关联了数据集：关联了才需要再取数", example = "true")
    private boolean dataSetBound;

}
