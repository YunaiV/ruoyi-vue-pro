package cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;
import java.util.Set;

@Schema(description = "管理后台 - AJ 数据集按编码查询（最少披露）Response VO")
@Data
public class AjDataSetCodeRespVO {

    @Schema(description = "数据集编码", example = "order_list")
    private String code;
    @Schema(description = "数据集名称", example = "订单列表")
    private String name;
    @Schema(description = "数据集描述", example = "按状态查询订单")
    private String description;
    @Schema(description = "数据集类型，参见 AjDataSetTypeEnum 枚举", example = "sql")
    private String type;
    @Schema(description = "样例字段：结果样例第一行的字段名集合")
    private Set<String> sampleFields;
    @Schema(description = "查询参数，不含校验脚本")
    private List<Param> dataSetParams;

    @Schema(description = "管理后台 - AJ 数据集查询参数（最少披露）")
    @Data
    public static class Param {

        @Schema(description = "参数名", example = "orderNo")
        private String name;

        @Schema(description = "参数描述", example = "订单号")
        private String description;

        @Schema(description = "参数类型", example = "string")
        private String type;

        @Schema(description = "示例值", example = "10001")
        private String sampleValue;

        @Schema(description = "是否必填", example = "true")
        private Boolean required;

    }

}
