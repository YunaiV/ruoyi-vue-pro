package cn.iocoder.yudao.module.report.controller.admin.ajreport.dataset.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;
import java.util.Set;

/**
 * 按编码查询的最少披露响应，供设计器使用：不含 query、sourceCode、脚本、sampleResult
 *
 * @author 芋道源码
 */
@Schema(description = "管理后台 - AJ 数据集按编码查询（最少披露）Response VO")
@Data
public class AjDataSetCodeRespVO {

    @Schema(description = "数据集编码", example = "order_list")
    private String code;
    @Schema(description = "数据集名称", example = "订单列表")
    private String name;
    @Schema(description = "数据集描述")
    private String description;
    @Schema(description = "数据集类型：sql、http", example = "sql")
    private String type;
    @Schema(description = "结果样例第一行的字段名集合")
    private Set<String> setParamList;
    @Schema(description = "查询参数，不含校验脚本")
    private List<Param> dataSetParamDtoList;

    @Schema(description = "管理后台 - AJ 数据集查询参数（最少披露）")
    @Data
    public static class Param {

        @Schema(description = "参数名")
        private String name;
        @Schema(description = "参数描述")
        private String description;
        @Schema(description = "参数类型")
        private String type;
        @Schema(description = "示例值")
        private String sampleValue;
        @Schema(description = "是否必填")
        private Boolean required;

    }

}
